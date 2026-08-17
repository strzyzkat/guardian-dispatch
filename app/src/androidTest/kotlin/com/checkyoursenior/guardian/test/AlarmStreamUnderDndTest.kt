package com.checkyoursenior.guardian.test

import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.checkyoursenior.guardian.emergency.siren.AndroidSirenPlayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AlarmStreamUnderDndTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device: UiDevice = UiDevice.getInstance(instrumentation)
    private val context get() = instrumentation.targetContext
    private val audio get() = context.getSystemService(AudioManager::class.java)

    private val player = AndroidSirenPlayer()

    @After
    fun stopAndLeaveDnd() {
        player.stop()
        device.executeShellCommand("cmd notification set_dnd off")
    }

    @Test
    fun the_siren_sounds_on_the_alarm_usage_while_do_not_disturb_is_on() {
        val alarmVolumeBefore = audio.getStreamVolume(AudioManager.STREAM_ALARM)

        device.executeShellCommand("cmd notification set_dnd priority")
        val notifications = context.getSystemService(NotificationManager::class.java)
        assertTrue(
            "Do Not Disturb did not engage, " +
                "(filter=${notifications.currentInterruptionFilter})",
            notifications.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL,
        )

        player.start(1.0f)

        assertNull("the siren recorded a failure rather than sounding", player.lastFailure)

        val usages = audio.activePlaybackConfigurations.map { it.audioAttributes.usage }
        assertTrue(
            "Nothing is playing on USAGE_ALARM under DND (active usages: $usages)",
            AudioAttributes.USAGE_ALARM in usages,
        )

        assertEquals(
            "The siren changed the user's alarm volume. Full scale within the channel is the " +
                "loudest this app is entitled to be; rewriting a system setting leaves the phone " +
                "changed after the emergency is over",
            alarmVolumeBefore,
            audio.getStreamVolume(AudioManager.STREAM_ALARM),
        )
    }
}
