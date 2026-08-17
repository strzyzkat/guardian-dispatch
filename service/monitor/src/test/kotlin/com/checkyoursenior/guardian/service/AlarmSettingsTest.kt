package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.emergency.countdown.CountdownConfig
import com.checkyoursenior.guardian.emergency.siren.SirenConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AlarmSettingsTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun settings() = SharedPreferencesAlarmSettings(context)

    @Test
    fun `a fresh install is the alarm defaults`() {
        assertEquals(30, settings().countdownSeconds)
        assertEquals(100, settings().sirenVolumePercent)
    }

    @Test
    fun `a chosen countdown length survives the process`() {
        settings().setCountdownSeconds(60)

        assertEquals(60, settings().countdownSeconds)
    }

    @Test
    fun `a chosen volume survives the process`() {
        settings().setSirenVolumePercent(40)

        assertEquals(40, settings().sirenVolumePercent)
    }

    @Test
    fun `a stored length this build does not offer reads as the default`() {
        settings().setCountdownSeconds(90)

        assertEquals(30, settings().countdownSeconds)
    }

    @Test
    fun `offers twenty, thirty and sixty seconds`() {
        assertEquals(listOf(20, 30, 60), AlarmSettings.COUNTDOWN_SECONDS)
    }

    @Test
    fun `every length it offers is one it will store`() {
        AlarmSettings.COUNTDOWN_SECONDS.forEach { seconds ->
            val store = settings()
            store.setCountdownSeconds(seconds)
            assertEquals(seconds, settings().countdownSeconds)
        }
    }

    @Test
    fun `the quietest the alarm may be is the ramp's own starting gain`() {
        assertEquals(5, AlarmSettings.MIN_SIREN_VOLUME_PERCENT)
    }

    @Test
    fun `a volume the siren could not be built from is not one this store will answer`() {
        settings().setSirenVolumePercent(0)

        assertTrue(settings().sirenVolumePercent >= AlarmSettings.MIN_SIREN_VOLUME_PERCENT)
        SirenConfig(maxVolume = settings().sirenMaxVolume)
    }

    @Test
    fun `a volume above full scale is full scale`() {
        settings().setSirenVolumePercent(300)

        assertEquals(100, settings().sirenVolumePercent)
    }

    @Test
    fun `the length reaches the countdown as the length it was chosen as`() {
        settings().setCountdownSeconds(20)

        val config = CountdownConfig(durationNanos = settings().countdownDurationNanos)

        assertEquals(20L * CountdownConfig.NANOS_PER_SECOND, config.durationNanos)
    }

    @Test
    fun `full volume is the siren's own maximum, not a number near it`() {
        assertEquals(SirenConfig().maxVolume, settings().sirenMaxVolume)
    }

    @Test
    fun `a write that reached disk says so`() {
        assertTrue(settings().setCountdownSeconds(60))
        assertTrue(settings().setSirenVolumePercent(40))
    }

    @Test
    fun `a write the disk refused is reported, on both`() {
        val settings = SharedPreferencesAlarmSettings(UnwritableContext(context))

        assertFalse(settings.setCountdownSeconds(60))
        assertFalse(settings.setSirenVolumePercent(40))
    }
}
