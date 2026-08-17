package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EngineHostDormancyTest {
    private val h = EngineHostHarness()

    private val source get() = h.source
    private val host get() = h.host
    private val wakeGate get() = h.wakeGate
    private val dormancyPlatform get() = h.dormancyPlatform

    @After
    fun tearDown() = h.tearDown()

    private fun stillSample() = ImuSample(
        timestampNanos = h.timeSource.nowNanos(),
        channel = SensorChannel.ACCELEROMETER,
        v0 = 0f,
        v1 = 0f,
        v2 = 9.80665f,
    )

    private fun tier(engine: FakeEngine, tier: SamplingTier) =
        h.onEngineThread { engine.emit(EngineEvent.TierRequested(atNanos = 1_000L, tier = tier)) }

    private fun driveToDormant(): FakeEngine {
        val engine = h.startHost()
        h.onEngineThread { source.push(stillSample()) }
        h.idleFor(EngineHostHarness.TEN_MINUTES_MILLIS + EngineHostHarness.TICK_MARGIN_MILLIS)
        h.settle()
        return engine
    }

    @Test
    fun `ten still minutes on a charger put the sensor stack into DORMANT`() {
        driveToDormant()

        assertEquals(listOf(SamplingTier.DORMANT), source.tierRequests)
        assertEquals(SamplingTier.DORMANT, source.currentTier)
        assertTrue(host.dormant)
    }

    @Test
    fun `the tier change reaches the source on the engine thread, like every other one`() {
        driveToDormant()

        assertEquals(h.looper?.thread, source.lastTierRequestThread)
    }

    @Test
    fun `entering DORMANT takes no wakelock`() {
        driveToDormant()

        assertEquals(emptyList<String>(), wakeGate.calls)
    }

    @Test
    fun `dropping into DORMANT releases a wakelock the engine had taken`() {
        val engine = h.startHost()
        tier(engine, SamplingTier.ARMED)
        assertTrue(wakeGate.isHeld)

        h.onEngineThread { source.push(stillSample()) }
        h.idleFor(EngineHostHarness.TEN_MINUTES_MILLIS + EngineHostHarness.TICK_MARGIN_MILLIS)
        h.settle()

        assertEquals(SamplingTier.DORMANT, source.currentTier)
        assertEquals(listOf("acquire", "release"), wakeGate.calls)
    }

    @Test
    fun `a candidate in flight keeps the accelerometer, however still the phone had been`() {
        val engine = h.startHost()
        h.onEngineThread { source.push(stillSample()) }
        h.idleFor(EngineHostHarness.TEN_MINUTES_MILLIS / 2)

        tier(engine, SamplingTier.ARMED)
        h.idleFor(EngineHostHarness.TEN_MINUTES_MILLIS + EngineHostHarness.TICK_MARGIN_MILLIS)
        h.settle()

        assertFalse("a candidate resolved into DORMANT loses the accelerometer mid-incident", host.dormant)
        assertEquals(listOf(SamplingTier.ARMED), source.tierRequests)
    }

    @Test
    fun `a dormant host does not report the silence it asked for`() {
        val engine = driveToDormant()

        h.onEngineThread { engine.emit(EngineEvent.Degraded(2_000L, "no samples for 5001 ms", fatal = true)) }
        h.settle()

        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
        assertNull(host.state.value.detail)
    }

    @Test
    fun `a dormant host still reports the degradations that are not about silence`() {
        val engine = driveToDormant()

        h.onEngineThread {
            engine.emit(EngineEvent.Degraded(2_000L, "escalation to ARMED never raised the rate", fatal = false))
        }
        h.settle()

        assertEquals(MonitorStatus.DEGRADED, host.state.value.status)
        assertEquals(MonitorDetail.SENSOR_RATE_CAPPED, host.state.value.detail)
    }

    @Test
    fun `significant motion brings the stack back to VIGILANT`() {
        driveToDormant()

        dormancyPlatform.fireMotion()
        h.idle()
        h.settle()

        assertEquals(listOf(SamplingTier.DORMANT, SamplingTier.VIGILANT), source.tierRequests)
        assertFalse(host.dormant)
    }

    @Test
    fun `stopping the host disarms the way out, which outlives it otherwise`() {
        driveToDormant()

        h.stopHost()

        assertFalse(dormancyPlatform.motionArmed)
        assertFalse(dormancyPlatform.stationaryArmed)
        assertFalse("a stopped host is not dormant; it is not anything", host.dormant)
    }

    @Test
    fun `a phone in use never reaches the tier`() {
        dormancyPlatform.isScreenOn = true
        h.startHost()
        h.onEngineThread { source.push(stillSample()) }
        h.idleFor(EngineHostHarness.TEN_MINUTES_MILLIS + EngineHostHarness.TICK_MARGIN_MILLIS)
        h.settle()

        assertEquals(emptyList<SamplingTier>(), source.tierRequests)
        assertFalse(host.dormant)
    }

    @Test
    fun `the silence a dormant tier asked for reaches the screen in neither half`() {
        val engine = driveToDormant()

        h.onEngineThread {
            engine.emit(EngineEvent.Degraded(2_000L, "escalation to ARMED took 212 ms", fatal = false))
            engine.emit(EngineEvent.Degraded(2_001L, "ACCELEROMETER: 14 % out of order", fatal = false))
            engine.emit(EngineEvent.Degraded(9_000_000_000L, "no samples for 9000 ms", fatal = true))
        }
        h.settle()

        assertEquals(
            "the two reportable degradations still raise their own banner",
            MonitorDetail.SENSOR_RATE_CAPPED,
            host.state.value.detail,
        )
        assertEquals(
            "the suppressed sentence must not survive to the coalescer's trailing edge",
            "ACCELEROMETER: 14 % out of order",
            host.state.value.diagnostic,
        )
    }
}
