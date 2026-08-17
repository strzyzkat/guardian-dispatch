package com.checkyoursenior.guardian.test

import android.os.PowerManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.UiDevice
import com.checkyoursenior.guardian.service.MonitorControllerOwner
import com.checkyoursenior.guardian.service.MonitorNotifications
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitoringService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DozeSurvivalTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.POST_NOTIFICATIONS,
        android.Manifest.permission.ACTIVITY_RECOGNITION,
    )

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice = UiDevice.getInstance(instrumentation)
    private val context get() = instrumentation.targetContext

    @After
    fun leaveDoze() {
        device.executeShellCommand("dumpsys deviceidle unforce")
        device.executeShellCommand("dumpsys battery reset")
    }

    @Test
    fun the_service_is_still_monitoring_after_a_real_doze_transition() {
        val controller = (context.applicationContext as MonitorControllerOwner).monitorController
        context.startForegroundService(MonitoringService.startIntent(context))

        val before = awaitMonitoring(controller)
        assertNotNull(
            "the service never started monitoring, so there is nothing to Doze " +
                "(state is ${controller.state.value})",
            before,
        )

        assertTrue(
            "the service was not foreground before Doze, so the check below tests nothing about it",
            isForegroundWithStatusNotification(),
        )

        device.executeShellCommand("dumpsys battery unplug")
        device.executeShellCommand("dumpsys deviceidle enable")
        val forced = device.executeShellCommand("dumpsys deviceidle force-idle")

        val power = context.getSystemService(PowerManager::class.java)
        assertTrue(
            "the device did not enter Doze, (force-idle said: ${forced.trim()})",
            power.isDeviceIdleMode,
        )

        val after = awaitMonitoring(controller)

        assertEquals(
            "the service stopped monitoring across a Doze transition",
            before?.status,
            after?.status,
        )
        assertTrue(
            "the service is no longer foreground after Doze, whatever the state flow says",
            isForegroundWithStatusNotification(),
        )
    }

    private fun isForegroundWithStatusNotification(): Boolean {
        val dump = device.executeShellCommand("dumpsys activity services com.checkyoursenior.guardian")
        return dump.contains("isForeground=true") &&
            dump.contains("foregroundId=${MonitorNotifications.STATUS_NOTIFICATION_ID}")
    }

    private fun awaitMonitoring(controller: com.checkyoursenior.guardian.service.MonitorController) =
        runBlocking {
            withTimeoutOrNull(WAIT_MILLIS) {
                controller.state.first {
                    it.status == MonitorStatus.MONITORING || it.status == MonitorStatus.DEGRADED
                }
            }
        }

    private companion object {
        const val WAIT_MILLIS = 20_000L
    }
}
