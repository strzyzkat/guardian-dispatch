package com.checkyoursenior.guardian.test

import android.os.PowerManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.checkyoursenior.guardian.emergency.countdown.CountdownPhase
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.feature.countdown.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@RequiresFullSystemImage
class DozeCountdownTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.POST_NOTIFICATIONS,
    )

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice = UiDevice.getInstance(instrumentation)
    private val context get() = instrumentation.targetContext
    private val session
        get() = (context.applicationContext as CountdownSessionOwner).countdownSession

    @After
    fun restore() {
        session.cancel()
        device.executeShellCommand("dumpsys deviceidle unforce")
        device.executeShellCommand("dumpsys battery reset")
        device.wakeUp()
        device.pressHome()
    }

    @Test
    fun a_countdown_started_in_doze_reaches_the_user_and_keeps_counting() {
        device.sleep()
        device.waitForIdle()
        assertFalse("the screen did not go off, so the device cannot represent an idle phone", device.isScreenOn)

        device.executeShellCommand("dumpsys battery unplug")
        device.executeShellCommand("dumpsys deviceidle enable")
        val forced = device.executeShellCommand("dumpsys deviceidle force-idle")

        val power = context.getSystemService(PowerManager::class.java)
        assertTrue(
            "the device did not enter Doze within ${IDLE_TIMEOUT_MILLIS} ms, so nothing below " +
                "tests the countdown under it (force-idle said: ${forced.trim()})",
            awaitIdle(power),
        )

        val notifications =
            context.getSystemService(android.app.NotificationManager::class.java)
        assertTrue(
            "USE_FULL_SCREEN_INTENT is not granted, so nothing below tests Doze",
            notifications.canUseFullScreenIntent(),
        )

        session.start(INCIDENT_ID)

        val cancelLabel = context.getString(R.string.countdown_cancel)
        assertNotNull(
            "the countdown's \"$cancelLabel\" button never appeared on an idle device " +
                "(session=${session.state.value})",
            device.wait(Until.findObject(By.text(cancelLabel)), WAIT_MILLIS),
        )

        val started = requireNotNull(awaitCounting()) {
            "the countdown never reached COUNTING while the device was idle"
        }

        val ticked = runBlocking {
            withTimeoutOrNull(WAIT_MILLIS) {
                session.state.first {
                    it.phase == CountdownPhase.COUNTING && it.remainingSeconds < started
                }
            }
        }

        assertNotNull(
            "the countdown displayed $started s on an idle device and never counted down. " +
                "Doze defers inexact alarms and freezes background work; a countdown frozen at its " +
                "opening number looks exactly like a working one and cannot be cancelled in time",
            ticked,
        )

        assertTrue("the countdown did not turn the screen on", device.isScreenOn)
    }

    private fun awaitIdle(power: PowerManager): Boolean {
        val deadline = System.currentTimeMillis() + IDLE_TIMEOUT_MILLIS
        while (System.currentTimeMillis() < deadline) {
            if (power.isDeviceIdleMode) return true
            device.waitForIdle(POLL_MILLIS)
        }
        return power.isDeviceIdleMode
    }

    private fun awaitCounting(): Int? = runBlocking {
        withTimeoutOrNull(WAIT_MILLIS) {
            session.state.first { it.phase == CountdownPhase.COUNTING }.remainingSeconds
        }
    }

    private companion object {
        const val WAIT_MILLIS = 20_000L

        const val IDLE_TIMEOUT_MILLIS = 15_000L
        const val POLL_MILLIS = 250L

        const val INCIDENT_ID = "instrumentation-doze-countdown"
    }
}
