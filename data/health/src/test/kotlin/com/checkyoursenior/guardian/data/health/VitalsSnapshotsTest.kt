package com.checkyoursenior.guardian.data.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VitalsSnapshotsTest {
    private val impact = 1_700_000_000_000L

    private fun reading(offsetMillis: Long, bpm: Int) = HeartRateReading(impact + offsetMillis, bpm)

    @Test
    fun `the reading either side of the impact is the nearest one on that side`() {
        val snapshot = vitalsFrom(
            impactEpochMillis = impact,
            readings = listOf(
                reading(-240_000, 68),
                reading(-30_000, 72),
                reading(15_000, 118),
                reading(45_000, 131),
            ),
            stepsInPriorHour = null,
        )

        assertEquals(72, snapshot.heartRateBpmBefore)
        assertEquals(131, snapshot.heartRateBpmAfter)
    }

    @Test
    fun `every reading after the impact is carried, in time order`() {
        val snapshot = vitalsFrom(
            impactEpochMillis = impact,
            readings = listOf(reading(-30_000, 72), reading(45_000, 131), reading(15_000, 118)),
            stepsInPriorHour = null,
        )

        assertEquals(listOf(118, 131), snapshot.heartRateSamplesAfter)
    }

    @Test
    fun `readings are sorted, because nothing about the source promises an order`() {
        val snapshot = vitalsFrom(
            impactEpochMillis = impact,
            readings = listOf(reading(-10_000, 70), reading(-240_000, 61), reading(60_000, 140)),
            stepsInPriorHour = null,
        )

        assertEquals(70, snapshot.heartRateBpmBefore)
        assertEquals(140, snapshot.heartRateBpmAfter)
    }

    @Test
    fun `a reading at the impact instant counts as before it`() {
        val snapshot = vitalsFrom(
            impactEpochMillis = impact,
            readings = listOf(reading(0, 74)),
            stepsInPriorHour = null,
        )

        assertEquals(74, snapshot.heartRateBpmBefore)
        assertNull(snapshot.heartRateBpmAfter)
        assertTrue(snapshot.heartRateSamplesAfter.isEmpty())
    }

    @Test
    fun `nothing before the fall is a null, not a zero`() {
        val snapshot = vitalsFrom(impact, listOf(reading(20_000, 122)), stepsInPriorHour = null)

        assertNull(snapshot.heartRateBpmBefore)
        assertEquals(122, snapshot.heartRateBpmAfter)
    }

    @Test
    fun `nothing after the fall is a null and an empty series`() {
        val snapshot = vitalsFrom(impact, listOf(reading(-20_000, 66)), stepsInPriorHour = null)

        assertNull(snapshot.heartRateBpmAfter)
        assertTrue(snapshot.heartRateSamplesAfter.isEmpty())
    }

    @Test
    fun `an empty window is still an available snapshot`() {
        val snapshot = vitalsFrom(impact, emptyList(), stepsInPriorHour = null)

        assertTrue(snapshot.available)
        assertNull(snapshot.unavailableReason)
        assertNull(snapshot.heartRateBpmBefore)
        assertNull(snapshot.heartRateBpmAfter)
    }

    @Test
    fun `the step count is carried through, including a zero`() {
        assertEquals(0L, vitalsFrom(impact, emptyList(), stepsInPriorHour = 0L).stepsInPriorHour)
        assertEquals(3_400L, vitalsFrom(impact, emptyList(), stepsInPriorHour = 3_400L).stepsInPriorHour)
        assertNull(vitalsFrom(impact, emptyList(), stepsInPriorHour = null).stepsInPriorHour)
    }

    @Test
    fun `an unavailable snapshot carries the reason and no readings`() {
        val snapshot = vitalsUnavailable("Health Connect is not installed on this phone")

        assertFalse(snapshot.available)
        assertEquals("Health Connect is not installed on this phone", snapshot.unavailableReason)
        assertNull(snapshot.heartRateBpmBefore)
        assertNull(snapshot.heartRateBpmAfter)
        assertTrue(snapshot.heartRateSamplesAfter.isEmpty())
        assertNull(snapshot.stepsInPriorHour)
    }
}
