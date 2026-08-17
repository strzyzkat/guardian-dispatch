package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSourceError
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EngineHostChaosTest {
    private val h = EngineHostHarness()

    private val source get() = h.source
    private val host get() = h.host

    @After
    fun tearDown() = h.tearDown()

    private fun startHost() = h.startHost()

    private fun push(sample: ImuSample) {
        h.onEngineThread { source.push(sample) }
        h.settle()
    }

    private fun poisonSample(timestampNanos: Long) = ImuSample(
        timestampNanos = timestampNanos,
        channel = SensorChannel.ACCELEROMETER,
        v0 = Float.NaN,
        v1 = Float.NaN,
        v2 = Float.NaN,
        accuracy = SensorAccuracy.HIGH,
    )

    private fun goodSample(timestampNanos: Long) = ImuSample(
        timestampNanos = timestampNanos,
        channel = SensorChannel.ACCELEROMETER,
        v0 = 0f,
        v1 = 0f,
        v2 = GRAVITY_MS2,
    )

    private fun reportStaleStream(engine: FakeEngine) {
        h.onEngineThread {
            engine.emit(EngineEvent.Degraded(h.timeSource.nowNanos(), "no samples for 5001 ms", fatal = true))
        }
        h.settle()
        assertEquals(
            "the fixture did not reach the state it is about to test",
            MonitorDetail.STREAM_STALE,
            host.state.value.detail,
        )
    }

    @Test
    fun `a stream that has gone all-NaN does not report itself healthy`() {
        val engine = startHost()
        reportStaleStream(engine)

        push(poisonSample(1_000_000L))
        push(poisonSample(2_000_000L))

        assertEquals(
            "a sample the engine rejected is not evidence the stream recovered",
            MonitorDetail.STREAM_STALE,
            host.state.value.detail,
        )
        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
    }

    @Test
    fun `a usable sample after the hole still clears it`() {
        val engine = startHost()
        reportStaleStream(engine)

        push(goodSample(1_000_000L))

        assertNotEquals(MonitorDetail.STREAM_STALE, host.state.value.detail)
        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
    }

    @Test
    fun `a stream that breaks and then heals reports both`() {
        val engine = startHost()
        reportStaleStream(engine)
        push(poisonSample(1_000_000L))
        val whileBroken = host.state.value.detail

        push(goodSample(2_000_000L))

        assertEquals(
            listOf(MonitorDetail.STREAM_STALE, MonitorStatus.MONITORING),
            listOf(whileBroken, host.state.value.status),
        )
    }

    @Test
    fun `timestamps that repeat and step backwards do not stall the host`() {
        val engine = startHost()
        val ticksBefore = engine.ticks.size

        push(goodSample(5_000_000_000L))
        push(goodSample(5_000_000_000L))
        push(goodSample(1_000_000_000L))
        push(goodSample(1_000_000_000L))

        assertEquals(MonitorStatus.MONITORING, host.state.value.status)
        assertEquals(4, engine.samples.size - engine.samples.count { it.timestampNanos == 0L })
        assertNotEquals(
            "the host stopped ticking once the stream stepped backwards",
            ticksBefore,
            engine.ticks.size,
        )
    }

    @Test
    fun `a sensor unregistered mid-stream becomes a problem the user can see`() {
        val engine = startHost()
        push(goodSample(1_000_000L))
        assertEquals(MonitorStatus.MONITORING, host.state.value.status)

        reportStaleStream(engine)

        assertEquals(MonitorStatus.PROBLEM, host.state.value.status)
    }

    @Test
    fun `a permission granted back is not a problem for the rest of the process`() {
        startHost()
        h.onEngineThread { source.fail(SensorSourceError.PERMISSION_DENIED) }
        h.settle()
        assertEquals(MonitorDetail.PERMISSION_REVOKED, host.state.value.detail)

        h.onEngineThread { host.restart() }
        h.idle()
        h.settle()

        assertEquals(
            "a restart is what clears a permission cause, and it did not",
            MonitorStatus.MONITORING,
            host.state.value.status,
        )
    }

    private companion object {
        const val GRAVITY_MS2 = 9.80665f
    }
}
