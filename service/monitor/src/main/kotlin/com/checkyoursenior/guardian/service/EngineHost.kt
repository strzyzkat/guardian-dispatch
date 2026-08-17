package com.checkyoursenior.guardian.service

import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineEventSink
import com.checkyoursenior.contract.FallDetectionEngine
import com.checkyoursenior.contract.FallDetectionEngineFactory
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import com.checkyoursenior.contract.SensorSource
import com.checkyoursenior.contract.SensorSourceError
import com.checkyoursenior.contract.SensorSourceListener
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.model.sensing.SensitivityFloor
import com.checkyoursenior.guardian.sensing.SensingDiagnosticsSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine

class EngineHost(
    private val sensorSources: SensorSourceFactory,
    private val engines: FallDetectionEngineFactory,
    private val timeSource: TimeSource,
    private val wakeLocks: WakeLockPolicy,
    private val dormancy: DormancyController,
    private val power: PowerDiagnostics,
    private val configSource: () -> EngineConfig = { EngineConfig() },
    private val capabilities: () -> Set<MonitorDetail> = { emptySet() },
    private val effects: IncidentEffects = IncidentEffects.None,
) : MonitorController,
    MonitorHealthSource,
    BatteryDrainSource,
    DeviceProfileSource,
    IncidentResolver,
    IncidentTraceSource,
    SensorSourceListener,
    EngineEventSink {
    override fun capture(centreNanos: Long): TraceCapture {
        val sensors = source
        return TraceCapture(
            samples = engine?.snapshotRingBuffer(
                centreNanos,
                IncidentTraceSource.HALF_WINDOW_NANOS,
                IncidentTraceSource.HALF_WINDOW_NANOS,
            ).orEmpty(),
            profile = sensors?.profile ?: DeviceSensorProfile.CONSERVATIVE_DEFAULT,
            sensitivityProfile = config.sensitivityProfile,
            achievedRateHz = (sensors as? SensingDiagnosticsSource)
                ?.diagnostics()
                ?.achievedRateHz
                ?.get(SensorChannel.ACCELEROMETER)
                ?: TraceCapture.UNMEASURED_RATE_HZ,
        )
    }

    override fun onIncidentResolved() {
        val engineHandler = handler ?: return
        engineHandler.post {
            engine?.notifyCancelled(timeSource.nowNanos())
        }
    }

    @Volatile
    override var deviceProfileId: String = DeviceSensorProfile.CONSERVATIVE_DEFAULT.id
        private set

    @Volatile
    private var startedConfig: EngineConfig? = null

    @Volatile
    private var startedChoice: SensitivityProfile? = null

    private val config: EngineConfig get() = startedConfig ?: configSource()

    private val published = MutableStateFlow(MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER))
    override val state: StateFlow<MonitorUiState> = published

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var scheduler: HandlerScheduler? = null
    private var source: SensorSource? = null
    private var engine: FallDetectionEngine? = null
    private var ticker: Cancellable? = null

    @Volatile
    private var wanted = false

    private var running = false

    private val causes = linkedSetOf<MonitorDetail>()

    private var capabilityCauses: Set<MonitorDetail> = emptySet()

    private var streamStale = false

    private var starting = false

    private var diagnostic: String? = null
    private var lastTickNanos = 0L
    private var lastPublishNanos = 0L
    private var pendingPublish: Cancellable? = null

    var lastHeartbeat: EngineEvent.Heartbeat? = null
        private set

    @Volatile
    override var runningSinceNanos: Long = MonitorHealthSource.NEVER
        private set

    @Volatile
    override var lastHeartbeatNanos: Long = MonitorHealthSource.NEVER
        private set

    @Volatile
    override var dormant: Boolean = false
        private set

    override fun start() {
        if (wanted) return
        wanted = true
        val engineThread = HandlerThread(THREAD_NAME, THREAD_PRIORITY).apply { start() }
        val engineHandler = Handler(engineThread.looper)
        thread = engineThread
        handler = engineHandler
        engineHandler.post(::startOnEngineThread)
    }

    override fun stop() {
        if (!wanted) return
        wanted = false
        val engineHandler = handler ?: return
        handler = null
        engineHandler.post(::stopOnEngineThread)
    }

    override fun restart() {
        if (!wanted) {
            start()
            return
        }
        handler?.post {
            teardown()
            startOnEngineThread()
        }
    }

    internal val engineLooper get() = thread?.looper

    private fun startOnEngineThread() {
        val engineHandler = handler ?: return
        val engineScheduler = HandlerScheduler(engineHandler)
        val sensors = sensorSources.create(engineHandler, timeSource)
        val chosen = configSource()
        val current = SensitivityFloor.applyTo(chosen, sensors.profile)
        startedChoice = chosen.sensitivityProfile
        startedConfig = current
        val detector = engines.create(current, timeSource, engineScheduler)

        scheduler = engineScheduler
        source = sensors
        engine = detector

        readProfile(sensors.profile)
        starting = true
        detector.start(sensors.profile, this)
        starting = false
        sensors.start(SensorRequest(), this)

        dormancy.start(
            config = current,
            tiers = ::onDormancyTier,
            post = { block -> engineHandler.post { block() } },
        )

        ticker = engineScheduler.schedulePeriodic(
            config.streamStaleNanos / STALE_LOOKS_PER_WINDOW,
            "engine-tick",
            ::maybeTick,
        )

        running = true
        runningSinceNanos = timeSource.nowNanos()
        power.start(runningSinceNanos, sensors.currentTier)
        publish()
    }

    private fun stopOnEngineThread() {
        teardown()
        publishNow(deriveState())
        thread?.quitSafely()
        thread = null
    }

    private fun teardown() {
        power.stop(timeSource.nowNanos())
        ticker?.cancel()
        ticker = null
        pendingPublish?.cancel()
        pendingPublish = null
        dormancy.stop()
        dormant = false
        source?.stop()
        engine?.stop()
        wakeLocks.release(WakeReason.ARMED)
        source = null
        engine = null
        scheduler = null
        startedConfig = null
        startedChoice = null
        running = false
        runningSinceNanos = MonitorHealthSource.NEVER
        lastHeartbeatNanos = MonitorHealthSource.NEVER
        lastHeartbeat = null
        causes.clear()
        capabilityCauses = emptySet()
        diagnostic = null
        streamStale = false
        lastTickNanos = 0L
    }

    override fun onSample(sample: ImuSample) {
        engine?.onSample(sample)
        dormancy.onSample(sample)
        if (streamStale && sample.channel == SensorChannel.ACCELEROMETER && sample.isUsable()) recover()
        maybeTick()
    }

    private fun ImuSample.isUsable(): Boolean = v0.isFinite() && v1.isFinite() && v2.isFinite()

    override fun onAccuracyChanged(channel: SensorChannel, accuracy: SensorAccuracy) = Unit

    override fun onSourceError(error: SensorSourceError) {
        val cause = when (error) {
            SensorSourceError.PERMISSION_DENIED -> MonitorDetail.PERMISSION_REVOKED
            SensorSourceError.RATE_NOT_ACHIEVABLE -> MonitorDetail.SENSOR_RATE_CAPPED
            SensorSourceError.STREAM_ENDED -> MonitorDetail.STREAM_STALE
            SensorSourceError.SENSOR_UNAVAILABLE, SensorSourceError.UNKNOWN ->
                if (source?.profile?.has(SensorChannel.ACCELEROMETER) == false) {
                    MonitorDetail.NO_ACCELEROMETER
                } else {
                    MonitorDetail.SENSOR_LOST
                }
        }
        if (cause == MonitorDetail.STREAM_STALE) streamStale = true
        diagnostic = "sensor source: $error"
        causes += cause
        publish()
    }

    override fun onEngineEvent(event: EngineEvent) {
        when (event) {
            is EngineEvent.TierRequested -> {
                source?.requestTier(event.tier)
                onTier(event.tier)
            }

            is EngineEvent.FallDetected -> effects.onFallConfirmed(event.verdict)
            is EngineEvent.CandidateRejected -> effects.onCandidateRejected(event.verdict)
            is EngineEvent.Degraded -> onDegraded(event)
            is EngineEvent.Heartbeat -> {
                lastHeartbeat = event
                lastHeartbeatNanos = event.atNanos
            }
            is EngineEvent.StateChanged -> Unit
        }
    }

    private fun onTier(tier: SamplingTier) {
        power.onTier(timeSource.nowNanos(), tier)
        dormancy.noteTier(tier)
        if (tier == SamplingTier.ARMED) {
            wakeLocks.hold(WakeReason.ARMED, ARMED_WAKE_TIMEOUT_NANOS)
        } else {
            wakeLocks.release(WakeReason.ARMED)
        }
    }

    private fun onDormancyTier(tier: SamplingTier) {
        source?.requestTier(tier)
        dormant = tier == SamplingTier.DORMANT
        onTier(tier)
    }

    private fun onDegraded(event: EngineEvent.Degraded) {
        if (starting) {
            diagnostic = event.reason
            return
        }
        if (event.fatal && dormant) return
        diagnostic = event.reason
        if (event.fatal) {
            streamStale = true
            causes += MonitorDetail.STREAM_STALE
        } else {
            causes += MonitorDetail.SENSOR_RATE_CAPPED
        }
        publish()
    }

    private fun readProfile(profile: DeviceSensorProfile) {
        deviceProfileId = profile.id
        if (!profile.has(SensorChannel.ACCELEROMETER)) causes += MonitorDetail.NO_ACCELEROMETER
        if (!profile.has(SensorChannel.GYROSCOPE)) causes += MonitorDetail.NO_GYROSCOPE
        if (!profile.has(SensorChannel.PRESSURE)) causes += MonitorDetail.NO_BAROMETER
        applyCapabilities()
    }

    private fun applyCapabilities() {
        causes -= capabilityCauses
        capabilityCauses = capabilities()
        causes += capabilityCauses
    }

    fun refreshCapabilities() {
        handler?.post {
            applyCapabilities()
            publish()
        }
    }

    private fun recover() {
        streamStale = false
        causes -= MonitorDetail.STREAM_STALE
        publish()
    }

    private fun maybeTick() {
        val now = timeSource.nowNanos()
        if (now - lastTickNanos < config.immobilityEvaluationPeriodNanos) return
        lastTickNanos = now
        engine?.onTick(now)
        dormancy.onTick(now)
        power.onTick(now)
        publishedBatteryDrain = power.drainPercentPerHour()
    }

    @Volatile
    private var publishedBatteryDrain: Double = Double.NaN

    override val batteryDrainPercentPerHour: Double get() = publishedBatteryDrain

    internal fun powerSnapshot(): PowerSnapshot = power.snapshot(
        nowNanos = timeSource.nowNanos(),
        sensing = (source as? SensingDiagnosticsSource)?.diagnostics(),
        schedulerFirings = scheduler?.firings ?: 0L,
        heartbeat = lastHeartbeat,
    )

    internal suspend fun awaitDiagnostics(): EngineDiagnostics? {
        val engineHandler = handler ?: return null
        return suspendCancellableCoroutine { continuation ->
            val posted = engineHandler.post {
                continuation.resume(
                    EngineDiagnostics(
                        profile = source?.profile ?: DeviceSensorProfile.CONSERVATIVE_DEFAULT,
                        sensing = (source as? SensingDiagnosticsSource)?.diagnostics(),
                        power = powerSnapshot(),
                        engineState = lastHeartbeat?.state,
                        sensitivity = SensitivityStatus(
                            chosen = startedChoice ?: config.sensitivityProfile,
                            effective = config.sensitivityProfile,
                        ),
                    ),
                ) { _, _, _ -> }
            }
            if (!posted) continuation.resume(null) { _, _, _ -> }
        }
    }

    private fun deriveState(): MonitorUiState {
        if (!running) return MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER, diagnostic)
        val worst = causes.maxWithOrNull(BY_SEVERITY)
            ?: return MonitorUiState(MonitorStatus.MONITORING, null, diagnostic)
        return MonitorUiState(worst.status, worst, diagnostic)
    }

    private fun publish() {
        val next = deriveState()
        if (next == published.value) return
        val now = timeSource.nowNanos()
        val since = now - lastPublishNanos
        if (since >= MIN_PUBLISH_INTERVAL_NANOS) {
            publishNow(next)
        } else if (pendingPublish == null) {
            pendingPublish = scheduler?.scheduleAfter(MIN_PUBLISH_INTERVAL_NANOS - since, "publish") {
                pendingPublish = null
                val latest = deriveState()
                if (latest != published.value) publishNow(latest)
            }
        }
    }

    private fun publishNow(state: MonitorUiState) {
        lastPublishNanos = timeSource.nowNanos()
        published.value = state
    }

    private companion object {
        const val THREAD_NAME = "guardian-engine"

        const val THREAD_PRIORITY = Process.THREAD_PRIORITY_DEFAULT + 2 * Process.THREAD_PRIORITY_MORE_FAVORABLE

        const val STALE_LOOKS_PER_WINDOW = 2

        const val ARMED_WAKE_TIMEOUT_NANOS = 5_000_000_000L

        const val MIN_PUBLISH_INTERVAL_NANOS = 1_000_000_000L

        val BY_SEVERITY: Comparator<MonitorDetail> =
            compareBy<MonitorDetail> { it.status.ordinal }.thenByDescending { it.ordinal }
    }
}
