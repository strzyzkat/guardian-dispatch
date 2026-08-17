package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EngineHostCaptureTest {
    private val h = EngineHostHarness()

    @After
    fun tearDown() = h.tearDown()

    @Test
    fun `the window asked for is the ring buffer's, centred on the impact`() {
        val engine = h.startHost()
        engine.ringBuffer = SAMPLES

        val capture = h.onEngineThreadReturning { h.host.capture(IMPACT_NANOS) }

        assertEquals(
            listOf(Triple(IMPACT_NANOS, HALF_WINDOW_NANOS, HALF_WINDOW_NANOS)),
            engine.snapshotRequests,
        )
        assertEquals(SAMPLES, capture.samples)
    }

    @Test
    fun `CONTRACT_R4 the buffer is read on the engine thread and on no other`() {
        val engine = h.startHost()

        h.onEngineThread { h.host.capture(IMPACT_NANOS) }

        assertSame(h.looper?.thread, engine.lastSnapshotThread)
        assertNotEquals(Thread.currentThread(), engine.lastSnapshotThread)
    }

    @Test
    fun `the capture carries the profile and the sensitivity the header has to declare`() {
        h.startHost()

        val capture = h.onEngineThreadReturning { h.host.capture(IMPACT_NANOS) }

        assertEquals(DeviceSensorProfile.CONSERVATIVE_DEFAULT, capture.profile)
        assertEquals(h.config.sensitivityProfile, capture.sensitivityProfile)
    }

    @Test
    fun `a source that does not measure itself contributes no rate, not a zero`() {
        h.startHost()

        val capture = h.onEngineThreadReturning { h.host.capture(IMPACT_NANOS) }

        assertEquals(TraceCapture.UNMEASURED_RATE_HZ, capture.achievedRateHz)
    }

    @Test
    fun `a host that is not running answers an empty window rather than throwing`() {
        val capture = h.host.capture(IMPACT_NANOS)

        assertEquals(emptyList<ImuSample>(), capture.samples)
        assertEquals(DeviceSensorProfile.CONSERVATIVE_DEFAULT, capture.profile)
        assertEquals(SensitivityProfile.BALANCED, capture.sensitivityProfile)
        assertEquals(TraceCapture.UNMEASURED_RATE_HZ, capture.achievedRateHz)
    }

    private companion object {
        const val IMPACT_NANOS = 60_000_000_000L

        const val HALF_WINDOW_NANOS = 15_000_000_000L

        val SAMPLES = listOf(ImuSample(1_000L, SensorChannel.ACCELEROMETER, 0f, 0f, 9.8f))
    }
}
