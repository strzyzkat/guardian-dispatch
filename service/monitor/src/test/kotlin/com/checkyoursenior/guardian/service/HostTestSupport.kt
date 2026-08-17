package com.checkyoursenior.guardian.service

import android.os.Handler
import android.os.Looper
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineEventSink
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallDetectionEngine
import com.checkyoursenior.contract.FallDetectionEngineFactory
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import com.checkyoursenior.contract.SensorSource
import com.checkyoursenior.contract.SensorSourceError
import com.checkyoursenior.contract.SensorSourceListener
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import com.checkyoursenior.guardian.sensing.SensingDiagnostics
import com.checkyoursenior.guardian.sensing.SensingDiagnosticsSource
import org.robolectric.Shadows.shadowOf
import java.time.Duration

internal class FakeSensorSource(
    override val profile: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT,
) : SensorSource {
    override var currentTier: SamplingTier = SamplingTier.VIGILANT
        private set

    var listener: SensorSourceListener? = null
        private set
    var startedWith: SensorRequest? = null
        private set
    var starts = 0
        private set
    var stops = 0
        private set

    val tierRequests = mutableListOf<SamplingTier>()
    var lastTierRequestThread: Thread? = null
        private set

    override fun start(request: SensorRequest, listener: SensorSourceListener) {
        starts++
        startedWith = request
        this.listener = listener
    }

    override fun requestTier(tier: SamplingTier) {
        tierRequests += tier
        currentTier = tier
        lastTierRequestThread = Thread.currentThread()
    }

    override fun stop() {
        stops++
        listener = null
    }

    fun push(sample: ImuSample) = listener?.onSample(sample)

    fun fail(error: SensorSourceError) = listener?.onSourceError(error)
}

internal class MeasuringSensorSource(
    var reported: SensingDiagnostics = sensingDiagnostics(),
    private val delegate: FakeSensorSource = FakeSensorSource(),
) : SensorSource by delegate, SensingDiagnosticsSource {
    var diagnosticsReads = 0
        private set

    override fun diagnostics(): SensingDiagnostics {
        diagnosticsReads++
        return reported
    }

    fun push(sample: ImuSample) = delegate.push(sample)
}

internal fun profileWithout(vararg missing: SensorChannel): DeviceSensorProfile =
    DeviceSensorProfile(
        id = "test-without-${missing.joinToString("-") { it.code }}",
        sensors = DeviceSensorProfile.CONSERVATIVE_DEFAULT.sensors.filterNot { it.channel in missing },
    )

internal class FakeEngine(override val config: EngineConfig) : FallDetectionEngine {
    override var state: EngineState = EngineState.IDLE
        private set

    private var sink: EngineEventSink? = null

    val samples = mutableListOf<ImuSample>()
    val ticks = mutableListOf<Long>()
    var starts = 0
        private set
    var stops = 0
        private set
    var startedProfile: DeviceSensorProfile? = null
        private set
    var lastSampleThread: Thread? = null
        private set

    var degradedOnStart: List<EngineEvent> = emptyList()

    override fun start(profile: DeviceSensorProfile, sink: EngineEventSink) {
        starts++
        startedProfile = profile
        this.sink = sink
        state = EngineState.MONITORING
        degradedOnStart.forEach(sink::onEngineEvent)
    }

    override fun onSample(sample: ImuSample) {
        samples += sample
        lastSampleThread = Thread.currentThread()
    }

    override fun onTick(nowNanos: Long) {
        ticks += nowNanos
    }

    override fun notifyCancelled(atNanos: Long) = Unit

    override fun reconfigure(config: EngineConfig) = Unit

    override fun stop() {
        stops++
        state = EngineState.IDLE
        sink = null
    }

    var ringBuffer: List<ImuSample> = emptyList()

    val snapshotRequests = mutableListOf<Triple<Long, Long, Long>>()

    var lastSnapshotThread: Thread? = null
        private set

    override fun snapshotRingBuffer(centreNanos: Long, beforeNanos: Long, afterNanos: Long): List<ImuSample> {
        snapshotRequests += Triple(centreNanos, beforeNanos, afterNanos)
        lastSnapshotThread = Thread.currentThread()
        return ringBuffer
    }

    fun emit(event: EngineEvent) = sink?.onEngineEvent(event)
}

internal class FakeEngineFactory : FallDetectionEngineFactory {
    override val id: String = "fake-engine"

    var created: FakeEngine? = null
        private set
    var scheduler: Scheduler? = null
        private set

    override fun create(config: EngineConfig, timeSource: TimeSource, scheduler: Scheduler): FallDetectionEngine {
        this.scheduler = scheduler
        return FakeEngine(config).also { created = it }
    }
}

internal class OneSourceFactory(private val source: SensorSource) : SensorSourceFactory {
    override fun create(handler: Handler, timeSource: TimeSource): SensorSource = source
}

internal class FakeSensorSourceFactory(private val source: FakeSensorSource) : SensorSourceFactory {
    var handler: Handler? = null
        private set

    override fun create(handler: Handler, timeSource: TimeSource): SensorSource {
        this.handler = handler
        return source
    }
}

internal class RecordingWakeLockGate(private val clock: TimeSource) : WakeLockGate {
    val calls = mutableListOf<String>()

    val acquisitions = mutableListOf<Long>()

    private var expiresAtNanos: Long? = null

    override val isHeld: Boolean get() = expiresAtNanos?.let { it > clock.nowNanos() } == true

    override fun acquire(timeoutNanos: Long) {
        calls += "acquire"
        acquisitions += timeoutNanos
        expiresAtNanos = clock.nowNanos() + timeoutNanos
    }

    override fun release() {
        calls += "release"
        expiresAtNanos = null
    }
}

internal class RecordingEffects : IncidentEffects {
    val confirmed = mutableListOf<FallVerdict>()
    val rejected = mutableListOf<FallVerdict>()
    val gaps = mutableListOf<ServiceGap>()

    override fun onFallConfirmed(verdict: FallVerdict) {
        confirmed += verdict
    }

    override fun onCandidateRejected(verdict: FallVerdict) {
        rejected += verdict
    }

    override fun onServiceGap(gap: ServiceGap) {
        gaps += gap
    }
}

internal fun verdict(
    isFall: Boolean,
    reason: SuppressionReason? = null,
    impactAtNanos: Long = 1_000L,
    decidedAtNanos: Long = 2_000L,
): FallVerdict = FallVerdict(
    isFall = isFall,
    features = unmeasuredFeatures,
    suppressionReason = reason,
    impactTimestampNanos = impactAtNanos,
    decidedAtNanos = decidedAtNanos,
    explanation = if (isFall) "FALL" else "$reason",
)

private val unmeasuredFeatures = FeatureVectors.unmeasurable()

internal class EngineHostHarness {
    val source = FakeSensorSource()
    val engines = FakeEngineFactory()
    val effects = RecordingEffects()

    var profile: SensitivityProfile = EngineConfig().sensitivityProfile

    val config get() = EngineConfig(sensitivityProfile = profile)
    val timeSource = ElapsedRealtimeSource()
    val wakeGate = RecordingWakeLockGate(timeSource)
    val wakeLocks = WakeLockPolicy(wakeGate, timeSource)
    val dormancySettings = FakeDormancySettings()
    val dormancyPlatform = FakeDormancyPlatform()
    val dormancy = DormancyController(dormancySettings, dormancyPlatform, config)
    val battery = FakeBatteryLevelReader()
    val histogramStore = FakeTierHistogramStore()
    val wallClock = MutableWallClock()
    val power = PowerDiagnostics(battery, histogramStore, wallClock)

    fun newHost(
        sources: SensorSourceFactory = FakeSensorSourceFactory(source),
        engineFactory: FallDetectionEngineFactory = engines,
        configSource: () -> EngineConfig = { config },
        capabilities: () -> Set<MonitorDetail> = { emptySet() },
    ): EngineHost =
        EngineHost(
            sensorSources = sources,
            engines = engineFactory,
            timeSource = timeSource,
            wakeLocks = wakeLocks,
            dormancy = dormancy,
            power = power,
            configSource = configSource,
            capabilities = capabilities,
            effects = effects,
        )

    var host: EngineHost = newHost()
    var looper: Looper? = null

    fun startHost(): FakeEngine {
        host.start()
        looper = host.engineLooper
        idle()
        settle()
        return engines.created!!
    }

    fun idle() = looper?.let { shadowOf(it).idle() }

    fun idleFor(millis: Long) = looper?.let { shadowOf(it).idleFor(Duration.ofMillis(millis)) }

    fun settle() = idleFor(MIN_PUBLISH_INTERVAL_MILLIS)

    fun stopHost() {
        val engineLooper = looper
        host.stop()
        engineLooper?.let(::idleTolerantOfQuit)
        looper = null
    }

    fun onEngineThread(block: () -> Unit) {
        Handler(looper!!).post(block)
        idle()
    }

    fun <T> onEngineThreadReturning(block: () -> T): T {
        var result: T? = null
        onEngineThread { result = block() }
        return result!!
    }

    fun tearDown() {
        val engineLooper = looper ?: return
        host.stop()
        looper = null
        idleTolerantOfQuit(engineLooper)
    }

    private fun idleTolerantOfQuit(looper: Looper) =
        runCatching { shadowOf(looper).idle() }
            .onFailure { if (it !is IllegalStateException) throw it }

    companion object {
        const val MIN_PUBLISH_INTERVAL_MILLIS = 1_000L

        const val TEN_MINUTES_MILLIS = 600_000L

        const val TICK_MARGIN_MILLIS = 5_000L
    }
}

internal class RecordingWindowAlarm : WindowAlarm {
    val armed = mutableListOf<Long>()

    var cancels: Int = 0
        private set

    override fun armWindowClose(inNanos: Long) {
        armed += inNanos
    }

    override fun cancelWindowClose() {
        cancels++
    }
}
