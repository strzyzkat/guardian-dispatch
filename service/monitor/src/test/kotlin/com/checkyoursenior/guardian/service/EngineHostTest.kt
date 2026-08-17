package com.checkyoursenior.guardian.service

import android.os.Looper
import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallDetectionEngineFactory
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import com.checkyoursenior.contract.SensorSourceError
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.contract.TimeSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EngineHostTest {
    private val h = EngineHostHarness()

    private val source get() = h.source
    private val engines get() = h.engines
    private val effects get() = h.effects
    private val config get() = h.config
    private val timeSource get() = h.timeSource
    private val wakeGate get() = h.wakeGate
    private val wakeLocks get() = h.wakeLocks
    private var host: EngineHost
        get() = h.host
        set(value) {
            h.host = value
        }
    private var looper: Looper?
        get() = h.looper
        set(value) {
            h.looper = value
        }

    @After
    fun tearDown() = h.tearDown()

    private fun startHost(): FakeEngine = h.startHost()

    private fun idle() = h.idle()

    private fun stopHost() = h.stopHost()

    private fun idleFor(millis: Long) = h.idleFor(millis)

    private fun settle() = h.settle()

    private fun onEngineThread(block: () -> Unit) = h.onEngineThread(block)

    private fun sample(index: Int = 0) = ImuSample(
        timestampNanos = index * 5_000_000L,
        channel = SensorChannel.ACCELEROMETER,
        v0 = 0f,
        v1 = 0f,
        v2 = 9.80665f,
    )

    private fun hostOn(
        profile: DeviceSensorProfile,
        capabilities: () -> Set<MonitorDetail> = { emptySet() },
    ): FakeSensorSource {
        val limited = FakeSensorSource(profile)
        host = h.newHost(FakeSensorSourceFactory(limited), capabilities = capabilities)
        startHost()
        return limited
    }

    @Test
    fun `before start the host claims nothing`() {
        assertEquals(MonitorStatus.PAUSED, host.state.value.status)
        assertEquals(MonitorDetail.PAUSED_BY_USER, host.state.value.detail)
    }

    @Test
    fun `start brings up the engine and the source and publishes MONITORING`() {
        val engine = startHost()

        assertEquals(1, engine.starts)
        assertEquals(1, source.starts)
        assertEquals(source.profile, engine.startedProfile)
        assertNotNull(source.startedWith)
        assertEquals(MonitorUiState(MonitorStatus.MONITORING), host.state.value)
    }

    @Test
    fun `the sensor source is bound to the one engine thread`() {
        val sources = FakeSensorSourceFactory(source)
        host = h.newHost(sources)
        startHost()

        assertEquals(looper, sources.handler?.looper)
        assertEquals("guardian-engine", looper?.thread?.name)
    }

    @Test
    fun `samples reach the engine, on the engine thread`() {
        val engine = startHost()

        onEngineThread { source.push(sample()) }

        assertEquals(1, engine.samples.size)
        assertEquals(looper?.thread, engine.lastSampleThread)
    }

    @Test
    fun `start is idempotent`() {
        val engine = startHost()

        host.start()
        idle()

        assertEquals(1, engine.starts)
        assertEquals(1, source.starts)
    }

    @Test
    fun `stop unregisters the source, stops the engine and quits the thread`() {
        val engine = startHost()

        stopHost()

        assertEquals(1, source.stops)
        assertEquals(1, engine.stops)
        assertEquals(EngineState.IDLE, engine.state)
        assertEquals(MonitorStatus.PAUSED, host.state.value.status)
        assertEquals(MonitorDetail.PAUSED_BY_USER, host.state.value.detail)
    }

    @Test
    fun `stop is idempotent`() {
        val engine = startHost()

        host.stop()
        stopHost()

        assertEquals(1, source.stops)
        assertEquals(1, engine.stops)
    }

    @Test
    fun `a stop that overtakes the start leaves nothing registered`() {
        host.start()
        looper = host.engineLooper
        stopHost()

        assertEquals("the source was started and not stopped", source.starts, source.stops)
        val engine = engines.created
        assertEquals("the engine was started and not stopped", engine?.starts ?: 0, engine?.stops ?: 0)
        assertEquals(MonitorStatus.PAUSED, host.state.value.status)
    }

    @Test
    fun `a stopped host starts again on a fresh thread`() {
        startHost()
        val first = looper
        stopHost()

        host.start()
        looper = host.engineLooper
        idle()
        settle()

        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
        assertTrue("the second start reused a quit looper", first !== looper)
    }

    @Test
    fun `a tier request is honoured synchronously inside the engine's own emit`() {
        val engine = startHost()
        var tiersSeenBeforeReturning = 0

        onEngineThread {
            engine.emit(EngineEvent.TierRequested(atNanos = 1_000L, tier = SamplingTier.ARMED))
            tiersSeenBeforeReturning = source.tierRequests.size
        }

        assertEquals(1, tiersSeenBeforeReturning)
        assertEquals(listOf(SamplingTier.ARMED), source.tierRequests)
        assertEquals(looper?.thread, source.lastTierRequestThread)
    }

    private fun tier(engine: FakeEngine, tier: SamplingTier) =
        onEngineThread { engine.emit(EngineEvent.TierRequested(atNanos = 1_000L, tier = tier)) }

    @Test
    fun `escalating to ARMED takes a wakelock`() {
        val engine = startHost()

        tier(engine, SamplingTier.ARMED)

        assertTrue("ARMED did not take a wakelock", wakeGate.isHeld)
        assertEquals(setOf(WakeReason.ARMED), wakeLocks.heldReasons)
    }

    @Test
    fun `the ARMED wakelock carries the 5 s timeout from docs 04 section 3`() {
        val engine = startHost()

        tier(engine, SamplingTier.ARMED)

        assertEquals(ARMED_WAKE_TIMEOUT_NANOS, wakeGate.acquisitions.single())
    }

    @Test
    fun `the wakelock timeout outlives the ARMED hold it backs up`() {
        val engine = startHost()

        tier(engine, SamplingTier.ARMED)

        val armedHold = SensorRequest().armedHoldNanos
        assertTrue(
            "wakelock timeout ${wakeGate.acquisitions.single()} ns does not outlive the $armedHold ns ARMED hold",
            wakeGate.acquisitions.single() > armedHold,
        )
    }

    @Test
    fun `the return to VIGILANT releases it`() {
        val engine = startHost()
        tier(engine, SamplingTier.ARMED)

        tier(engine, SamplingTier.VIGILANT)

        assertFalse("a wakelock survived into VIGILANT", wakeGate.isHeld)
        assertEquals(emptySet<WakeReason>(), wakeLocks.heldReasons)
    }

    @Test
    fun `DORMANT releases it too`() {
        val engine = startHost()
        tier(engine, SamplingTier.ARMED)

        tier(engine, SamplingTier.DORMANT)

        assertFalse("a wakelock survived into DORMANT", wakeGate.isHeld)
    }

    @Test
    fun `a full candidate cycle is symmetric and leaves nothing held`() {
        val engine = startHost()

        repeat(3) {
            tier(engine, SamplingTier.ARMED)
            tier(engine, SamplingTier.VIGILANT)
        }

        assertEquals(
            listOf("acquire", "release", "acquire", "release", "acquire", "release"),
            wakeGate.calls,
        )
        assertFalse(wakeGate.isHeld)
    }

    @Test
    fun `monitoring in VIGILANT never touches the wakelock at all`() {
        startHost()

        onEngineThread { repeat(100) { source.push(sample(it)) } }
        idleFor(config.streamStaleNanos / NANOS_PER_MILLI)
        settle()

        assertEquals(emptyList<String>(), wakeGate.calls)
    }

    @Test
    fun `a host torn down mid-candidate does not leak its wakelock`() {
        val engine = startHost()
        tier(engine, SamplingTier.ARMED)

        stopHost()

        assertFalse("stopping the host leaked a wakelock", wakeGate.isHeld)
        assertEquals(emptySet<WakeReason>(), wakeLocks.heldReasons)
    }

    @Test
    fun `a watchdog restart mid-candidate does not leak it either`() {
        val engine = startHost()
        tier(engine, SamplingTier.ARMED)

        host.restart()
        idle()
        settle()

        assertFalse("restarting the host leaked a wakelock", wakeGate.isHeld)
    }

    @Test
    fun `a burst of samples produces one tick, not one per sample`() {
        val engine = startHost()

        onEngineThread { repeat(100) { source.push(sample(it)) } }

        assertEquals(1, engine.ticks.size)
        assertEquals(100, engine.samples.size)
    }

    @Test
    fun `ticks resume once the evaluation period has passed`() {
        val engine = startHost()
        onEngineThread { source.push(sample()) }
        assertEquals(1, engine.ticks.size)

        idleFor(config.immobilityEvaluationPeriodNanos / NANOS_PER_MILLI)
        onEngineThread { source.push(sample(1)) }

        assertEquals(2, engine.ticks.size)
    }

    @Test
    fun `with no samples at all the backstop still ticks twice per stale window`() {
        val engine = startHost()
        engine.ticks.clear()

        idleFor(config.streamStaleNanos / NANOS_PER_MILLI)

        assertEquals(2, engine.ticks.size)
    }

    @Test
    fun `a fatal degradation after start is a stream-stale problem`() {
        val engine = startHost()

        onEngineThread { engine.emit(EngineEvent.Degraded(2_000L, "no samples for 5001 ms", fatal = true)) }
        settle()

        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
        assertEquals(MonitorDetail.STREAM_STALE, host.state.value.detail)
        assertEquals("no samples for 5001 ms", host.state.value.diagnostic)
    }

    @Test
    fun `the next sample clears a stale stream`() {
        val engine = startHost()
        onEngineThread { engine.emit(EngineEvent.Degraded(2_000L, "no samples", fatal = true)) }
        settle()

        onEngineThread { source.push(sample()) }
        settle()

        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
        assertNull(host.state.value.detail)
    }

    @Test
    fun `a non-fatal degradation after start is a capped rate, and it sticks`() {
        val engine = startHost()

        onEngineThread { engine.emit(EngineEvent.Degraded(2_000L, "escalation to ARMED took 212 ms", fatal = false)) }
        settle()

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.SENSOR_RATE_CAPPED, host.state.value.detail)

        onEngineThread { source.push(sample()) }
        settle()
        assertEquals(MonitorDetail.SENSOR_RATE_CAPPED, host.state.value.detail)
    }

    @Test
    fun `a reordered stream is the second non-fatal degradation, and its own words survive`() {
        val engine = startHost()
        val reason = "ACCELEROMETER: 49 % of 4000 samples arrived out of order, limit 10 %"

        onEngineThread { engine.emit(EngineEvent.Degraded(2_000L, reason, fatal = false)) }
        settle()

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.SENSOR_RATE_CAPPED, host.state.value.detail)
        assertEquals(reason, host.state.value.diagnostic)
    }

    @Test
    fun `a degradation reported while the engine is starting is not read as a capped rate`() {
        val engine = FakeEngine(config)
        engine.degradedOnStart = listOf(
            EngineEvent.Degraded(0L, "no gyroscope: rotation features unavailable", fatal = false),
        )
        host = h.newHost(engineFactory = OneEngineFactory(engine))
        host.start()
        looper = host.engineLooper
        idle()
        settle()

        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
        assertNull(host.state.value.detail)
        assertEquals("no gyroscope: rotation features unavailable", host.state.value.diagnostic)
    }

    @Test
    fun `a phone with no barometer is degraded`() {
        hostOn(profileWithout(SensorChannel.PRESSURE))

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.NO_BAROMETER, host.state.value.detail)
    }

    @Test
    fun `a phone with only approximate location is degraded`() {
        hostOn(profileWithout(), capabilities = { setOf(MonitorDetail.COARSE_LOCATION_ONLY) })

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.COARSE_LOCATION_ONLY, host.state.value.detail)
    }

    @Test
    fun `a phone with precise location is not degraded for it`() {
        hostOn(profileWithout())

        assertNull(host.state.value.detail)
    }

    @Test
    fun `a capability cause that arrives late is shown, and one that clears is withdrawn`() {
        var reported = emptySet<MonitorDetail>()
        hostOn(profileWithout(), capabilities = { reported })
        assertNull("nothing has been answered yet", host.state.value.detail)

        reported = setOf(MonitorDetail.NO_VITALS_SOURCE)
        host.refreshCapabilities()
        idleFor(PUBLISH_THROTTLE_MILLIS)
        assertEquals(MonitorDetail.NO_VITALS_SOURCE, host.state.value.detail)

        reported = emptySet()
        host.refreshCapabilities()
        idleFor(PUBLISH_THROTTLE_MILLIS)
        assertNull(host.state.value.detail)
    }

    @Test
    fun `refreshing capabilities leaves the sensor causes alone`() {
        hostOn(profileWithout(SensorChannel.PRESSURE), capabilities = { emptySet() })

        host.refreshCapabilities()
        idleFor(PUBLISH_THROTTLE_MILLIS)

        assertEquals(MonitorDetail.NO_BAROMETER, host.state.value.detail)
    }

    @Test
    fun `a phone with no gyroscope is degraded`() {
        hostOn(profileWithout(SensorChannel.GYROSCOPE))

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.NO_GYROSCOPE, host.state.value.detail)
    }

    @Test
    fun `a phone with no accelerometer is a problem`() {
        hostOn(profileWithout(SensorChannel.ACCELEROMETER))

        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
        assertEquals(MonitorDetail.NO_ACCELEROMETER, host.state.value.detail)
    }

    @Test
    fun `two degradations at once show the one declared first, not the one found last`() {
        hostOn(profileWithout(SensorChannel.GYROSCOPE, SensorChannel.PRESSURE))

        assertEquals(MonitorDetail.NO_BAROMETER, host.state.value.detail)
    }

    @Test
    fun `the worst cause wins, whatever order the causes arrived in`() {
        val limited = hostOn(profileWithout(SensorChannel.PRESSURE))
        assertEquals(MonitorDetail.NO_BAROMETER, host.state.value.detail)

        onEngineThread { limited.fail(SensorSourceError.PERMISSION_DENIED) }
        settle()
        assertEquals(MonitorDetail.PERMISSION_REVOKED, host.state.value.detail)

        onEngineThread { limited.fail(SensorSourceError.RATE_NOT_ACHIEVABLE) }
        settle()
        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
        assertEquals(MonitorDetail.PERMISSION_REVOKED, host.state.value.detail)
    }

    @Test
    fun `a permission revoked under the running service is a problem`() {
        startHost()

        onEngineThread { source.fail(SensorSourceError.PERMISSION_DENIED) }
        settle()

        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
        assertEquals(MonitorDetail.PERMISSION_REVOKED, host.state.value.detail)
        assertEquals("sensor source: PERMISSION_DENIED", host.state.value.diagnostic)
    }

    @Test
    fun `a rate the platform will not deliver is degraded`() {
        startHost()

        onEngineThread { source.fail(SensorSourceError.RATE_NOT_ACHIEVABLE) }
        settle()

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.SENSOR_RATE_CAPPED, host.state.value.detail)
    }

    @Test
    fun `an unattributable sensor loss is degraded, and the stale watchdog escalates it`() {
        val engine = startHost()

        onEngineThread { source.fail(SensorSourceError.SENSOR_UNAVAILABLE) }
        settle()

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.SENSOR_LOST, host.state.value.detail)

        onEngineThread { engine.emit(EngineEvent.Degraded(3_000L, "no samples for 5001 ms", fatal = true)) }
        settle()
        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
        assertEquals(MonitorDetail.STREAM_STALE, host.state.value.detail)
    }

    @Test
    fun `an unknown source error is treated as a lost sensor`() {
        startHost()

        onEngineThread { source.fail(SensorSourceError.UNKNOWN) }
        settle()

        assertEquals(MonitorDetail.SENSOR_LOST, host.state.value.detail)
    }

    @Test
    fun `a source error on a phone with no accelerometer is a problem, not a lost sensor`() {
        val limited = hostOn(profileWithout(SensorChannel.ACCELEROMETER))

        onEngineThread { limited.fail(SensorSourceError.SENSOR_UNAVAILABLE) }
        settle()

        assertEquals(MonitorDetail.NO_ACCELEROMETER, host.state.value.detail)
    }

    @Test
    fun `a source that has run out of samples is a problem`() {
        startHost()

        onEngineThread { source.fail(SensorSourceError.STREAM_ENDED) }
        settle()

        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
        assertEquals(MonitorDetail.STREAM_STALE, host.state.value.detail)
    }

    @Test
    fun `the first change is published at once`() {
        startHost()
        settle()

        onEngineThread { source.fail(SensorSourceError.RATE_NOT_ACHIEVABLE) }

        assertEquals(MonitorDetail.SENSOR_RATE_CAPPED, host.state.value.detail)
    }

    @Test
    fun `a second change inside the same second is deferred`() {
        startHost()
        settle()
        onEngineThread { source.fail(SensorSourceError.RATE_NOT_ACHIEVABLE) }

        idleFor(100)
        onEngineThread { source.fail(SensorSourceError.PERMISSION_DENIED) }

        assertEquals(MonitorDetail.SENSOR_RATE_CAPPED, host.state.value.detail)

        idleFor(900)
        assertEquals(MonitorDetail.PERMISSION_REVOKED, host.state.value.detail)
    }

    @Test
    fun `a burst of changes collapses to the latest state, not the first deferred one`() {
        val engine = startHost()
        settle()

        onEngineThread { source.fail(SensorSourceError.RATE_NOT_ACHIEVABLE) }
        idleFor(100)
        onEngineThread { engine.emit(EngineEvent.Degraded(1L, "no samples", fatal = true)) }
        idleFor(100)
        onEngineThread { source.push(sample()) }
        idleFor(100)
        onEngineThread { source.fail(SensorSourceError.PERMISSION_DENIED) }

        settle()
        assertEquals(MonitorDetail.PERMISSION_REVOKED, host.state.value.detail)
    }

    @Test
    fun `a fall reaches the effects seam`() {
        val engine = startHost()
        val fall = verdict(isFall = true)

        onEngineThread { engine.emit(EngineEvent.FallDetected(5_000L, fall)) }

        assertEquals(1, effects.confirmed.size)
        assertSame(fall, effects.confirmed.single())
        assertTrue(effects.rejected.isEmpty())
    }

    @Test
    fun `a rejected candidate reaches the effects seam`() {
        val engine = startHost()
        val rejection = verdict(isFall = false, reason = SuppressionReason.RECOVERED_MOVEMENT)

        onEngineThread { engine.emit(EngineEvent.CandidateRejected(5_000L, rejection)) }

        assertEquals(1, effects.rejected.size)
        assertSame(rejection, effects.rejected.single())
        assertTrue(effects.confirmed.isEmpty())
    }

    @Test
    fun `heartbeats are kept for the watchdog`() {
        val engine = startHost()
        val beat = EngineEvent.Heartbeat(9_000L, EngineState.MONITORING, samplesProcessed = 120, droppedSamples = 0)

        onEngineThread { engine.emit(beat) }

        assertEquals(beat, host.lastHeartbeat)
        assertEquals(9_000L, host.lastHeartbeatNanos)
    }

    @Test
    fun `a host that is not running says so`() {
        assertEquals(MonitorHealthSource.NEVER, host.runningSinceNanos)
        assertEquals(MonitorHealthSource.NEVER, host.lastHeartbeatNanos)
    }

    @Test
    fun `a running host reports when it came up, on the clock the watchdog compares against`() {
        val before = timeSource.nowNanos()
        startHost()
        val after = timeSource.nowNanos()

        assertTrue(
            "runningSinceNanos ${host.runningSinceNanos} is not on TimeSource ($before..$after)",
            host.runningSinceNanos in before..after,
        )
        assertEquals(MonitorHealthSource.NEVER, host.lastHeartbeatNanos)
    }

    @Test
    fun `stopping clears both, so a killed service reads as absent rather than as stale`() {
        val engine = startHost()
        onEngineThread { engine.emit(EngineEvent.Heartbeat(1L, EngineState.MONITORING, 1, 0)) }

        stopHost()

        assertEquals(MonitorHealthSource.NEVER, host.runningSinceNanos)
        assertEquals(MonitorHealthSource.NEVER, host.lastHeartbeatNanos)
    }

    @Test
    fun `restart re-registers the sensors on a host that is already running`() {
        val engine = startHost()
        assertEquals(1, source.starts)

        host.restart()
        idle()

        assertEquals(1, source.stops)
        assertEquals(2, source.starts)
        assertEquals(1, engine.stops)
        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
    }

    @Test
    fun `restart stays on the one engine thread`() {
        startHost()
        val before = host.engineLooper

        host.restart()
        idle()

        assertSame(before, host.engineLooper)
    }

    @Test
    fun `restart on a stopped host simply starts it`() {
        host.restart()
        looper = host.engineLooper
        idle()
        settle()

        assertEquals(1, source.starts)
        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
    }

    @Test
    fun `a restart re-reads the device profile rather than inheriting the old causes`() {
        val limited = hostOn(profileWithout(SensorChannel.PRESSURE))
        assertEquals(MonitorDetail.NO_BAROMETER, host.state.value.detail)

        host.restart()
        idle()
        settle()

        assertEquals(MonitorDetail.NO_BAROMETER, host.state.value.detail)
        assertEquals(2, limited.starts)
    }

    @Test
    fun `an accuracy change is not a user-facing event either`() {
        startHost()

        onEngineThread {
            source.listener?.onAccuracyChanged(SensorChannel.GYROSCOPE, SensorAccuracy.UNRELIABLE)
        }
        settle()

        assertEquals(MonitorUiState(MonitorStatus.MONITORING), host.state.value)
    }

    @Test
    fun `a state change is not a user-facing event`() {
        val engine = startHost()

        onEngineThread {
            engine.emit(EngineEvent.StateChanged(1L, EngineState.MONITORING, EngineState.FREEFALL_CANDIDATE))
        }
        settle()

        assertEquals(MonitorUiState(MonitorStatus.MONITORING), host.state.value)
    }

    private class OneEngineFactory(private val engine: FakeEngine) : FallDetectionEngineFactory {
        override val id = "one-engine"

        override fun create(config: EngineConfig, timeSource: TimeSource, scheduler: Scheduler) = engine
    }

    private companion object {
        const val PUBLISH_THROTTLE_MILLIS = 1_001L
        const val NANOS_PER_MILLI = 1_000_000L
        const val MIN_PUBLISH_INTERVAL_MILLIS = EngineHostHarness.MIN_PUBLISH_INTERVAL_MILLIS

        const val ARMED_WAKE_TIMEOUT_NANOS = 5_000_000_000L
    }
}
