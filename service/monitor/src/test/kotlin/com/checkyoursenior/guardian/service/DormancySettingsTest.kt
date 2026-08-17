package com.checkyoursenior.guardian.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DormancySettingsTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `the DORMANT tier is available on a fresh install`() {
        assertTrue(SharedPreferencesDormancySettings(context).dormantTierEnabled)
    }

    @Test
    fun `opting out survives a new store over the same context, which is what a reboot looks like`() {
        SharedPreferencesDormancySettings(context).setDormantTierEnabled(false)

        assertFalse(SharedPreferencesDormancySettings(context).dormantTierEnabled)
    }

    @Test
    fun `opting back in survives too`() {
        SharedPreferencesDormancySettings(context).setDormantTierEnabled(false)

        SharedPreferencesDormancySettings(context).setDormantTierEnabled(true)

        assertTrue(SharedPreferencesDormancySettings(context).dormantTierEnabled)
    }

    @Test
    fun `the two flags in the shared file do not overwrite each other`() {
        SharedPreferencesMonitorEnabledStore(context).setEnabled(true)
        SharedPreferencesDormancySettings(context).setDormantTierEnabled(false)

        assertTrue(SharedPreferencesMonitorEnabledStore(context).enabled)
        assertFalse(SharedPreferencesDormancySettings(context).dormantTierEnabled)
    }

    @Test
    fun `a write that reached disk says so`() {
        assertTrue(SharedPreferencesDormancySettings(context).setDormantTierEnabled(false))
    }

    @Test
    fun `a write the disk refused is reported`() {
        val settings = SharedPreferencesDormancySettings(UnwritableContext(context))

        assertFalse(settings.setDormantTierEnabled(false))
    }
}
