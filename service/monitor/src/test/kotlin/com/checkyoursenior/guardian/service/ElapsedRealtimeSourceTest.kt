package com.checkyoursenior.guardian.service

import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class ElapsedRealtimeSourceTest {
    private val timeSource = ElapsedRealtimeSource()

    @Test
    fun `reads the elapsed-realtime clock`() {
        assertEquals(SystemClock.elapsedRealtimeNanos(), timeSource.nowNanos())
    }

    @Test
    fun `advances by the time that passed`() {
        val before = timeSource.nowNanos()

        ShadowSystemClock.advanceBy(Duration.ofSeconds(30))

        assertEquals(30_000_000_000L, timeSource.nowNanos() - before)
    }

    @Test
    fun `is non-decreasing`() {
        var previous = timeSource.nowNanos()
        repeat(100) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(1))
            val now = timeSource.nowNanos()
            assertTrue("clock went backwards: $now < $previous", now >= previous)
            previous = now
        }
    }
}
