package com.checkyoursenior.guardian.test

import android.os.Process
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.checkyoursenior.guardian.service.MonitorControllerOwner
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitoringService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@ReferenceTimingLane
class ColdStartTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.POST_NOTIFICATIONS,
        android.Manifest.permission.ACTIVITY_RECOGNITION,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    @Test
    fun the_service_reaches_a_monitoring_state_within_three_seconds_of_process_start() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val controller = (context.applicationContext as MonitorControllerOwner).monitorController

        context.startForegroundService(MonitoringService.startIntent(context))

        val reached = runBlocking {
            withTimeoutOrNull(TIMEOUT_MILLIS) {
                controller.state.first { it.status == MonitorStatus.MONITORING || it.status == MonitorStatus.DEGRADED }
            }
        }
        val elapsedMillis = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()

        assertNotNull("never reached a monitoring state; last was ${controller.state.value}", reached)
        val status = requireNotNull(reached).status
        assertTrue(
            "Cold start to $status took $elapsedMillis ms, budget $BUDGET_MILLIS ms",
            elapsedMillis <= BUDGET_MILLIS,
        )
        android.util.Log.i(TAG, "Cold start to $status: $elapsedMillis ms")
    }

    private companion object {
        const val TAG = "GuardianColdStart"

        const val BUDGET_MILLIS = 3_000L

        const val TIMEOUT_MILLIS = 20_000L
    }
}
