package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FreefallDetectorTest {
    private val config = EngineConfig()
    private val millis = 1_000_000L

    private fun FreefallDetector.feed(
        svmG: Float,
        durationMillis: Long,
        startNanos: Long,
        rateHz: Int = 200,
    ): Pair<Long, List<FreefallEpisode>> {
        val step = 1_000_000_000L / rateHz
        val episodes = mutableListOf<FreefallEpisode>()
        var t = startNanos
        val end = startNanos + durationMillis * millis
        while (t < end) {
            onSample(t, svmG)?.let { episodes += it }
            t += step
        }
        return t to episodes
    }

    @Test
    fun vector_1_ten_seconds_at_rest_produces_no_candidate() {
        val detector = FreefallDetector(config)
        val (_, episodes) = detector.feed(svmG = 1f, durationMillis = 10_000, startNanos = 0)

        assertTrue(episodes.isEmpty(), "rest produced ${episodes.size} candidates")
        assertTrue(!detector.isInEpisode)
    }

    @Test
    fun vector_7_sitting_down_hard_never_opens_an_episode() {
        val detector = FreefallDetector(config)
        var t = 0L
        var episodes = emptyList<FreefallEpisode>()
        detector.feed(1f, 1_000, t).let { (next, e) ->
            t = next
            episodes = episodes + e
        }
        detector.feed(3.1f, 80, t).let { (next, e) ->
            t = next
            episodes = episodes + e
        }
        detector.feed(1f, 1_000, t).let { (_, e) -> episodes = episodes + e }

        assertTrue(episodes.isEmpty(), "an impact with no weightlessness opened an episode")
    }

    @Test
    fun a_human_fall_episode_is_accepted_with_its_depth_recorded() {
        val detector = FreefallDetector(config)
        var t = 0L
        detector.feed(1f, 500, t).let { (next, _) -> t = next }
        detector.feed(0.45f, 320, t).let { (next, _) -> t = next }
        val (_, closing) = detector.feed(1f, 200, t)

        assertEquals(1, closing.size)
        val episode = closing.single()
        assertTrue(episode.isAccepted, "rejected with ${episode.rejection}")
        assertEquals(0.45f, episode.minG, 1e-4f)
        assertEquals(320.0, episode.durationNanos / 1e6, 10.0)
        assertEquals(0f, episode.depthRatio)
    }

    @Test
    fun a_rigid_drop_records_a_deep_clean_episode() {
        val detector = FreefallDetector(config)
        var t = 0L
        detector.feed(1f, 500, t).let { (next, _) -> t = next }
        detector.feed(0.05f, 452, t).let { (next, _) -> t = next }
        val (_, closing) = detector.feed(1f, 200, t)

        val episode = closing.single()
        assertTrue(episode.isAccepted)
        assertEquals(0.05f, episode.minG, 1e-4f)
        assertEquals(1f, episode.depthRatio, 0.01f, "a clean drop is entirely below 0.30 g")
    }

    @Test
    fun an_episode_shorter_than_the_minimum_is_rejected_with_a_reason() {
        val detector = FreefallDetector(config)
        var t = 0L
        detector.feed(1f, 500, t).let { (next, _) -> t = next }
        detector.feed(0.3f, 40, t).let { (next, _) -> t = next }
        val (_, closing) = detector.feed(1f, 200, t)

        val episode = closing.single()
        assertEquals(SuppressionReason.FREEFALL_TOO_SHORT, episode.rejection)
        assertEquals(0.3f, episode.minG, 1e-4f)
        assertTrue(episode.durationNanos > 0)
    }

    @Test
    fun an_episode_longer_than_the_maximum_is_rejected_without_waiting_for_the_exit() {
        val detector = FreefallDetector(config)
        var t = 0L
        detector.feed(1f, 500, t).let { (next, _) -> t = next }
        val (_, closing) = detector.feed(0.3f, 1_500, t)

        val episode = closing.single()
        assertEquals(SuppressionReason.FREEFALL_TOO_LONG, episode.rejection)
        assertTrue(
            episode.durationNanos <= config.freefallMaxDurationNanos + 10 * millis,
            "closed ${episode.durationNanos / 1e6} ms after the ${config.freefallMaxDurationNanos / 1e6} ms limit",
        )
        assertEquals(1, closing.size, "one rejection, not one per max-duration window")
    }

    @Test
    fun a_stuck_low_reading_produces_one_rejection_not_one_per_second() {
        val detector = FreefallDetector(config)
        var t = 0L
        detector.feed(1f, 200, t).let { (next, _) -> t = next }
        val (next, closing) = detector.feed(0.3f, 10_000, t)

        assertEquals(1, closing.size, "a stuck sensor produced ${closing.size} rejections in 10 s")
        assertEquals(SuppressionReason.FREEFALL_TOO_LONG, closing.single().rejection)

        var u = next
        detector.feed(1f, 200, u).let { (n, _) -> u = n }
        detector.feed(0.4f, 100, u).let { (n, _) -> u = n }
        assertTrue(detector.isInEpisode, "the detector never recovered after the suppression")
    }

    @Test
    fun hysteresis_stops_a_single_threshold_from_chattering() {
        val detector = FreefallDetector(config)
        var t = 0L
        var episodes = 0
        val step = 5 * millis
        repeat(80) { i ->
            val svm = if (i % 2 == 0) 0.60f else 0.70f
            detector.onSample(t, svm)?.let { episodes++ }
            t += step
        }

        assertEquals(0, episodes, "the gate chattered $episodes times")
        assertTrue(detector.isInEpisode, "the episode should still be open")
    }

    @Test
    fun the_episode_closes_only_above_the_exit_threshold() {
        val detector = FreefallDetector(config)
        detector.onSample(0, 0.5f)
        assertNull(detector.onSample(100 * millis, 0.75f), "closed below freefallExitG")
        assertTrue(detector.isInEpisode)

        val episode = detector.onSample(200 * millis, 0.85f)
        assertTrue(episode != null, "did not close above freefallExitG")
    }

    @Test
    fun a_NaN_sample_neither_opens_nor_closes_an_episode() {
        val detector = FreefallDetector(config)
        assertNull(detector.onSample(0, Float.NaN))
        assertTrue(!detector.isInEpisode)

        detector.onSample(millis, 0.4f)
        assertNull(detector.onSample(2 * millis, Float.NaN))
        assertTrue(detector.isInEpisode, "a NaN closed an open episode")
    }

    @Test
    fun the_FRAIL_profile_opens_on_a_shallower_dip_than_BALANCED() {
        val balanced = FreefallDetector(EngineConfig.forProfile(SensitivityProfile.BALANCED))
        val frail = FreefallDetector(EngineConfig.forProfile(SensitivityProfile.FRAIL))

        balanced.onSample(0, 0.70f)
        frail.onSample(0, 0.70f)

        assertTrue(!balanced.isInEpisode, "BALANCED opened on a 0.70 g dip")
        assertTrue(frail.isInEpisode, "FRAIL missed a 0.70 g dip — the corpus contains these")
    }

    @Test
    fun the_FRAIL_profile_accepts_a_shorter_episode() {
        val frail = FreefallDetector(EngineConfig.forProfile(SensitivityProfile.FRAIL))
        var t = 0L
        frail.feed(1f, 200, t).let { (next, _) -> t = next }
        frail.feed(0.7f, 65, t).let { (next, _) -> t = next }
        val (_, closing) = frail.feed(1f, 100, t)

        assertTrue(closing.single().isAccepted, "FRAIL rejected a 65 ms episode")
    }

    @Test
    fun reconfiguring_mid_episode_drops_the_partial_episode() {
        val detector = FreefallDetector(config)
        detector.onSample(0, 0.4f)
        assertTrue(detector.isInEpisode)

        detector.reconfigure(EngineConfig.forProfile(SensitivityProfile.LOW))
        assertTrue(!detector.isInEpisode)
    }

    @Test
    fun episode_boundaries_are_timestamp_driven_not_index_driven() {
        val dense = FreefallDetector(config)
        val sparse = FreefallDetector(config)

        var t = 0L
        dense.feed(1f, 200, t).let { (next, _) -> t = next }
        val (_, denseClosing) = run {
            var u = t
            dense.feed(0.45f, 300, u, rateHz = 400).let { (next, _) -> u = next }
            dense.feed(1f, 100, u, rateHz = 400)
        }

        var s = 0L
        sparse.feed(1f, 200, s, rateHz = 50).let { (next, _) -> s = next }
        val (_, sparseClosing) = run {
            var u = s
            sparse.feed(0.45f, 300, u, rateHz = 50).let { (next, _) -> u = next }
            sparse.feed(1f, 100, u, rateHz = 50)
        }

        assertEquals(
            denseClosing.single().durationNanos / 1e6,
            sparseClosing.single().durationNanos / 1e6,
            15.0,
            "duration depended on the sample rate",
        )
    }
}
