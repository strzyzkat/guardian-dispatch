package com.checkyoursenior.guardian.sensing

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener2
import android.hardware.SensorManager
import android.os.Handler
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import com.checkyoursenior.contract.SensorSource
import com.checkyoursenior.contract.SensorSourceError
import com.checkyoursenior.contract.SensorSourceListener
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.common.DiagnosedComponent

class AndroidSensorSource(
    private val sensorManager: SensorManager,
    private val handler: Handler,
    private val timeSource: TimeSource,
    private val inventory: SensorInventory,
) : SensorSource, SensingDiagnosticsSource, DiagnosedComponent {
    override val profile: DeviceSensorProfile get() = inventory.profile

    override var currentTier: SamplingTier = SamplingTier.VIGILANT
        private set

    private val events = Events()
    private val normaliser = SensorClockNormaliser()
    private val rateMeter = AchievedRateMeter()
    private val deliveryMeter = DeliveryMeter()

    private val knownTypes: IntArray = inventory.sensors.values.map { it.type }.toIntArray()
    private val knownChannels: Array<SensorChannel> = inventory.sensors.keys.toTypedArray()

    private var listener: SensorSourceListener? = null
    private var request = SensorRequest()
    private var started = false

    private val active = LinkedHashMap<SensorChannel, ChannelRegistration>()

    private var awaitingFlush = false
    private val flushTimeout = Runnable { completeEscalation() }

    private var accelPeriodNanos = 0L

    private var requestedAccelRateHz = 0f

    private var rateShortfallReported = false

    private val escalationLatency = EscalationLatencyLog()

    private var escalationRequestedAtNanos = 0L

    private var escalationThresholdNanos = 0L

    private var lastAccelTimestampNanos = UNSET

    override fun start(request: SensorRequest, listener: SensorSourceListener) {
        if (!started) {
            started = true
            normaliser.reset()
            rateMeter.reset()
            deliveryMeter.reset()
            escalationLatency.reset()
            lastAccelTimestampNanos = UNSET
        }
        escalationThresholdNanos = 0L
        cancelPendingEscalation()
        this.listener = listener
        this.request = request
        currentTier = request.tier
        rateShortfallReported = false
        if (!inventory.sensors.containsKey(SensorChannel.ACCELEROMETER)) {
            listener.onSourceError(SensorSourceError.SENSOR_UNAVAILABLE)
        }
        applyTier()
    }

    override fun requestTier(tier: SamplingTier) {
        if (!started || tier == currentTier) return
        beginEscalationMeasurement(tier)
        currentTier = tier
        rateShortfallReported = false
        cancelPendingEscalation()

        val accelerometerBatched = active[SensorChannel.ACCELEROMETER]
            ?.let { it.maxReportLatencyUs > 0 } == true
        if (tier == SamplingTier.ARMED && accelerometerBatched && sensorManager.flush(events)) {
            awaitingFlush = true
            handler.postDelayed(flushTimeout, FLUSH_GUARD_MILLIS)
        } else {
            applyTier()
        }
    }

    override fun stop() {
        if (!started) return
        started = false
        cancelPendingEscalation()
        escalationThresholdNanos = 0L
        sensorManager.unregisterListener(events)
        active.clear()
        listener = null
    }

    override fun diagnostics(): SensingDiagnostics = SensingDiagnostics(
        tier = currentTier,
        batchingEnabled = TierPolicy.batchingAvailable(profile),
        achievedRateHz = inventory.sensors.keys.associateWith { rateMeter.rateHz(it) },
        samplesDelivered = deliveryMeter.samples,
        batchDeliveries = deliveryMeter.deliveries,
        minBatchSize = deliveryMeter.minBatchSize,
        maxBatchSize = deliveryMeter.maxBatchSize,
        meanBatchSize = deliveryMeter.meanBatchSize,
        outOfOrderCount = normaliser.outOfOrderCount,
        clockResyncCount = normaliser.clockResyncCount,
        clockOffsetNanos = normaliser.offsetNanos,
        clockEstablished = normaliser.clockEstablished,
        lastEscalationLatencyNanos = escalationLatency.lastNanos,
        p95EscalationLatencyNanos = escalationLatency.percentile(ESCALATION_PERCENTILE),
        escalationsObserved = escalationLatency.observed,
        escalationsNotObserved = escalationLatency.unobserved,
    )

    private fun beginEscalationMeasurement(tier: SamplingTier) {
        if (escalationThresholdNanos > 0L) escalationLatency.recordUnobserved()
        escalationThresholdNanos = 0L
        if (tier != SamplingTier.ARMED) return

        val currentPeriodNanos = accelPeriodNanos
        val armedPeriodNanos = TierPolicy.registrationsFor(SamplingTier.ARMED, request, profile)
            .firstOrNull { it.channel == SensorChannel.ACCELEROMETER }
            ?.let { periodNanosOf(it) }
            ?: return

        if (armedPeriodNanos in 1 until currentPeriodNanos) {
            escalationRequestedAtNanos = timeSource.nowNanos()
            escalationThresholdNanos = (armedPeriodNanos + currentPeriodNanos) / 2
        }
    }

    private fun noteEscalationProgress(timestampNanos: Long) {
        val previous = lastAccelTimestampNanos
        lastAccelTimestampNanos = timestampNanos
        if (escalationThresholdNanos <= 0L || previous == UNSET) return
        if (timestampNanos - previous < escalationThresholdNanos) {
            escalationLatency.record(timeSource.nowNanos() - escalationRequestedAtNanos)
            escalationThresholdNanos = 0L
        }
    }

    private fun periodNanosOf(registration: ChannelRegistration): Long {
        val rateHz = if (registration.samplingPeriodUs > 0) {
            MICROS_PER_SECOND / registration.samplingPeriodUs
        } else {
            profile.spec(SensorChannel.ACCELEROMETER)?.maxRateHz ?: 0f
        }
        return if (rateHz > 0f) (NANOS_PER_SECOND / rateHz).toLong() else 0L
    }

    private fun cancelPendingEscalation() {
        if (!awaitingFlush) return
        awaitingFlush = false
        handler.removeCallbacks(flushTimeout)
    }

    private fun completeEscalation() {
        if (!awaitingFlush) return
        awaitingFlush = false
        handler.removeCallbacks(flushTimeout)
        applyTier()
    }

    private fun applyTier() {
        val wanted = TierPolicy.registrationsFor(currentTier, request, profile)
            .associateBy { it.channel }

        for (channel in active.keys.toList()) {
            if (wanted[channel] != active[channel]) {
                inventory.sensors[channel]?.let { sensorManager.unregisterListener(events, it) }
                active.remove(channel)
            }
        }
        for ((channel, registration) in wanted) {
            val sensor = inventory.sensors[channel]
            if (!active.containsKey(channel) && sensor != null && register(sensor, registration)) {
                active[channel] = registration
            }
        }
        rememberAccelExpectations(active[SensorChannel.ACCELEROMETER])
    }

    private fun register(sensor: Sensor, registration: ChannelRegistration): Boolean {
        val ok = try {
            sensorManager.registerListener(
                events,
                sensor,
                registration.samplingPeriodUs,
                registration.maxReportLatencyUs,
                handler,
            )
        } catch (e: SecurityException) {
            lastRegistrationFailure = e
            listener?.onSourceError(SensorSourceError.PERMISSION_DENIED)
            return false
        }
        if (!ok) listener?.onSourceError(SensorSourceError.SENSOR_UNAVAILABLE)
        return ok
    }

    var lastRegistrationFailure: SecurityException? = null
        private set

    override val diagnosticName: String = "reading the sensors"

    override val diagnosticFailure: String?
        get() = lastRegistrationFailure?.toString()

    private fun rememberAccelExpectations(accel: ChannelRegistration?) {
        if (accel == null) {
            accelPeriodNanos = 0L
            requestedAccelRateHz = 0f
            return
        }
        requestedAccelRateHz = if (accel.samplingPeriodUs > 0) {
            MICROS_PER_SECOND / accel.samplingPeriodUs
        } else {
            profile.spec(SensorChannel.ACCELEROMETER)?.maxRateHz ?: 0f
        }
        accelPeriodNanos =
            if (requestedAccelRateHz > 0f) (NANOS_PER_SECOND / requestedAccelRateHz).toLong() else 0L
    }

    private fun onEvent(event: SensorEvent) {
        val channel = channelOf(event.sensor.type) ?: return
        val sink = listener ?: return
        val arrivalNanos = timeSource.nowNanos()
        val timestampNanos = normaliser.normalise(channel, event.timestamp, arrivalNanos)

        rateMeter.record(channel, timestampNanos)
        if (channel == SensorChannel.ACCELEROMETER) {
            deliveryMeter.record(arrivalNanos, accelPeriodNanos)
            noteEscalationProgress(timestampNanos)
            checkAchievedRate(sink)
        }

        val values = event.values
        sink.onSample(
            ImuSample(
                timestampNanos = timestampNanos,
                channel = channel,
                v0 = values.getOrZero(0),
                v1 = if (channel.dimensions > 1) values.getOrZero(1) else 0f,
                v2 = if (channel.dimensions > 2) values.getOrZero(2) else 0f,
                accuracy = SensorAccuracy.fromAndroid(event.accuracy),
            ),
        )
    }

    private fun checkAchievedRate(sink: SensorSourceListener) {
        if (rateShortfallReported || requestedAccelRateHz <= 0f) return
        val achieved = rateMeter.rateHz(SensorChannel.ACCELEROMETER)
        if (achieved.isNaN()) return
        if (achieved < requestedAccelRateHz * RATE_SHORTFALL_TOLERANCE) {
            rateShortfallReported = true
            sink.onSourceError(SensorSourceError.RATE_NOT_ACHIEVABLE)
        }
    }

    private fun channelOf(type: Int): SensorChannel? {
        for (i in knownTypes.indices) {
            if (knownTypes[i] == type) return knownChannels[i]
        }
        return null
    }

    private fun FloatArray.getOrZero(index: Int): Float = if (index < size) this[index] else 0f

    private inner class Events : SensorEventListener2 {
        override fun onSensorChanged(event: SensorEvent) = onEvent(event)

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
            val channel = channelOf(sensor.type) ?: return
            listener?.onAccuracyChanged(channel, SensorAccuracy.fromAndroid(accuracy))
        }

        override fun onFlushCompleted(sensor: Sensor) {
            if (channelOf(sensor.type) == SensorChannel.ACCELEROMETER) completeEscalation()
        }
    }

    companion object {
        private const val UNSET = Long.MIN_VALUE
        private const val MICROS_PER_SECOND = 1_000_000f
        private const val NANOS_PER_SECOND = 1_000_000_000f
        private const val ESCALATION_PERCENTILE = 0.95f

        const val ESCALATION_BUDGET_NANOS: Long = 60_000_000L

        private const val RATE_SHORTFALL_TOLERANCE = 0.7f

        private const val FLUSH_GUARD_MILLIS = 25L

        fun create(context: Context, handler: Handler, timeSource: TimeSource): AndroidSensorSource {
            val sensorManager = context.getSystemService(SensorManager::class.java)
            return AndroidSensorSource(
                sensorManager = sensorManager,
                handler = handler,
                timeSource = timeSource,
                inventory = SensorInventoryReader.read(context, sensorManager),
            )
        }
    }
}
