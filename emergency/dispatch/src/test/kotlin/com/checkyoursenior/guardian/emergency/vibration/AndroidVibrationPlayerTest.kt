package com.checkyoursenior.guardian.emergency.vibration

import android.content.Context
import android.media.AudioAttributes
import android.os.VibrationAttributes
import android.os.Vibrator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowVibrator

@RunWith(RobolectricTestRunner::class)
class AndroidVibrationPlayerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val vibrator: Vibrator = context.getSystemService(Vibrator::class.java)
    private val shadow: ShadowVibrator get() = shadowOf(vibrator)

    private lateinit var player: AndroidVibrationPlayer

    @Before
    fun setUp() {
        shadow.setHasVibrator(true)
        shadow.setHasAmplitudeControl(true)
        player = AndroidVibrationPlayer(context)
    }

    @Test
    fun `the pattern runs on the alarm usage, which is what carries it through Do Not Disturb`() {
        player.start(VibrationPattern.ALARM)

        assertEquals(
            VibrationAttributes.USAGE_ALARM,
            lastAttributes().usage,
        )
    }

    @Test
    fun `the attributes this class builds name the alarm usage and nothing else`() {
        assertEquals(AudioAttributes.USAGE_ALARM, AndroidVibrationPlayer.ALARM_ATTRIBUTES.usage)
    }

    private fun lastAttributes(): VibrationAttributes =
        checkNotNull(shadow.vibrationAttributesFromLastVibration as VibrationAttributes?) {
            "nothing was ever handed to the vibrator"
        }

    @Test
    fun `the phone buzzes in the alarm rhythm`() {
        player.start(VibrationPattern.ALARM)

        assertTrue(shadow.isVibrating)
        assertEquals(
            VibrationPattern.ALARM.timingsMillis,
            shadow.pattern.toList(),
        )
    }

    @Test
    fun `docs 05 §2's repeating waveform repeats, rather than buzzing once and stopping`() {
        player.start(VibrationPattern.ALARM)

        assertEquals(VibrationPattern.ALARM.repeatIndex, shadow.repeat)
    }

    @Test
    fun `a device without amplitude control gets the timings-only form, in the same rhythm`() {
        shadow.setHasAmplitudeControl(false)

        player.start(VibrationPattern.ALARM)

        assertEquals(
            "the legacy call reads index 0 as *off*, so the pattern grows a zero-length silence",
            VibrationPattern.ALARM.onOffTimingsMillis,
            shadow.pattern.toList(),
        )
        assertEquals(VibrationPattern.ALARM.onOffRepeatIndex, shadow.repeat)
    }

    @Test
    fun `stopping cancels the vibration`() {
        player.start(VibrationPattern.ALARM)
        player.stop()

        assertFalse(shadow.isVibrating)
        assertTrue(shadow.isCancelled)
    }

    @Test
    fun `a second start does not restart the pattern`() {
        player.start(VibrationPattern.ALARM)
        val firstPattern = shadow.pattern.toList()

        shadow.setHasAmplitudeControl(false)
        player.start(VibrationPattern.ALARM)

        assertEquals(
            "a second confirmed fall inside a live incident must not re-arm the motor",
            firstPattern,
            shadow.pattern.toList(),
        )
    }

    @Test
    fun `a second stop does not reach the framework`() {
        player.start(VibrationPattern.ALARM)
        player.stop()
        ShadowVibrator.reset()

        player.stop()

        assertFalse("a retraction can arrive after the window has already closed", shadow.isCancelled)
    }

    @Test
    fun `stopping something that was never started does nothing`() {
        player.stop()

        assertFalse(shadow.isCancelled)
    }

    @Test
    fun `starting again after a stop works`() {
        player.start(VibrationPattern.ALARM)
        player.stop()

        player.start(VibrationPattern.ALARM)

        assertTrue("a second incident has to be able to buzz", shadow.isVibrating)
    }

    @Test
    fun `a device with no motor records the failure and does not vibrate`() {
        shadow.setHasVibrator(false)

        player.start(VibrationPattern.ALARM)

        assertFalse(shadow.isVibrating)
        assertNotNull("the diagnostics screen has to be able to say why", player.lastFailure)
    }

    @Test
    fun `a device with no motor can still be asked again — the refusal is not a latch`() {
        shadow.setHasVibrator(false)
        player.start(VibrationPattern.ALARM)

        shadow.setHasVibrator(true)
        player.start(VibrationPattern.ALARM)

        assertTrue(shadow.isVibrating)
    }

    @Test
    fun `nothing is recorded on a phone that works`() {
        player.start(VibrationPattern.ALARM)

        assertNull(player.lastFailure)
    }
}
