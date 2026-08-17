package com.checkyoursenior.guardian.test

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.feature.countdown.R
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@RequiresFullSystemImage
class LockedCountdownTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.POST_NOTIFICATIONS,
    )

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice = UiDevice.getInstance(instrumentation)
    private val session
        get() = (instrumentation.targetContext.applicationContext as CountdownSessionOwner).countdownSession

    @After
    fun cancelAndWake() {
        session.cancel()
        device.wakeUp()
        device.pressHome()
    }

    @Test
    fun the_countdown_shows_over_the_keyguard_and_turns_the_screen_on() {
        device.sleep()
        device.waitForIdle()
        assertFalse("the screen did not go off", device.isScreenOn)

        val notifications =
            instrumentation.targetContext.getSystemService(android.app.NotificationManager::class.java)
        assertTrue(
            "USE_FULL_SCREEN_INTENT is not granted",
            notifications.canUseFullScreenIntent(),
        )

        session.start(INCIDENT_ID)

        val cancelLabel = instrumentation.targetContext.getString(R.string.countdown_cancel)
        val cancelButton = device.wait(Until.findObject(By.text(cancelLabel)), WAIT_MILLIS)

        assertNotNull(
            "the countdown's \"$cancelLabel\" button never appeared over the keyguard",
            cancelButton,
        )
        assertTrue("the countdown did not turn the screen on", device.isScreenOn)
    }

    private companion object {
        const val WAIT_MILLIS = 15_000L

        const val INCIDENT_ID = "instrumentation-locked-countdown"
    }
}
