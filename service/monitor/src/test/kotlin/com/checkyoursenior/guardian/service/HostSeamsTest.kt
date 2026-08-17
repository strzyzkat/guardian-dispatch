package com.checkyoursenior.guardian.service

import android.os.Handler
import android.os.HandlerThread
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.sensing.AndroidSensorSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HostSeamsTest {
    private val thread = HandlerThread("seam-test").apply { start() }

    @After
    fun tearDown() {
        thread.quit()
    }

    @Test
    fun `the production factory builds an AndroidSensorSource on the handler it is given`() {
        val factory = AndroidSensorSourceFactory(RuntimeEnvironment.getApplication())

        val source = factory.create(Handler(thread.looper), ElapsedRealtimeSource())

        assertTrue("expected an AndroidSensorSource, got ${source::class}", source is AndroidSensorSource)
        assertEquals(SamplingTier.VIGILANT, source.currentTier)
    }

    @Test
    fun `the default effects drop both verdicts without throwing`() {
        IncidentEffects.None.onFallConfirmed(verdict(isFall = true))
        IncidentEffects.None.onCandidateRejected(verdict(isFall = false, reason = SuppressionReason.LOW_CONFIDENCE))
    }
}
