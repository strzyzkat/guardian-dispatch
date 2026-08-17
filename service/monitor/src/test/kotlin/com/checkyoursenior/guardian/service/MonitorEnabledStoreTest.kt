package com.checkyoursenior.guardian.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class MonitorEnabledStoreTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `a fresh install is not monitoring`() {
        assertFalse(SharedPreferencesMonitorEnabledStore(context).enabled)
    }

    @Test
    fun `the flag survives a new store over the same context, which is what a reboot looks like`() {
        SharedPreferencesMonitorEnabledStore(context).setEnabled(true)

        assertTrue(SharedPreferencesMonitorEnabledStore(context).enabled)
    }

    @Test
    fun `turning monitoring off survives too`() {
        SharedPreferencesMonitorEnabledStore(context).setEnabled(true)

        SharedPreferencesMonitorEnabledStore(context).setEnabled(false)

        assertFalse(SharedPreferencesMonitorEnabledStore(context).enabled)
    }

    @Test
    fun `a write that reached disk says so`() {
        assertTrue(SharedPreferencesMonitorEnabledStore(context).setEnabled(true))
    }

    @Test
    fun `a write the disk refused is reported`() {
        val store = SharedPreferencesMonitorEnabledStore(UnwritableContext(context))

        assertFalse(store.setEnabled(true))
    }
}
