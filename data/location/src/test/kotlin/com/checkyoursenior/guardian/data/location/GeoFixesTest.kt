package com.checkyoursenior.guardian.data.location

import android.location.LocationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeoFixesTest {
    @Test
    fun `every field the contract has a place for is carried across`() {
        val fix = location(
            provider = LocationManager.NETWORK_PROVIDER,
            latitude = 52.2297,
            longitude = 21.0122,
            accuracyMetres = 12.5f,
            timeMillis = 1_700_000_123_456L,
            altitudeMetres = 118.0,
        ).toGeoFix(isStale = false)!!

        assertEquals(52.2297, fix.latitude, 0.0)
        assertEquals(21.0122, fix.longitude, 0.0)
        assertEquals(12.5f, fix.accuracyMetres, 0f)
        assertEquals(1_700_000_123_456L, fix.epochMillis)
        assertEquals(118.0, fix.altitudeMetres!!, 0.0)
        assertEquals("network", fix.provider)
        assertFalse(fix.isStale)
    }

    @Test
    fun `staleness is the caller's to say, because the platform does not know`() {
        assertTrue(location().toGeoFix(isStale = true)!!.isStale)
        assertFalse(location().toGeoFix(isStale = false)!!.isStale)
    }

    @Test
    fun `a fix with no altitude carries none, rather than carrying a zero`() {
        assertNull(location(altitudeMetres = null).toGeoFix(isStale = false)!!.altitudeMetres)
    }

    @Test
    fun `a fix with no accuracy is dropped — see the KDoc for why there is no sentinel`() {
        assertNull(location(accuracyMetres = null).toGeoFix(isStale = false))
    }

    @Test
    fun `the freshest of several cached positions wins, however wide its radius`() {
        val old = location(provider = LocationManager.GPS_PROVIDER, accuracyMetres = 5f, timeMillis = 1_000L)
        val recent = location(provider = LocationManager.NETWORK_PROVIDER, accuracyMetres = 1_800f, timeMillis = 9_000L)

        assertEquals("network", listOf(old, recent).freshest()!!.provider)
    }

    @Test
    fun `accuracy breaks the tie between two readings of the same age`() {
        val wide = location(provider = LocationManager.NETWORK_PROVIDER, accuracyMetres = 1_800f, timeMillis = 9_000L)
        val tight = location(provider = LocationManager.GPS_PROVIDER, accuracyMetres = 5f, timeMillis = 9_000L)

        assertEquals("gps", listOf(wide, tight).freshest()!!.provider)
        assertEquals("gps", listOf(tight, wide).freshest()!!.provider)
    }

    @Test
    fun `an unnamed source falls back to the contract's own word for it`() {
        val fix = android.location.Location(null as String?).apply {
            latitude = 52.2297
            longitude = 21.0122
            accuracy = 12f
        }.toGeoFix(isStale = false)!!

        assertEquals("unknown", fix.provider)
    }

    @Test
    fun `nothing cached is not an error`() {
        assertNull(emptyList<android.location.Location>().freshest())
    }
}
