package com.checkyoursenior.guardian.service

import android.content.Context
import androidx.core.content.edit
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SetupStoreTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun store() = SharedPreferencesSetupStore(context)

    @Test
    fun `a fresh install has not been through onboarding`() {
        assertFalse(store().onboarded)
    }

    @Test
    fun `finishing onboarding survives the process`() {
        store().setOnboarded(true)

        assertTrue(store().onboarded)
    }

    @Test
    fun `a fresh install has no gaps, which is not the same as having no answer`() {
        assertEquals(emptyList<SetupGap>(), store().gaps)
    }

    @Test
    fun `the gaps somebody chose are what Home reads back`() {
        store().setGaps(listOf(SetupGap.NO_VITALS_IN_ALERT, SetupGap.MAY_BE_KILLED))

        assertEquals(listOf(SetupGap.NO_VITALS_IN_ALERT, SetupGap.MAY_BE_KILLED), store().gaps)
    }

    @Test
    fun `the gaps come back in the order the flow asked them, whatever order they went in`() {
        store().setGaps(listOf(SetupGap.SMS_NEEDS_A_TAP, SetupGap.NO_GAIT_CONTEXT))

        assertEquals(listOf(SetupGap.NO_GAIT_CONTEXT, SetupGap.SMS_NEEDS_A_TAP), store().gaps)
    }

    @Test
    fun `a second run through the flow replaces the gaps rather than adding to them`() {
        store().setGaps(listOf(SetupGap.NO_GAIT_CONTEXT, SetupGap.MAY_BE_KILLED))

        store().setGaps(listOf(SetupGap.MAY_BE_KILLED))

        assertEquals(listOf(SetupGap.MAY_BE_KILLED), store().gaps)
    }

    @Test
    fun `a gap this build does not know is dropped rather than crashing Home`() {
        context.getSharedPreferences("guardian-monitor", Context.MODE_PRIVATE)
            .edit(commit = true) { putStringSet("setup-gaps", setOf("MAY_BE_KILLED", "NO_TELEPATHY")) }

        assertEquals(listOf(SetupGap.MAY_BE_KILLED), store().gaps)
    }

    @Test
    fun `a phone that has never run the self-test says so rather than claiming an epoch`() {
        assertEquals(null, store().lastSelfTestAtEpochMillis)
    }

    @Test
    fun `the last self-test is what Home shows`() {
        store().setLastSelfTestAtEpochMillis(1_753_705_920_000L)

        assertEquals(1_753_705_920_000L, store().lastSelfTestAtEpochMillis)
    }

    @Test
    fun `a later self-test replaces the one before it`() {
        store().setLastSelfTestAtEpochMillis(1_753_705_920_000L)

        store().setLastSelfTestAtEpochMillis(1_756_384_320_000L)

        assertEquals(1_756_384_320_000L, store().lastSelfTestAtEpochMillis)
    }

    @Test
    fun `the three properties and the monitor's own flag do not overwrite each other`() {
        SharedPreferencesMonitorEnabledStore(context).setEnabled(true)
        store().setOnboarded(true)
        store().setGaps(listOf(SetupGap.NO_LOCATION_WHEN_CLOSED))
        store().setLastSelfTestAtEpochMillis(1_753_705_920_000L)

        assertTrue(SharedPreferencesMonitorEnabledStore(context).enabled)
        assertTrue(store().onboarded)
        assertEquals(listOf(SetupGap.NO_LOCATION_WHEN_CLOSED), store().gaps)
        assertEquals(1_753_705_920_000L, store().lastSelfTestAtEpochMillis)
    }

    @Test
    fun `a write that reached disk says so`() {
        assertTrue(store().setOnboarded(true))
        assertTrue(store().setGaps(listOf(SetupGap.MAY_BE_KILLED)))
        assertTrue(store().setLastSelfTestAtEpochMillis(1_753_705_920_000L))
    }

    @Test
    fun `a write the disk refused is reported, on each of the three`() {
        val store = SharedPreferencesSetupStore(UnwritableContext(context))

        assertFalse(store.setOnboarded(true))
        assertFalse(store.setGaps(listOf(SetupGap.MAY_BE_KILLED)))
        assertFalse(store.setLastSelfTestAtEpochMillis(1_753_705_920_000L))
    }
}
