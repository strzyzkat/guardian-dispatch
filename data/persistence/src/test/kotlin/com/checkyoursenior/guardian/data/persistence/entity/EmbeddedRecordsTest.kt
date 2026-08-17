package com.checkyoursenior.guardian.data.persistence.entity

import com.checkyoursenior.guardian.data.persistence.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddedRecordsTest {
    @Test
    fun `a fix round-trips, altitude and all`() {
        val fix = Fixtures.geoFix()

        assertEquals(fix, fix.toRecord().toGeoFix())
    }

    @Test
    fun `a fix with no altitude round-trips as one with no altitude`() {
        val fix = Fixtures.geoFix(altitudeMetres = null)

        assertNull(fix.toRecord().toGeoFix()?.altitudeMetres)
        assertEquals(fix, fix.toRecord().toGeoFix())
    }

    @Test
    fun `a stale fix stays stale, because the message says which it was`() {
        val cached = Fixtures.geoFix(isStale = true, accuracyMetres = 1_800f, provider = "network")

        val read = requireNotNull(cached.toRecord().toGeoFix())

        assertTrue(read.isStale)
        assertEquals(1_800f, read.accuracyMetres, 0f)
        assertEquals("network", read.provider)
    }

    @Test
    fun `an all-null record reads as no fix`() {
        val absent = GeoFixRecord(null, null, null, null, null, null, null)

        assertNull(absent.toGeoFix())
    }

    @Test
    fun `a half-written fix is refused rather than read as no fix`() {
        val partial = Fixtures.geoFix().toRecord().copy(accuracyMetres = null)

        val thrown = assertThrows(IllegalStateException::class.java) { partial.toGeoFix() }

        assertTrue(thrown.message.orEmpty().contains("partially recorded location"))
    }

    @Test
    fun `vitals round-trip including the series`() {
        val vitals = Fixtures.vitals(heartRateSamplesAfter = listOf(118, 126, 131))

        assertEquals(vitals, vitals.toRecord().toVitalsSnapshot())
    }

    @Test
    fun `an unavailable vitals snapshot keeps its reason and an empty series`() {
        val unavailable = Fixtures.vitals(
            available = false,
            heartRateBpmBefore = null,
            heartRateBpmAfter = null,
            heartRateSamplesAfter = emptyList(),
            stepsInPriorHour = null,
            unavailableReason = "the provider did not answer in time",
        )

        val read = unavailable.toRecord().toVitalsSnapshot()

        assertEquals(unavailable, read)
        assertEquals(emptyList<Int>(), read.heartRateSamplesAfter)
    }

    @Test
    fun `a missing step count stays missing rather than becoming zero`() {
        val noSteps = Fixtures.vitals(stepsInPriorHour = null)

        assertNull(noSteps.toRecord().toVitalsSnapshot().stepsInPriorHour)
    }
}
