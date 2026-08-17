package com.checkyoursenior.guardian.model.incident

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FallStoryTest {
    @Test
    fun `a fall nothing was measured about makes no claims at all`() {
        val story = unmeasured().fallStory()

        assertEquals(emptyList(), story, "expected silence, got $story")
    }

    @Test
    fun `a phone with no barometer says nothing about the distance, not nought metres`() {
        val story = measured().copy(altitudeDropM = Float.NaN).fallStory()

        assertFalse(
            story.any { it.kind == FallFactKind.FELL_A_DISTANCE },
            "expected no distance claim, got $story",
        )
        assertTrue(story.any { it.kind == FallFactKind.LANDED_HARD }, story.toString())
    }

    @Test
    fun `an unavailable free-fall duration is silent rather than instant`() {
        val story = measured().copy(freefallDurationNanos = -1L).fallStory()

        assertFalse(story.any { it.kind == FallFactKind.FELL_FREELY }, story.toString())
    }

    @Test
    fun `everything measured is told once, in the order it happened`() {
        val story = measured().fallStory()

        assertEquals(FallFactKind.entries, story.map { it.kind })
    }

    @Test
    fun `a fact carries a number exactly when its kind has one to carry`() {
        measured().fallStory().forEach { fact ->
            assertEquals(
                fact.kind.decimals != null,
                fact.value != null,
                "$fact disagrees with its kind about whether it has a number",
            )
        }
    }

    @Test
    fun `the free fall is told in seconds, because nobody thinks in nanoseconds`() {
        val story = measured().copy(freefallDurationNanos = 310_000_000L).fallStory()

        assertEquals(0.31f, story.value(FallFactKind.FELL_FREELY))
    }

    @Test
    fun `stillness is told as a percentage of the time, not as a ratio`() {
        val story = measured().copy(immobilityRatio = 0.93f).fallStory()

        assertEquals(93f, story.value(FallFactKind.STAYED_STILL))
    }

    @Test
    fun `walking beforehand is told only when a cadence was actually seen`() {
        assertFalse(
            measured().copy(preFallGaitDetected = false).fallStory()
                .any { it.kind == FallFactKind.WALKING_BEFORE },
        )
    }

    @Test
    fun `the drop veto is reported when it had something to work with, and not otherwise`() {
        assertTrue(
            measured().copy(dropConfidence = 0.81f).fallStory()
                .any { it.kind == FallFactKind.NOT_A_DROPPED_PHONE },
        )
        assertFalse(
            measured().copy(dropConfidence = Float.NaN).fallStory()
                .any { it.kind == FallFactKind.NOT_A_DROPPED_PHONE },
        )
    }

    private fun List<FallFact>.value(kind: FallFactKind): Float? =
        firstOrNull { it.kind == kind }?.value

    private fun unmeasured() = FeatureRecord(
        freefallMinG = Float.NaN,
        freefallDurationNanos = -1L,
        freefallDepthRatio = Float.NaN,
        impactPeakG = Float.NaN,
        impactDelayNanos = -1L,
        impactPulseWidthNanos = -1L,
        impactJerk = Float.NaN,
        saturatedSampleCount = -1,
        impactEnergy = Float.NaN,
        reboundPeakCount = -1,
        highFrequencyRatio = Float.NaN,
        peakAngularRateRadS = Float.NaN,
        rotationAxisWanderDeg = Float.NaN,
        totalRotationDeg = Float.NaN,
        postureChangeDeg = Float.NaN,
        pressureDeltaHpa = Float.NaN,
        altitudeDropM = Float.NaN,
        pressureRateHpaPerS = Float.NaN,
        preFallGaitDetected = false,
        preFallStepCount = -1,
        postImpactActivityG = Float.NaN,
        immobilityRatio = Float.NaN,
        respirationBandEnergy = Float.NaN,
        fallConfidence = Float.NaN,
        dropConfidence = Float.NaN,
    )

    private fun measured() = unmeasured().copy(
        freefallMinG = 0.41f,
        freefallDurationNanos = 310_000_000L,
        impactPeakG = 4.2f,
        impactPulseWidthNanos = 58_000_000L,
        totalRotationDeg = 74f,
        rotationAxisWanderDeg = 21f,
        postureChangeDeg = 81f,
        altitudeDropM = 1.12f,
        immobilityRatio = 0.93f,
        respirationBandEnergy = 0.07f,
        preFallGaitDetected = true,
        preFallStepCount = 42,
        fallConfidence = 0.71f,
        dropConfidence = 0.22f,
    )
}
