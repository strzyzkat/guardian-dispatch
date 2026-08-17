package com.checkyoursenior.guardian.test

import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.UiDevice
import com.checkyoursenior.guardian.service.MonitorControllerOwner
import com.checkyoursenior.guardian.service.MonitorDetail
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitoringService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionRevokeTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.POST_NOTIFICATIONS,
        android.Manifest.permission.ACTIVITY_RECOGNITION,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice = UiDevice.getInstance(instrumentation)
    private val context get() = instrumentation.targetContext

    @After
    fun restoreTheAppOp() {
        device.executeShellCommand("appops set $PACKAGE ACTIVITY_RECOGNITION allow")
        (context.applicationContext as MonitorControllerOwner).monitorController.restart()
    }

    @Test
    fun a_permission_lost_under_a_running_service_becomes_a_problem_the_user_is_told_about() {
        val sensors = context.getSystemService(SensorManager::class.java)
        assumeTrue(
            "no TYPE_STEP_DETECTOR on this device, so the guarded registration never happens",
            sensors.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null,
        )

        val controller = (context.applicationContext as MonitorControllerOwner).monitorController
        context.startForegroundService(MonitoringService.startIntent(context))
        val before = awaitState(controller) {
            it.status == MonitorStatus.MONITORING || it.status == MonitorStatus.DEGRADED
        }
        assertNotNull("the service never started monitoring, so there is nothing to revoke", before)

        device.executeShellCommand("appops set $PACKAGE ACTIVITY_RECOGNITION ignore")
        controller.restart()

        val after = awaitState(controller) { it.status == MonitorStatus.PROBLEM }

        assertNotNull(
            "the permission went away and Guardian went on saying it was watching. " +
                "The state is ${controller.state.value}",
            after,
        )
        assertEquals(MonitorDetail.PERMISSION_REVOKED, after?.detail)
    }

    private fun awaitState(
        controller: com.checkyoursenior.guardian.service.MonitorController,
        predicate: (com.checkyoursenior.guardian.service.MonitorUiState) -> Boolean,
    ) = runBlocking { withTimeoutOrNull(WAIT_MILLIS) { controller.state.first(predicate) } }

    private companion object {
        const val PACKAGE = "com.checkyoursenior.guardian"
        const val WAIT_MILLIS = 20_000L
    }
}
