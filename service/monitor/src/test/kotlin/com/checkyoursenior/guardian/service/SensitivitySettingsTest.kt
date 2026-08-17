package com.checkyoursenior.guardian.service

import android.content.Context
import androidx.core.content.edit
import com.checkyoursenior.contract.SensitivityProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SensitivitySettingsTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun settings() = SharedPreferencesSensitivitySettings(context)

    @Test
    fun `a fresh install is BALANCED, which is what the engine's own default is`() {
        assertEquals(SensitivityProfile.BALANCED, settings().profile)
    }

    @Test
    fun `the profile chosen during onboarding survives the process`() {
        settings().setProfile(SensitivityProfile.FRAIL)

        assertEquals(SensitivityProfile.FRAIL, settings().profile)
    }

    @Test
    fun `changing it again replaces the choice`() {
        settings().setProfile(SensitivityProfile.HIGH)

        settings().setProfile(SensitivityProfile.LOW)

        assertEquals(SensitivityProfile.LOW, settings().profile)
    }

    @Test
    fun `a profile this build does not know falls back rather than stopping the engine`() {
        context.getSharedPreferences("guardian-monitor", Context.MODE_PRIVATE)
            .edit(commit = true) { putString("sensitivity-profile", "PARANOID") }

        assertEquals(SensitivityProfile.BALANCED, settings().profile)
    }

    @Test
    fun `it shares its file with the boot flag without disturbing it`() {
        SharedPreferencesMonitorEnabledStore(context).setEnabled(true)

        settings().setProfile(SensitivityProfile.FRAIL)

        assertEquals(true, SharedPreferencesMonitorEnabledStore(context).enabled)
        assertEquals(SensitivityProfile.FRAIL, settings().profile)
    }

    @Test
    fun `a write that reached disk says so`() {
        assertTrue(settings().setProfile(SensitivityProfile.FRAIL))
    }

    @Test
    fun `a write the disk refused is reported`() {
        val settings = SharedPreferencesSensitivitySettings(UnwritableContext(context))

        assertFalse(settings.setProfile(SensitivityProfile.FRAIL))
    }
}
