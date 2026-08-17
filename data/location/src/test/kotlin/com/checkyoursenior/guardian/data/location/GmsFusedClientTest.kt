package com.checkyoursenior.guardian.data.location

import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class GmsFusedClientTest {
    private val client = GmsFusedClient(RuntimeEnvironment.getApplication(), Looper.getMainLooper())

    private val fixes = mutableListOf<Location>()

    @Test
    fun `a subscription that cannot reach Play services is still cancellable`() {
        val handle = client.requestUpdates(1_000L) { fixes += it }
        shadowOf(Looper.getMainLooper()).idle()

        handle.cancel()

        assertTrue(fixes.isEmpty())
    }

    @Test
    fun `the request asks for the accuracy the message needs, at the configured interval`() {
        val request = client.fixRequest(1_500L)

        assertEquals(100, request.priority)
        assertEquals(1_500L, request.intervalMillis)
    }

    @Test
    fun `a fused result hands over its newest position`() {
        val older = location(timeMillis = 1_000L, accuracyMetres = 5f)
        val newest = location(timeMillis = 9_000L, accuracyMetres = 42f)

        GmsFusedClient.FixCallback { fixes += it }
            .onLocationResult(LocationResult.create(listOf(older, newest)))

        assertEquals(1, fixes.size)
        assertEquals(9_000L, fixes.single().time)
    }

    @Test
    fun `an empty fused result hands over nothing rather than a null position`() {
        GmsFusedClient.FixCallback { fixes += it }
            .onLocationResult(LocationResult.create(emptyList()))

        assertTrue(fixes.isEmpty())
    }
}
