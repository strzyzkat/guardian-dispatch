package com.checkyoursenior.guardian.service

import android.content.Context
import android.os.BatteryManager
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.guardian.model.power.TierHistogram
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PowerPersistenceTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val store = SharedPreferencesTierHistogramStore(context)

    private val hour = 3_600_000_000_000L
    private val day = 20_000L

    @Test
    fun `a histogram survives a round trip through the preferences`() {
        val histogram = TierHistogram().apply {
            record(day, SamplingTier.VIGILANT, 16 * hour)
            record(day, SamplingTier.DORMANT, 8 * hour)
            record(day, SamplingTier.ARMED, 60_000_000_000L)
        }

        store.save(histogram.toRecord())
        val restored = TierHistogram.from(SharedPreferencesTierHistogramStore(context).load())

        assertEquals(16 * hour, restored.nanosIn(SamplingTier.VIGILANT))
        assertEquals(8 * hour, restored.nanosIn(SamplingTier.DORMANT))
        assertEquals(60_000_000_000L, restored.nanosIn(SamplingTier.ARMED))
    }

    @Test
    fun `a first run loads an empty window rather than failing`() {
        assertTrue(store.load().days.isEmpty())
    }

    @Test
    fun `a corrupt counter file starts a fresh window instead of taking monitoring down`() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, "{ this is not the json we left here }")
            .commit()

        assertTrue(store.load().days.isEmpty())
    }

    @Test
    fun `the histogram shares the preferences file with the settings without colliding`() {
        val enabled = SharedPreferencesMonitorEnabledStore(context)
        val dormancy = SharedPreferencesDormancySettings(context)
        enabled.setEnabled(true)
        dormancy.setDormantTierEnabled(false)

        store.save(TierHistogram().apply { record(day, SamplingTier.VIGILANT, hour) }.toRecord())

        assertTrue("the histogram overwrote the enabled flag", enabled.enabled)
        assertFalse("the histogram overwrote the dormancy switch", dormancy.dormantTierEnabled)
        assertEquals(hour, TierHistogram.from(store.load()).nanosIn(SamplingTier.VIGILANT))
    }

    @Test
    fun `the reader reports the platform's capacity property`() {
        batteryManagerShadow().setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 73)

        assertEquals(73, AndroidBatteryLevelReader(context).capacityPercent)
    }

    @Test
    fun `a capacity below zero is reported as unknown`() {
        batteryManagerShadow().setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, Int.MIN_VALUE)

        assertEquals(BatteryLevelReader.UNKNOWN, AndroidBatteryLevelReader(context).capacityPercent)
    }

    @Test
    fun `a capacity above a hundred is reported as unknown`() {
        batteryManagerShadow().setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 101)

        assertEquals(BatteryLevelReader.UNKNOWN, AndroidBatteryLevelReader(context).capacityPercent)
    }

    @Test
    fun `the reader reports whether the phone is on external power`() {
        val reader = AndroidBatteryLevelReader(context)
        batteryManagerShadow().setIsCharging(true)
        assertTrue(reader.isCharging)

        batteryManagerShadow().setIsCharging(false)
        assertFalse(reader.isCharging)
    }

    @Test
    fun `a device with no BatteryManager at all reports unknown rather than throwing`() {
        val reader = AndroidBatteryLevelReader(NoBatteryServiceContext(context))

        assertEquals(BatteryLevelReader.UNKNOWN, reader.capacityPercent)
        assertFalse("a phone we cannot ask about is not known to be charging", reader.isCharging)
    }

    private fun batteryManagerShadow() =
        shadowOf(context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager)

    private class NoBatteryServiceContext(base: Context) : android.content.ContextWrapper(base) {
        override fun getSystemService(name: String): Any? =
            if (name == Context.BATTERY_SERVICE) null else super.getSystemService(name)

        override fun getApplicationContext(): Context = this
    }

    private companion object {
        const val PREFS = "guardian-monitor"
        const val KEY = "tier-histogram"
    }
}
