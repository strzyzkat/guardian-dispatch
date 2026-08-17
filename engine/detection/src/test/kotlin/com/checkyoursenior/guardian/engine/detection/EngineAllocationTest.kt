package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.guardian.common.AllocationProbe
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EngineAllocationTest : EngineTestSupport() {
    @Test
    fun a_hundred_thousand_quiet_samples_allocate_under_the_budget() {
        assumeTrue(AllocationProbe.isSupported, "this JVM cannot measure thread allocation")

        val stream = quietStream(SAMPLE_BUDGET)
        val warmup = quietStream(WARMUP_SAMPLES)

        val allocated = bestOfThree(
            setUp = { Run().primed(warmup) },
            measure = { engine -> for (i in stream.indices) engine.onSample(stream[i]) },
        )

        val opened = Run().also { it.primed(stream) }.rejectionReasons()
        assertEquals(emptyList(), opened, "the quiet stream opened a candidate")

        assertTrue(
            allocated < ALLOCATION_BUDGET_BYTES,
            "onSample allocated $allocated bytes over ${stream.size} samples, budget " +
                "$ALLOCATION_BUDGET_BYTES (${allocated.toDouble() / stream.size} bytes/sample)",
        )
    }

    @Test
    fun the_hot_path_stays_clean_while_a_candidate_is_open() {
        assumeTrue(AllocationProbe.isSupported, "this JVM cannot measure thread allocation")

        val fall = humanFall(stillSeconds = 30.0)
        val impactIndex = fall.indexOfFirst { it.timestampNanos > IMPACT_AT_NANOS }
        val prefix = fall.subList(0, impactIndex)
        val tail = fall.subList(impactIndex, fall.size)

        val allocated = bestOfThree(
            setUp = { Run().primed(prefix) },
            measure = { engine -> for (i in tail.indices) engine.onSample(tail[i]) },
        )

        assertTrue(
            allocated < ALLOCATION_BUDGET_BYTES,
            "onSample allocated $allocated bytes over ${tail.size} post-impact samples, budget " +
                "$ALLOCATION_BUDGET_BYTES",
        )
    }

    @Test
    fun the_verdict_path_allocates_but_only_once_per_incident() {
        assumeTrue(AllocationProbe.isSupported, "this JVM cannot measure thread allocation")

        Run().playOneFall()

        val run = Run()
        val before = AllocationProbe.threadAllocatedBytes()
        run.playOneFall()
        val allocated = AllocationProbe.threadAllocatedBytes() - before

        assertEquals(1, run.fallCount(), "expected one fall, got ${run.rejectionReasons()}")
        assertTrue(
            allocated < INCIDENT_CEILING_BYTES,
            "one incident allocated $allocated bytes, ceiling $INCIDENT_CEILING_BYTES",
        )
    }

    private fun bestOfThree(
        setUp: () -> FallDetectionEngineImpl,
        measure: (FallDetectionEngineImpl) -> Unit,
    ): Long {
        var best = Long.MAX_VALUE
        repeat(PASSES) {
            val engine = setUp()
            val before = AllocationProbe.threadAllocatedBytes()
            measure(engine)
            best = minOf(best, AllocationProbe.threadAllocatedBytes() - before)
        }
        return best
    }

    private fun quietStream(samples: Int): List<ImuSample> {
        val stream = signal(rateHz = RATE_HZ, accelNoiseG = 0.004f) {
            rest(seconds = samples / (MIN_CHANNELS_PER_STEP * RATE_HZ))
        }
        assertTrue(stream.size >= samples, "the quiet stream is ${stream.size} samples, wanted $samples")
        return stream.take(samples)
    }

    private class Run : EngineTestSupport() {
        fun primed(samples: List<ImuSample>): FallDetectionEngineImpl {
            val engine = started()
            for (i in samples.indices) engine.onSample(samples[i])
            return engine
        }

        fun playOneFall() = started().play(humanFall(stillSeconds = INCIDENT_STILL_SECONDS))
        fun fallCount() = falls.size
        fun rejectionReasons() = rejections.map { it.verdict.explanation }
    }

    private companion object {
        const val SAMPLE_BUDGET = 100_000
        const val ALLOCATION_BUDGET_BYTES = 64L * 1024L

        const val WARMUP_SAMPLES = 20_000
        const val PASSES = 3
        const val RATE_HZ = 100

        const val MIN_CHANNELS_PER_STEP = 2.0

        const val IMPACT_AT_NANOS = 9_400_000_000L

        const val INCIDENT_STILL_SECONDS = 18.0

        const val INCIDENT_CEILING_BYTES = 3L * 1024L * 1024L
    }
}
