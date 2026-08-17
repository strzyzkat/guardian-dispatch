package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineEventSink
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallDetectionEngine
import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.common.MathX
import com.checkyoursenior.guardian.common.RingBuffer3f
import com.checkyoursenior.guardian.common.ScalarRingBuffer
import com.checkyoursenior.guardian.engine.detection.decide.CandidateEvidence
import com.checkyoursenior.guardian.engine.detection.decide.VerdictBuilder
import com.checkyoursenior.guardian.engine.detection.features.FeatureExtractor
import com.checkyoursenior.guardian.engine.detection.features.GaitAnalysis
import com.checkyoursenior.guardian.engine.detection.features.GaitDetector
import com.checkyoursenior.guardian.engine.detection.features.RotationAnalysis
import com.checkyoursenior.guardian.engine.detection.features.RotationAnalyzer
import com.checkyoursenior.guardian.engine.detection.phase.AltitudeAnalysis
import com.checkyoursenior.guardian.engine.detection.phase.AltitudeAnalyzer
import com.checkyoursenior.guardian.engine.detection.phase.FreefallDetector
import com.checkyoursenior.guardian.engine.detection.phase.FreefallEpisode
import com.checkyoursenior.guardian.engine.detection.phase.ImmobilityAnalysis
import com.checkyoursenior.guardian.engine.detection.phase.ImmobilityOutcome
import com.checkyoursenior.guardian.engine.detection.phase.ImmobilityWatcher
import com.checkyoursenior.guardian.engine.detection.phase.ImpactAnalysis
import com.checkyoursenior.guardian.engine.detection.phase.ImpactAnalyzer
import com.checkyoursenior.guardian.engine.detection.phase.PostureAnalyzer
import com.checkyoursenior.guardian.engine.detection.phase.SlumpDetector
import com.checkyoursenior.guardian.engine.detection.phase.SlumpEntry
import kotlin.math.ceil

@Suppress("TooManyFunctions")
class FallDetectionEngineImpl(
    config: EngineConfig,
    private val timeSource: TimeSource,
    private val scheduler: Scheduler,
    private val ordering: OrderingReportPolicy = OrderingReportPolicy(),
) : FallDetectionEngine {
    private var currentConfig: EngineConfig = config
    override val config: EngineConfig get() = currentConfig

    private var currentState: EngineState = EngineState.IDLE
    override val state: EngineState get() = currentState

    private var sink: EngineEventSink? = null
    private var deviceProfile: DeviceSensorProfile? = null

    private val freefallDetector = FreefallDetector(config)
    private val impactAnalyzer = ImpactAnalyzer(config)
    private val postureAnalyzer = PostureAnalyzer()
    private val gaitDetector = GaitDetector()
    private val rotationAnalyzer = RotationAnalyzer()
    private val immobilityWatcher = ImmobilityWatcher(config)
    private val verdictBuilder = VerdictBuilder(config)
    private val slumpDetector = SlumpDetector(config)
    private var altitudeAnalyzer = AltitudeAnalyzer(config)

    private var accel = RingBuffer3f(1)
    private var gyro: RingBuffer3f? = null
    private var pressure = ScalarRingBuffer(1)
    private var steps: ScalarRingBuffer? = null
    private var accelSpec: SensorSpec? = null

    private var episode: FreefallEpisode? = null
    private var episodeStartNanos = UNSET
    private var freefallEndNanos = UNSET
    private var impactDeadlineNanos = UNSET
    private var impact = ImpactAnalysis.NONE
    private var immobility: ImmobilityAnalysis? = null
    private var gaitAtEntry = GaitAnalysis.UNMEASURABLE
    private var stepsAtEntry = UNMEASURABLE_INT
    private var accuracyReliable = true

    private var samplesProcessed = 0L
    private var droppedSamples = 0L
    private var lastSampleAtNanos = UNSET
    private var staleReported = false

    private val orderingReported = BooleanArray(SensorChannel.entries.size)

    private val orderingMarkSamples = LongArray(SensorChannel.entries.size)
    private val orderingMarkOutOfOrder = IntArray(SensorChannel.entries.size)
    private var lastHeartbeatNanos = UNSET
    private var armedHold: Cancellable? = null
    private var cooldownTimer: Cancellable? = null

    private var meanIntervalNanos = UNSET
    private var previousAccelNanos = UNSET
    private var escalationTriggerNanos = UNSET
    private var escalationBaselineNanos = UNSET
    private var escalationSettled = true

    override fun start(profile: DeviceSensorProfile, sink: EngineEventSink) {
        this.sink = sink
        this.deviceProfile = profile
        this.accelSpec = profile.spec(SensorChannel.ACCELEROMETER)

        if (accelSpec == null) {
            emit(EngineEvent.Degraded(now(), "no accelerometer on this device", fatal = true))
            return
        }
        if (!profile.has(SensorChannel.GYROSCOPE)) {
            emit(EngineEvent.Degraded(now(), "no gyroscope: rotation features unavailable", fatal = false))
        }
        if (!profile.has(SensorChannel.PRESSURE)) {
            emit(EngineEvent.Degraded(now(), "no barometer: altitude corroboration unavailable", fatal = false))
        }

        allocateBuffers(profile)
        cancelTimers()
        resetCandidate()
        lastSampleAtNanos = now()
        staleReported = false
        transitionTo(EngineState.MONITORING)
        requestTier(SamplingTier.VIGILANT)
    }

    override fun stop() {
        cancelTimers()
        if (currentState != EngineState.IDLE) transitionTo(EngineState.IDLE)
        sink = null
        resetCandidate()
    }

    override fun reconfigure(config: EngineConfig) {
        currentConfig = config
        freefallDetector.reconfigure(config)
        impactAnalyzer.reconfigure(config)
        immobilityWatcher.reconfigure(config)
        verdictBuilder.reconfigure(config)
        altitudeAnalyzer.reconfigure(config)
        slumpDetector.reconfigure(config)

        val profile = deviceProfile
        if (profile != null && pressureCapacity(profile) != pressure.capacity) allocateBuffers(profile)

        cancelTimers()
        resetCandidate()
        freefallDetector.reset()
        if (currentState != EngineState.IDLE && currentState != EngineState.MONITORING) {
            transitionTo(EngineState.MONITORING)
            requestTier(SamplingTier.VIGILANT)
        }
    }

    override fun onSample(sample: ImuSample) {
        if (currentState == EngineState.IDLE) return
        if (!sample.isFinite()) {
            droppedSamples++
            return
        }

        samplesProcessed++
        if (sample.channel == SensorChannel.ACCELEROMETER) {
            lastSampleAtNanos = now()
            staleReported = false
        }
        if (sample.accuracy == SensorAccuracy.UNRELIABLE || sample.accuracy == SensorAccuracy.NO_CONTACT) {
            accuracyReliable = false
        }

        when (sample.channel) {
            SensorChannel.ACCELEROMETER -> onAccelerometer(sample)
            SensorChannel.GYROSCOPE -> gyro?.add(sample.timestampNanos, sample.v0, sample.v1, sample.v2)
            SensorChannel.PRESSURE -> {
                pressure.add(sample.timestampNanos, sample.v0)
                altitudeAnalyzer.update(sample.timestampNanos, sample.v0)
            }
            SensorChannel.STEP_DETECTOR -> steps?.add(sample.timestampNanos, sample.v0)
            else -> Unit
        }
    }

    private fun onAccelerometer(sample: ImuSample) {
        val t = sample.timestampNanos
        accel.add(t, sample.v0, sample.v1, sample.v2)
        trackSampleInterval(t)

        when (currentState) {
            EngineState.MONITORING, EngineState.FREEFALL_CANDIDATE, EngineState.COOLDOWN -> {
                val svmG = MathX.norm(sample.v0, sample.v1, sample.v2) / GRAVITY
                runFreefallGate(t, svmG)
                runSlumpGate(t, svmG, sample)
            }
            EngineState.IMPACT_ANALYSIS ->
                if (accel.newestTimestampNanos >= impactDeadlineNanos) runImpactAnalysis()
            else -> Unit
        }
    }

    override fun onTick(nowNanos: Long) {
        if (currentState == EngineState.IDLE) return

        checkStaleStream(nowNanos)
        checkSampleOrdering(nowNanos)
        emitHeartbeat(nowNanos)

        when (currentState) {
            EngineState.IMPACT_ANALYSIS ->
                if (accel.newestTimestampNanos >= impactDeadlineNanos) runImpactAnalysis()
            EngineState.IMMOBILITY_WATCH -> runImmobilityWatch(nowNanos)
            else -> Unit
        }
    }

    override fun notifyCancelled(atNanos: Long) {
        if (currentState != EngineState.FALL_CONFIRMED) return
        transitionTo(EngineState.COOLDOWN, atNanos)
        cooldownTimer?.cancel()
        cooldownTimer = scheduler.scheduleAfter(currentConfig.cooldownNanos, COOLDOWN_TAG) {
            if (currentState == EngineState.COOLDOWN) {
                transitionTo(EngineState.MONITORING)
                requestTier(SamplingTier.VIGILANT)
            }
        }
    }

    private fun runFreefallGate(timestampNanos: Long, svmG: Float) {
        val wasInEpisode = freefallDetector.isInEpisode
        val closed = freefallDetector.onSample(timestampNanos, svmG)
        if (!wasInEpisode && freefallDetector.isInEpisode) onEpisodeOpened(timestampNanos)
        if (closed != null) onEpisodeClosed(closed)
    }

    private fun onEpisodeOpened(timestampNanos: Long) {
        if (!isMuted()) transitionTo(EngineState.FREEFALL_CANDIDATE, timestampNanos)
        beginCandidate(timestampNanos)
    }

    private fun beginCandidate(startNanos: Long, armedAtNanos: Long = startNanos) {
        episodeStartNanos = startNanos
        accuracyReliable = true

        if (!isMuted()) {
            requestTier(SamplingTier.ARMED)
            armedHold?.cancel()
            armedHold = scheduler.scheduleAfter(ARMED_HOLD_NANOS, ARMED_HOLD_TAG) { onArmedHoldExpired() }
            beginEscalationWatch(armedAtNanos)
        }

        gaitAtEntry = gaitDetector.analyse(accel, startNanos)
        stepsAtEntry = countSteps(startNanos)
    }

    private fun onEpisodeClosed(closed: FreefallEpisode) {
        episode = closed
        freefallEndNanos = closed.endNanos
        impactDeadlineNanos = closed.endNanos +
            currentConfig.impactSearchWindowNanos +
            currentConfig.impactAnalysisWindowNanos

        when {
            isMuted() -> decide()
            !closed.isAccepted -> decide()
            else -> {
                transitionTo(EngineState.IMPACT_ANALYSIS, closed.endNanos)
                if (accel.newestTimestampNanos >= impactDeadlineNanos) runImpactAnalysis()
            }
        }
    }

    private fun runSlumpGate(timestampNanos: Long, svmG: Float, sample: ImuSample) {
        if (currentState != EngineState.MONITORING && currentState != EngineState.COOLDOWN) return
        val entry = slumpDetector.onSample(timestampNanos, svmG, sample.v0, sample.v1, sample.v2) ?: return
        onSlumpEntry(entry)
    }

    private fun onSlumpEntry(entry: SlumpEntry) {
        freefallDetector.reset()

        freefallEndNanos = entry.triggeredAtNanos
        impactDeadlineNanos = entry.triggeredAtNanos +
            currentConfig.impactSearchWindowNanos +
            currentConfig.impactAnalysisWindowNanos

        if (isMuted()) {
            beginCandidate(entry.startNanos, entry.triggeredAtNanos)
            decide()
            return
        }

        transitionTo(EngineState.IMPACT_ANALYSIS, entry.triggeredAtNanos)
        beginCandidate(entry.startNanos, entry.triggeredAtNanos)
        if (accel.newestTimestampNanos >= impactDeadlineNanos) runImpactAnalysis()
    }

    private fun runImpactAnalysis() {
        val measured = impactAnalyzer.analyse(accel, freefallEndNanos, accelSpec, achievedRateHz())
        impact = if (isAnImpactAtAll(measured)) measured else ImpactAnalysis.NONE

        if (!impact.isFound || impact.peakG < currentConfig.impactMinPeakG) {
            decide()
            return
        }

        transitionTo(EngineState.IMMOBILITY_WATCH, impact.peakNanos)
        immobilityWatcher.begin(impact.peakNanos + currentConfig.impactAnalysisWindowNanos)
        runImmobilityWatch(now())
    }

    private fun isAnImpactAtAll(measured: ImpactAnalysis): Boolean =
        measured.isFound && measured.peakG - 1f >= currentConfig.immobilityAccelBandG

    private fun runImmobilityWatch(nowNanos: Long) {
        val analysis = immobilityWatcher.evaluate(accel, gyro, nowNanos)
        immobility = analysis
        if (analysis.outcome != ImmobilityOutcome.WATCHING) decide()
    }

    private fun decide() {
        val decidedAt = now()
        val analysisEnd = if (impact.isFound) {
            impact.peakNanos + currentConfig.impactAnalysisWindowNanos
        } else {
            freefallEndNanos
        }

        val altitude = altitudeAnalysis()
        val features = FeatureExtractor.extract(
            freefall = episode,
            impact = impact,
            rotation = rotationAnalysis(analysisEnd),
            postureChangeDeg = postureChange(),
            altitude = altitude,
            gait = gaitAtEntry,
            immobility = immobility,
            preFallStepCount = stepsAtEntry,
        )

        val verdict = verdictBuilder.build(
            CandidateEvidence(
                features = features,
                impactTimestampNanos = impact.peakNanos,
                decidedAtNanos = decidedAt,
                achievedRateHz = achievedRateHz(),
                muted = isMuted(),
                entryRejection = episode?.rejection,
                sensorAccuracyReliable = accuracyReliable,
                altitudeGate = altitudeAnalyzer.gate(altitude),
            ),
        )

        if (verdict.isFall) {
            transitionTo(EngineState.FALL_CONFIRMED, decidedAt)
            emit(EngineEvent.FallDetected(decidedAt, verdict))
            armedHold?.cancel()
            armedHold = null
        } else {
            emit(EngineEvent.CandidateRejected(decidedAt, verdict))
            returnToMonitoring(decidedAt)
        }
        resetCandidate()
    }

    private fun returnToMonitoring(atNanos: Long) {
        armedHold?.cancel()
        armedHold = null
        if (currentState == EngineState.COOLDOWN || currentState == EngineState.IDLE) return
        if (currentState != EngineState.MONITORING) transitionTo(EngineState.MONITORING, atNanos)
        requestTier(SamplingTier.VIGILANT)
    }

    private fun rotationAnalysis(analysisEndNanos: Long): RotationAnalysis =
        if (episodeStartNanos == UNSET) {
            RotationAnalysis.UNMEASURABLE
        } else {
            rotationAnalyzer.analyse(gyro, episodeStartNanos, analysisEndNanos)
        }

    private fun postureChange(): Float =
        if (!impact.isFound || episodeStartNanos == UNSET) {
            Float.NaN
        } else {
            postureAnalyzer.analyse(accel, episodeStartNanos, impact.peakNanos)
        }

    private fun altitudeAnalysis(): AltitudeAnalysis =
        if (!impact.isFound || episodeStartNanos == UNSET) {
            AltitudeAnalysis.UNMEASURABLE
        } else {
            altitudeAnalyzer.analyse(episodeStartNanos, impact.peakNanos)
        }

    private fun countSteps(episodeStartNanos: Long): Int {
        val detector = steps ?: return UNMEASURABLE_INT
        return detector.countInWindow(episodeStartNanos - STEP_WINDOW_NANOS, episodeStartNanos)
    }

    private fun achievedRateHz(): Float {
        val end = if (impact.isFound) {
            impact.peakNanos + currentConfig.impactAnalysisWindowNanos
        } else {
            accel.newestTimestampNanos
        }
        if (end == UNSET || end == Long.MIN_VALUE) return Float.NaN
        val count = accel.countInWindow(end - NANOS_PER_SECOND, end)
        if (count < 2) return Float.NaN
        return (count - 1).toFloat()
    }

    private fun trackSampleInterval(timestampNanos: Long) {
        if (previousAccelNanos != UNSET) {
            val dt = timestampNanos - previousAccelNanos
            if (dt > 0) {
                meanIntervalNanos = if (meanIntervalNanos == UNSET) {
                    dt
                } else {
                    meanIntervalNanos + (dt - meanIntervalNanos) / INTERVAL_SMOOTHING
                }
                if (!escalationSettled && isFasterThanBaseline(dt)) {
                    reportEscalationLatency(timestampNanos)
                }
            }
        }
        previousAccelNanos = timestampNanos
    }

    private fun isFasterThanBaseline(intervalNanos: Long): Boolean =
        intervalNanos * ESCALATION_RATIO_DENOMINATOR <= escalationBaselineNanos * ESCALATION_RATIO_NUMERATOR

    private fun beginEscalationWatch(triggerNanos: Long) {
        val baseline = meanIntervalNanos
        val alreadyFast = baseline == UNSET ||
            baseline <= (NANOS_PER_SECOND / currentConfig.minRateForPulseWidthHz).toLong()
        if (alreadyFast) {
            escalationSettled = true
            return
        }
        escalationSettled = false
        escalationBaselineNanos = baseline
        escalationTriggerNanos = triggerNanos
    }

    private fun reportEscalationLatency(firstFastSampleNanos: Long) {
        escalationSettled = true
        val latencyNanos = firstFastSampleNanos - escalationTriggerNanos
        if (latencyNanos > ESCALATION_BUDGET_NANOS) {
            emit(
                EngineEvent.Degraded(
                    now(),
                    "escalation to ARMED took ${latencyNanos / NANOS_PER_MILLI} ms, budget " +
                        "${ESCALATION_BUDGET_NANOS / NANOS_PER_MILLI} ms",
                    fatal = false,
                ),
            )
        }
    }

    private fun onArmedHoldExpired() {
        if (!escalationSettled) {
            escalationSettled = true
            emit(
                EngineEvent.Degraded(
                    now(),
                    "escalation to ARMED never raised the sample rate; consider a permanently fast VIGILANT tier",
                    fatal = false,
                ),
            )
        }
        armedHold = null
        if (currentState != EngineState.IDLE) requestTier(SamplingTier.VIGILANT)
    }

    private fun checkStaleStream(nowNanos: Long) {
        if (staleReported || lastSampleAtNanos == UNSET) return
        if (nowNanos - lastSampleAtNanos <= currentConfig.streamStaleNanos) return
        staleReported = true
        emit(
            EngineEvent.Degraded(
                nowNanos,
                "no samples for ${(nowNanos - lastSampleAtNanos) / NANOS_PER_MILLI} ms",
                fatal = true,
            ),
        )
    }

    private fun checkSampleOrdering(nowNanos: Long) {
        reportOrdering(nowNanos, SensorChannel.ACCELEROMETER, accel.samplesAdded, accel.outOfOrderCount)
        gyro?.let { reportOrdering(nowNanos, SensorChannel.GYROSCOPE, it.samplesAdded, it.outOfOrderCount) }
        reportOrdering(nowNanos, SensorChannel.PRESSURE, pressure.samplesAdded, pressure.outOfOrderCount)
        steps?.let { reportOrdering(nowNanos, SensorChannel.STEP_DETECTOR, it.samplesAdded, it.outOfOrderCount) }
    }

    private fun reportOrdering(nowNanos: Long, channel: SensorChannel, samples: Long, outOfOrder: Int) {
        val i = channel.ordinal
        val blockSamples = samples - orderingMarkSamples[i]
        if (blockSamples < ordering.minSamples) return

        val blockOutOfOrder = outOfOrder - orderingMarkOutOfOrder[i]
        orderingMarkSamples[i] = samples
        orderingMarkOutOfOrder[i] = outOfOrder

        val ratio = blockOutOfOrder.toFloat() / blockSamples
        if (ratio < ordering.ratioLimit) return
        if (orderingReported[i]) return
        orderingReported[i] = true
        emit(
            EngineEvent.Degraded(
                nowNanos,
                "$channel: ${(ratio * PERCENT).toInt()} % of the last $blockSamples samples arrived " +
                    "out of order, limit ${(ordering.ratioLimit * PERCENT).toInt()} %; " +
                    "impact pulse width and jerk are measured over adjacent samples",
                fatal = false,
            ),
        )
    }

    private fun emitHeartbeat(nowNanos: Long) {
        if (lastHeartbeatNanos != UNSET && nowNanos - lastHeartbeatNanos < currentConfig.heartbeatPeriodNanos) return
        lastHeartbeatNanos = nowNanos
        emit(EngineEvent.Heartbeat(nowNanos, currentState, samplesProcessed, droppedSamples))
    }

    override fun snapshotRingBuffer(centreNanos: Long, beforeNanos: Long, afterNanos: Long): List<ImuSample> {
        val from = centreNanos - beforeNanos
        val to = centreNanos + afterNanos
        val out = ArrayList<ImuSample>(accel.countInWindow(from, to) * CHANNELS_PER_SAMPLE)

        collect(out, accel, SensorChannel.ACCELEROMETER, from, to)
        gyro?.let { collect(out, it, SensorChannel.GYROSCOPE, from, to) }
        pressure.forEachInWindow(from, to) { t, v ->
            out += ImuSample(t, SensorChannel.PRESSURE, v)
        }
        steps?.forEachInWindow(from, to) { t, v ->
            out += ImuSample(t, SensorChannel.STEP_DETECTOR, v)
        }

        out.sortWith(compareBy({ it.timestampNanos }, { it.channel.code }))
        return out
    }

    private fun collect(
        out: MutableList<ImuSample>,
        buffer: RingBuffer3f,
        channel: SensorChannel,
        from: Long,
        to: Long,
    ) {
        buffer.forEachInWindow(from, to) { t, x, y, z -> out += ImuSample(t, channel, x, y, z) }
    }

    private fun isMuted(): Boolean = currentState == EngineState.COOLDOWN

    private fun now(): Long = timeSource.nowNanos()

    private fun emit(event: EngineEvent) {
        sink?.onEngineEvent(event)
    }

    private fun transitionTo(next: EngineState, atNanos: Long = now()) {
        if (next == currentState) return
        val previous = currentState
        currentState = next
        emit(EngineEvent.StateChanged(atNanos, previous, next))
    }

    private fun requestTier(tier: SamplingTier) {
        emit(EngineEvent.TierRequested(now(), tier))
    }

    private fun cancelTimers() {
        armedHold?.cancel()
        armedHold = null
        cooldownTimer?.cancel()
        cooldownTimer = null
    }

    private fun resetCandidate() {
        episode = null
        episodeStartNanos = UNSET
        freefallEndNanos = UNSET
        impactDeadlineNanos = UNSET
        impact = ImpactAnalysis.NONE
        immobility = null
        gaitAtEntry = GaitAnalysis.UNMEASURABLE
        stepsAtEntry = UNMEASURABLE_INT
        accuracyReliable = true
        slumpDetector.reset()
        escalationSettled = true
    }

    private fun allocateBuffers(profile: DeviceSensorProfile) {
        accel = RingBuffer3f(capacityFor(profile, SensorChannel.ACCELEROMETER, DEFAULT_IMU_RATE_HZ))
        gyro = if (profile.has(SensorChannel.GYROSCOPE)) {
            RingBuffer3f(capacityFor(profile, SensorChannel.GYROSCOPE, DEFAULT_IMU_RATE_HZ))
        } else {
            null
        }
        pressure = ScalarRingBuffer(pressureCapacity(profile))
        steps = if (profile.has(SensorChannel.STEP_DETECTOR)) ScalarRingBuffer(STEP_CAPACITY) else null
        altitudeAnalyzer = AltitudeAnalyzer(currentConfig, pressureCapacity(profile))
        slumpDetector.reset()
        freefallDetector.reset()
        meanIntervalNanos = UNSET
        previousAccelNanos = UNSET
        orderingReported.fill(false)
        orderingMarkSamples.fill(0L)
        orderingMarkOutOfOrder.fill(0)
    }

    private fun pressureCapacity(profile: DeviceSensorProfile): Int =
        capacityFor(profile, SensorChannel.PRESSURE, DEFAULT_PRESSURE_RATE_HZ)
            .coerceAtLeast(AltitudeAnalyzer.DEFAULT_CAPACITY)

    private fun capacityFor(profile: DeviceSensorProfile, channel: SensorChannel, fallbackRateHz: Float): Int {
        val rate = profile.spec(channel)?.maxRateHz?.takeIf { it > 0f } ?: fallbackRateHz
        return ceil(rate * currentConfig.ringBufferSeconds).toInt().coerceAtLeast(1)
    }

    private fun ImuSample.isFinite(): Boolean =
        v0.isFinite() && v1.isFinite() && v2.isFinite()

    companion object {
        val ARMED_HOLD_NANOS: Long = SensorRequest().armedHoldNanos

        const val ESCALATION_BUDGET_NANOS = 60_000_000L

        private const val PERCENT = 100f

        private const val ARMED_HOLD_TAG = "engine.armed-hold"
        private const val COOLDOWN_TAG = "engine.cooldown"

        private const val UNSET = Long.MIN_VALUE
        private const val UNMEASURABLE_INT = -1

        private const val STEP_WINDOW_NANOS = 30_000_000_000L
        private const val STEP_CAPACITY = 256

        private const val DEFAULT_IMU_RATE_HZ = 200f
        private const val DEFAULT_PRESSURE_RATE_HZ = 10f

        private const val CHANNELS_PER_SAMPLE = 3

        private const val INTERVAL_SMOOTHING = 8L

        private const val ESCALATION_RATIO_NUMERATOR = 3L
        private const val ESCALATION_RATIO_DENOMINATOR = 5L

        private const val NANOS_PER_SECOND = 1_000_000_000L
        private const val NANOS_PER_MILLI = 1_000_000L
    }
}
