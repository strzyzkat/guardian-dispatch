package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchdogTest {
    private val config = EngineConfig()

    private val staleAfter = config.heartbeatPeriodNanos * 3

    @Test
    fun `monitoring disabled stands the watchdog down and cancels both schedules`() {
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(enabled = FakeEnabledStore(enabled = false), platform = platform)

        val verdict = watchdog.check(WatchdogTrigger.PERIODIC_WORK)

        assertEquals(WatchdogAction.STAND_DOWN, verdict.action)
        assertEquals(listOf("cancelWork", "cancelAlarm"), platform.calls)
        assertEquals(0, platform.starts)
    }

    @Test
    fun `a disabled monitor is not restarted however dead it looks`() {
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(
            enabled = FakeEnabledStore(enabled = false),
            health = FakeHealthSource(runningSinceNanos = MonitorHealthSource.NEVER),
            platform = platform,
        )

        watchdog.check(WatchdogTrigger.HEARTBEAT_ALARM)

        assertEquals(0, platform.starts)
    }

    @Test
    fun `an enabled monitor with no host is restarted and the gap recorded`() {
        val effects = RecordingEffects()
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = MonitorHealthSource.NEVER),
            clock = SettableClock(nanos = 7_000_000_000L),
            effects = effects,
            platform = platform,
        )

        val verdict = watchdog.check(WatchdogTrigger.PERIODIC_WORK)

        assertEquals(WatchdogAction.RESTART, verdict.action)
        assertEquals(ServiceGapReason.SERVICE_NOT_RUNNING, verdict.gap?.reason)
        assertEquals(WatchdogTrigger.PERIODIC_WORK, verdict.gap?.trigger)
        assertEquals(7_000_000_000L, verdict.gap?.detectedAtNanos)
        assertEquals(ServiceGap.UNKNOWN_GAP, verdict.gap?.gapNanos)
        assertEquals(listOf(verdict.gap), effects.gaps)
        assertEquals(1, platform.starts)
    }

    @Test
    fun `the same absence found at boot is recorded as a reboot, not as a fault`() {
        val effects = RecordingEffects()
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = MonitorHealthSource.NEVER),
            effects = effects,
        )

        val verdict = watchdog.check(WatchdogTrigger.BOOT)

        assertEquals(WatchdogAction.RESTART, verdict.action)
        assertEquals(ServiceGapReason.DEVICE_REBOOTED, verdict.gap?.reason)
        assertEquals(1, effects.gaps.size)
    }

    @Test
    fun `a fresh heartbeat is left alone`() {
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = 0L, lastHeartbeatNanos = staleAfter),
            clock = SettableClock(nanos = staleAfter + config.heartbeatPeriodNanos),
            platform = platform,
        )

        val verdict = watchdog.check(WatchdogTrigger.HEARTBEAT_ALARM)

        assertEquals(WatchdogAction.NOTHING, verdict.action)
        assertEquals(0, platform.starts)
    }

    @Test
    fun `a stale heartbeat restarts the host it is running on`() {
        val effects = RecordingEffects()
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = 0L, lastHeartbeatNanos = 1_000L),
            clock = SettableClock(nanos = 1_000L + staleAfter + 1),
            effects = effects,
        )

        val verdict = watchdog.check(WatchdogTrigger.PERIODIC_WORK)

        assertEquals(WatchdogAction.RESTART, verdict.action)
        assertEquals(ServiceGapReason.STREAM_STALE, verdict.gap?.reason)
        assertEquals(staleAfter + 1, verdict.gap?.gapNanos)
        assertEquals(1, effects.gaps.size)
    }

    @Test
    fun `a dormant host is silent on purpose and is left alone`() {
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = 0L, lastHeartbeatNanos = 1_000L, dormant = true),
            clock = SettableClock(nanos = 8 * 3_600_000_000_000L),
            platform = platform,
        )

        val verdict = watchdog.check(WatchdogTrigger.HEARTBEAT_ALARM)

        assertEquals(WatchdogAction.NOTHING, verdict.action)
        assertEquals(0, platform.starts)
        assertEquals(listOf("enqueue", "armAlarm"), platform.calls)
    }

    @Test
    fun `a killed process is restarted however dormant it used to be`() {
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = MonitorHealthSource.NEVER, dormant = true),
            clock = SettableClock(nanos = 8 * 3_600_000_000_000L),
        )

        val verdict = watchdog.check(WatchdogTrigger.PERIODIC_WORK)

        assertEquals(WatchdogAction.RESTART, verdict.action)
        assertEquals(ServiceGapReason.SERVICE_NOT_RUNNING, verdict.gap?.reason)
    }

    @Test
    fun `the stale threshold is three heartbeats, not one`() {
        val health = FakeHealthSource(runningSinceNanos = 0L, lastHeartbeatNanos = 0L)
        val clock = SettableClock()
        val watchdog = watchdogOver(health = health, clock = clock)

        clock.nanos = staleAfter
        assertEquals(WatchdogAction.NOTHING, watchdog.assess(clock.nanos, WatchdogTrigger.PERIODIC_WORK).action)

        clock.nanos = staleAfter + 1
        assertEquals(WatchdogAction.RESTART, watchdog.assess(clock.nanos, WatchdogTrigger.PERIODIC_WORK).action)
    }

    @Test
    fun `a host that has just started is not restarted for never having beaten`() {
        val watchdog = watchdogOver(
            health = FakeHealthSource(
                runningSinceNanos = 5_000_000_000L,
                lastHeartbeatNanos = MonitorHealthSource.NEVER,
            ),
            clock = SettableClock(nanos = 5_000_000_000L + staleAfter),
        )

        assertEquals(WatchdogAction.NOTHING, watchdog.check(WatchdogTrigger.HEARTBEAT_ALARM).action)
    }

    @Test
    fun `a host that started and then went silent is still restarted`() {
        val watchdog = watchdogOver(
            health = FakeHealthSource(
                runningSinceNanos = 5_000_000_000L,
                lastHeartbeatNanos = MonitorHealthSource.NEVER,
            ),
            clock = SettableClock(nanos = 5_000_000_000L + staleAfter + 1),
        )

        val verdict = watchdog.check(WatchdogTrigger.HEARTBEAT_ALARM)

        assertEquals(WatchdogAction.RESTART, verdict.action)
        assertEquals(ServiceGapReason.STREAM_STALE, verdict.gap?.reason)
    }

    @Test
    fun `every healthy check re-arms both schedules`() {
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = 0L, lastHeartbeatNanos = 0L),
            platform = platform,
        )

        watchdog.check(WatchdogTrigger.HEARTBEAT_ALARM)

        assertEquals(listOf("enqueue", "armAlarm"), platform.calls)
    }

    @Test
    fun `a restarting check also re-arms both schedules`() {
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(platform = platform)

        watchdog.check(WatchdogTrigger.BOOT)

        assertEquals(listOf("start", "enqueue", "armAlarm"), platform.calls)
    }

    @Test
    fun `the gap is recorded before the restart is attempted`() {
        val calls = mutableListOf<String>()
        val effects = LoggingEffects(calls)
        val platform = RecordingWatchdogPlatform(
            refusal = IllegalStateException("not allowed"),
            calls = calls,
        )
        val watchdog = Watchdog(FakeEnabledStore(), FakeHealthSource(), SettableClock(), effects, platform, config)

        watchdog.check(WatchdogTrigger.PERIODIC_WORK)

        assertEquals(listOf("gap", "start", "enqueue", "armAlarm"), calls)
        assertEquals(1, effects.gaps.size)
    }

    @Test
    fun `a refused restart is reported rather than swallowed`() {
        val refusal = IllegalStateException("ForegroundServiceStartNotAllowedException")
        val watchdog = watchdogOver(platform = RecordingWatchdogPlatform(refusal = refusal))

        val verdict = watchdog.check(WatchdogTrigger.PERIODIC_WORK)

        assertSame(refusal, verdict.refusal)
        assertSame(verdict, watchdog.lastVerdict)
    }

    @Test
    fun `a successful restart carries no refusal`() {
        val watchdog = watchdogOver()

        assertNull(watchdog.check(WatchdogTrigger.BOOT).refusal)
    }

    @Test
    fun `the last verdict is published for the diagnostics screen`() {
        val watchdog = watchdogOver()

        assertNull(watchdog.lastVerdict)
        val verdict = watchdog.check(WatchdogTrigger.BOOT)
        assertSame(verdict, watchdog.lastVerdict)
    }

    @Test
    fun `starting monitoring records the intent and arms both schedules`() {
        val store = FakeEnabledStore(enabled = false)
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(enabled = store, platform = platform)

        watchdog.onMonitoringEnabled(true)

        assertTrue(store.enabled)
        assertEquals(listOf("enqueue", "armAlarm"), platform.calls)
    }

    @Test
    fun `stopping monitoring clears the intent and cancels both schedules`() {
        val store = FakeEnabledStore(enabled = true)
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(enabled = store, platform = platform)

        watchdog.onMonitoringEnabled(false)

        assertEquals(false, store.enabled)
        assertEquals(listOf("cancelWork", "cancelAlarm"), platform.calls)
    }

    @Test
    fun `a flag that did not reach disk is reported and the schedules are armed anyway`() {
        val store = FakeEnabledStore(enabled = false).apply { persists = false }
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(enabled = store, platform = platform)

        val saved = watchdog.onMonitoringEnabled(true)

        assertEquals(false, saved)
        assertEquals(listOf("enqueue", "armAlarm"), platform.calls)
        assertTrue(store.enabled)
    }

    @Test
    fun `a lost stop is not reported as a problem`() {
        val store = FakeEnabledStore(enabled = true).apply { persists = false }
        val watchdog = watchdogOver(enabled = store)

        assertTrue(watchdog.onMonitoringEnabled(false))
    }

    @Test
    fun `a flag that reached disk reports success`() {
        val store = FakeEnabledStore(enabled = false)

        assertTrue(watchdogOver(enabled = store).onMonitoringEnabled(true))
    }

    @Test
    fun `enabling monitoring does not start the service that is enabling it`() {
        val platform = RecordingWatchdogPlatform()
        val watchdog = watchdogOver(
            health = FakeHealthSource(runningSinceNanos = MonitorHealthSource.NEVER),
            platform = platform,
        )

        watchdog.onMonitoringEnabled(true)

        assertEquals(0, platform.starts)
    }
}
