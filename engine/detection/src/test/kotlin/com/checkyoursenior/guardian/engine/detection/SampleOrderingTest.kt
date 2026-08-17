package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.guardian.common.RingBuffer3f
import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SampleOrderingTest : EngineTestSupport() {
    @Test
    fun a_stream_whose_timing_has_collapsed_is_reported_as_Degraded() {
        val engine = started()
        engine.feed(reorderedStamps())

        val reported = orderingReports()
        assertEquals(1, reported.size, "expected one ordering report, got ${degradations.map { it.reason }}")
        assertFalse(reported.single().fatal, "worse evidence, not a blind monitor")
        assertTrue(
            "ACCELEROMETER" in reported.single().reason,
            "the reason must name the channel: ${reported.single().reason}",
        )
    }

    @Test
    fun the_measured_normal_case_is_not_reported() {
        val engine = started()
        engine.feed(jitteredStamps())

        assertEquals(emptyList(), orderingReports().map { it.reason })
    }

    @Test
    fun the_measured_normal_case_really_does_reorder_the_stream() {
        val buffer = RingBuffer3f(capacity = SAMPLE_COUNT)
        for (t in jitteredStamps()) buffer.add(t, 0f, 0f, GRAVITY)

        assertTrue(buffer.outOfOrderCount > 0, "the jittered stream produced no reordering at all")
        assertTrue(buffer.outOfOrderRatio < 0.10f, "measured ${buffer.outOfOrderRatio}, expected under 10 %")
        assertTrue(buffer.outOfOrderRatio > 0.005f, "measured ${buffer.outOfOrderRatio}, expected about 1.4 %")
    }

    @Test
    fun a_stream_under_the_shipped_limit_is_not_reported() {
        val engine = started()
        engine.feed(reorderedStamps(everyNth = 16))

        assertEquals(emptyList(), orderingReports().map { it.reason }, "6 % is under the shipped 10 %")
    }

    @Test
    fun a_stream_over_the_shipped_limit_is_reported() {
        val engine = started()
        engine.feed(reorderedStamps(everyNth = 7))

        assertEquals(1, orderingReports().size, "14 % is over the shipped 10 %")
    }

    @Test
    fun a_block_short_of_the_shipped_floor_is_not_judged_at_all() {
        val engine = started()
        engine.feed(reorderedStamps(count = 300))

        assertEquals(emptyList(), orderingReports().map { it.reason }, "300 is under the shipped 500")
    }

    @Test
    fun the_first_complete_block_is_judged() {
        val engine = started()
        engine.feed(reorderedStamps(count = 500))

        assertEquals(1, orderingReports().size, "500 is a complete block")
    }

    @Test
    fun a_stack_that_breaks_after_running_clean_is_still_reported() {
        val engine = started()
        engine.feed(cleanStamps(count = 10_000))
        assertEquals(emptyList(), orderingReports().map { it.reason }, "the clean run must be silent")

        engine.feed(reorderedStamps(count = 1_000, from = 10_001))

        assertEquals(1, orderingReports().size, "the collapse is invisible to a lifetime average")
    }

    @Test
    fun a_block_completes_across_many_ticks_at_the_cadence_a_host_actually_ticks_at() {
        val engine = started()

        engine.feedTicking(reorderedStamps(count = 600), samplesPerTick = 40)

        assertEquals(1, orderingReports().size, "the block never accumulated across ticks")
    }

    @Test
    fun ticking_does_not_let_a_short_run_be_judged_early() {
        val engine = started()
        engine.feedTicking(reorderedStamps(count = 480), samplesPerTick = 40)

        assertEquals(emptyList(), orderingReports().map { it.reason }, "480 is still under 500")
    }

    @Test
    fun every_buffered_channel_is_watched_not_only_the_accelerometer() {
        for (channel in listOf(SensorChannel.GYROSCOPE, SensorChannel.PRESSURE, SensorChannel.STEP_DETECTOR)) {
            val engine = started(profile = allChannels)
            engine.feed(reorderedStamps(), channel = channel)

            assertEquals(
                listOf(channel),
                orderingReports().map { report ->
                    SensorChannel.entries.first { it.name in report.reason }
                },
                "$channel was not watched",
            )
            events.clear()
        }
    }

    @Test
    fun two_bad_channels_are_two_reports_not_one() {
        val engine = started(profile = allChannels)
        engine.feed(reorderedStamps(), channel = SensorChannel.ACCELEROMETER)
        engine.feed(reorderedStamps(), channel = SensorChannel.PRESSURE)

        assertEquals(
            listOf("ACCELEROMETER", "PRESSURE"),
            orderingReports().map { report -> SensorChannel.entries.first { it.name in report.reason }.name },
        )
    }

    @Test
    fun it_is_said_once_and_not_on_every_block() {
        val engine = started()
        engine.feed(reorderedStamps())
        engine.feed(reorderedStamps(from = SAMPLE_COUNT + 1))

        assertEquals(1, orderingReports().size)
    }

    @Test
    fun a_bad_barometer_is_also_said_only_once() {
        val engine = started(profile = allChannels)
        engine.feed(reorderedStamps(), channel = SensorChannel.PRESSURE)
        engine.feed(reorderedStamps(from = SAMPLE_COUNT + 1), channel = SensorChannel.PRESSURE)

        assertEquals(1, orderingReports().size)
    }

    @Test
    fun a_restart_re_arms_the_report() {
        val engine = started()
        engine.feed(reorderedStamps())
        engine.start(DeviceSensorProfile.CONSERVATIVE_DEFAULT, sink)
        engine.feed(reorderedStamps())

        assertEquals(2, orderingReports().size)
    }

    private fun orderingReports() = degradations.filter { "out of order" in it.reason }

    private fun started(
        config: EngineConfig = EngineConfig(),
        profile: DeviceSensorProfile = DeviceSensorProfile.CONSERVATIVE_DEFAULT,
        ordering: OrderingReportPolicy = OrderingReportPolicy(),
    ): FallDetectionEngineImpl =
        FallDetectionEngineImpl(config, clock, scheduler, ordering).apply { start(profile, sink) }

    private val allChannels = DeviceSensorProfile(
        id = "all-channels",
        sensors = DeviceSensorProfile.CONSERVATIVE_DEFAULT.sensors +
            SensorSpec(SensorChannel.STEP_DETECTOR, 1f, 1f, 5f, 0, 0.01f),
    )

    private fun cleanStamps(count: Int, from: Int = 1) = LongArray(count) { (from + it) * STEP_NANOS }

    private fun reorderedStamps(count: Int = SAMPLE_COUNT, everyNth: Int = 2, from: Int = 1): LongArray {
        val stamps = cleanStamps(count, from)
        var i = 0
        while (i + 1 < count) {
            val held = stamps[i]
            stamps[i] = stamps[i + 1]
            stamps[i + 1] = held
            i += everyNth
        }
        return stamps
    }

    private fun jitteredStamps(): LongArray {
        val random = Random(seed = 11)
        return LongArray(SAMPLE_COUNT) {
            (it + 1) * STEP_NANOS + random.nextLong(-JITTER_NANOS, JITTER_NANOS + 1)
        }
    }

    private fun FallDetectionEngineImpl.feed(
        stamps: LongArray,
        channel: SensorChannel = SensorChannel.ACCELEROMETER,
    ) {
        for (t in stamps) {
            if (t > clock.nowNanos()) clock.advanceTo(t)
            onSample(
                when (channel) {
                    SensorChannel.PRESSURE, SensorChannel.STEP_DETECTOR -> ImuSample(t, channel, 1013f)
                    else -> ImuSample(t, channel, 0f, 0f, GRAVITY)
                },
            )
        }
        onTick(clock.nowNanos())
    }

    private fun FallDetectionEngineImpl.feedTicking(stamps: LongArray, samplesPerTick: Int) {
        stamps.forEachIndexed { i, t ->
            if (t > clock.nowNanos()) clock.advanceTo(t)
            onSample(ImuSample(t, SensorChannel.ACCELEROMETER, 0f, 0f, GRAVITY))
            if ((i + 1) % samplesPerTick == 0) onTick(clock.nowNanos())
        }
        onTick(clock.nowNanos())
    }

    private companion object {
        const val STEP_NANOS = 5_000_000L
        const val JITTER_NANOS = 3_000_000L

        const val SAMPLE_COUNT = 4_000
    }
}
