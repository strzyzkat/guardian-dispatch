package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineEvent
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SlumpEntryPathTest : EngineTestSupport() {
    private fun slump(rateHz: Int = 200, impactG: Float = 1.9f) =
        signal(rateHz = rateHz, accelNoiseG = 0.004f) {
            rest(seconds = 3.0)
            gait(seconds = 7.0, cadenceHz = 1.6, amplitudeG = 0.10f)
            tilt(degrees = 28f, overMillis = 400)
            impact(peakG = impactG, pulseMillis = 70, tailMillis = 100)
            tilt(degrees = 60f, overMillis = 400)
            descend(metres = 0.9f, overMillis = 700)
            still(seconds = 20.0, respirationG = 0.01f)
        }

    @Test
    fun vector_9_a_slump_with_no_free_fall_is_a_fall_on_frail() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.FRAIL))

        engine.play(slump())

        assertEquals(1, falls.size, "no fall; rejections: ${rejections.map { it.verdict.explanation }}")
        assertEquals(
            listOf(
                EngineState.MONITORING,
                EngineState.IMPACT_ANALYSIS,
                EngineState.IMMOBILITY_WATCH,
                EngineState.FALL_CONFIRMED,
            ),
            visitedStates,
        )
    }

    @Test
    fun vector_9_the_same_slump_is_only_too_weak_on_balanced() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.BALANCED))

        engine.play(slump())

        assertEquals(0, falls.size)
        assertEquals(SuppressionReason.IMPACT_TOO_WEAK, soleReason)
    }

    @Test
    fun a_slump_reports_the_three_free_fall_features_as_unmeasurable_and_not_as_zero() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.FRAIL))

        engine.play(slump())

        val f = falls.single().verdict.features
        assertTrue(f.freefallMinG.isNaN(), "freefallMinG was ${f.freefallMinG}")
        assertEquals(-1L, f.freefallDurationNanos)
        assertTrue(f.freefallDepthRatio.isNaN(), "freefallDepthRatio was ${f.freefallDepthRatio}")
        val explanation = falls.single().verdict.explanation
        assertTrue(explanation.contains("ff n/a/n/a"), explanation)

        assertTrue(f.postureChangeDeg > 60f, "postureChangeDeg ${f.postureChangeDeg}")
        assertTrue(f.preFallGaitDetected, "the walk before the collapse was not seen")

        assertEquals(88f, f.totalRotationDeg, 6f)
    }

    @Test
    fun a_slump_escalates_to_armed_before_its_impact() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.FRAIL))

        engine.play(slump())

        val armedAt = eventsOf<EngineEvent.TierRequested>().first { it.tier == SamplingTier.ARMED }.atNanos
        assertTrue(
            armedAt < falls.single().verdict.impactTimestampNanos,
            "ARMED was requested after the impact",
        )
    }

    @Test
    fun a_slump_during_the_cooldown_is_muted_like_any_other_candidate() {
        val config = EngineConfig.forProfile(SensitivityProfile.FRAIL)
        val engine = started(config)
        engine.play(slump())
        engine.notifyCancelled(clock.nowNanos())
        val tiersBefore = tiers.size
        val base = clock.nowNanos()

        engine.play(
            signal(rateHz = 200, accelNoiseG = 0.004f, withBarometer = false) {
                rest(seconds = 1.0)
                tilt(degrees = 28f, overMillis = 400)
                impact(peakG = 3.0f, pulseMillis = 70, tailMillis = 100)
                still(seconds = 2.0)
            }.map { it.copy(timestampNanos = it.timestampNanos + base) },
        )

        assertEquals(SuppressionReason.ENGINE_MUTED, soleReason)
        assertEquals(EngineState.COOLDOWN, engine.state)
        assertEquals(tiersBefore, tiers.size, "a muted slump still escalated to ARMED")
    }

    @Test
    fun a_free_fall_does_not_also_arrive_through_the_slump_door() {
        val engine = started(EngineConfig.forProfile(SensitivityProfile.FRAIL))

        engine.play(humanFall())

        assertEquals(1, falls.size + rejections.size, "one fall produced ${falls.size + rejections.size} candidates")
        assertTrue(visitedStates.contains(EngineState.FREEFALL_CANDIDATE), "it came in through the wrong door")
    }
}
