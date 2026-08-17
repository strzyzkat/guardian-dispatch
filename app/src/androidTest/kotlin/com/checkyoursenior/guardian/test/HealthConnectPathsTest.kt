package com.checkyoursenior.guardian.test

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.checkyoursenior.guardian.data.health.VitalsAvailability
import com.checkyoursenior.guardian.service.MonitorControllerOwner
import com.checkyoursenior.guardian.service.MonitorDetail
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitoringService
import com.checkyoursenior.guardian.service.VitalsAvailabilityOwner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HealthConnectPathsTest {
    private val cache
        get() = (
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
                as VitalsAvailabilityOwner
            ).vitalsAvailability

    @Test
    fun the_provider_question_is_answered_rather_than_waited_on() {
        val vitals = cache

        val answered = runBlocking { withTimeoutOrNull(OUTER_BOUND_MILLIS) { vitals.refresh() } }

        assertNotNull(
            "asking Health Connect whether it exists did not return within " +
                "$OUTER_BOUND_MILLIS ms, so the repository's own timeout did not hold. On the " +
                "alert path this is a fall whose message waits on a provider that never replies",
            answered,
        )
        val availability = vitals.availability
        assertNotNull(
            "the cache holds no answer after a completed refresh, so nothing downstream " +
                "(MonitorDetail.NO_VITALS_SOURCE, SetupGap.NO_VITALS_IN_ALERT) can ever be right",
            availability,
        )
        android.util.Log.i(TAG, "availability on this device: $availability")

        assertEquals(
            "a device that has never been through must report the user's own " +
                "unmade choice, not a fault of the phone",
            VitalsAvailability.PERMISSION_DENIED,
            availability,
        )
    }

    @Test
    fun a_denied_grant_is_the_users_own_choice_and_does_not_raise_an_amber_row() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val controller = (context.applicationContext as MonitorControllerOwner).monitorController
        runBlocking { withTimeoutOrNull(OUTER_BOUND_MILLIS) { cache.refresh() } }
        context.startForegroundService(MonitoringService.startIntent(context))

        val state = runBlocking {
            withTimeoutOrNull(OUTER_BOUND_MILLIS) {
                controller.state.first {
                    it.status == MonitorStatus.MONITORING || it.status == MonitorStatus.DEGRADED
                }
            }
        }

        assertNotNull("the service never reached a monitoring state", state)
        assertNotEquals(
            "PERMISSION_DENIED raised MonitorDetail.NO_VITALS_SOURCE. That is the user's own " +
                "skipped step reported twice — SetupGap.NO_VITALS_IN_ALERT already says it on Home",
            MonitorDetail.NO_VITALS_SOURCE,
            state?.detail,
        )
    }

    private companion object {
        const val TAG = "GuardianVitals"

        const val OUTER_BOUND_MILLIS = 15_000L
    }
}
