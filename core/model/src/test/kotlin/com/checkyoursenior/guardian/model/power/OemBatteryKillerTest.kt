package com.checkyoursenior.guardian.model.power

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OemBatteryKillerTest {
    @Test
    fun `the five known families are detected from the manufacturer`() {
        assertEquals(OemBatteryKiller.XIAOMI, OemBatteryKiller.forManufacturer("Xiaomi"))
        assertEquals(OemBatteryKiller.HUAWEI, OemBatteryKiller.forManufacturer("HUAWEI"))
        assertEquals(OemBatteryKiller.SAMSUNG, OemBatteryKiller.forManufacturer("samsung"))
        assertEquals(OemBatteryKiller.OPPO, OemBatteryKiller.forManufacturer("OnePlus"))
        assertEquals(OemBatteryKiller.VIVO, OemBatteryKiller.forManufacturer("vivo"))
    }

    @Test
    fun `a brand is mapped to the family whose skin it runs`() {
        assertEquals(OemBatteryKiller.XIAOMI, OemBatteryKiller.forManufacturer("Redmi"))
        assertEquals(OemBatteryKiller.XIAOMI, OemBatteryKiller.forManufacturer("POCO"))
        assertEquals(OemBatteryKiller.HUAWEI, OemBatteryKiller.forManufacturer("HONOR"))
        assertEquals(OemBatteryKiller.OPPO, OemBatteryKiller.forManufacturer("realme"))
        assertEquals(OemBatteryKiller.OPPO, OemBatteryKiller.forManufacturer("OPPO"))
    }

    @Test
    fun `a phone with no known second killer is told nothing extra`() {
        assertEquals(OemBatteryKiller.NONE, OemBatteryKiller.forManufacturer("Google"))
        assertEquals(OemBatteryKiller.NONE, OemBatteryKiller.forManufacturer("motorola"))
        assertEquals(OemBatteryKiller.NONE, OemBatteryKiller.forManufacturer("Fairphone"))
    }

    @Test
    fun `a phone that reports no manufacturer is not a crash`() {
        assertEquals(OemBatteryKiller.NONE, OemBatteryKiller.forManufacturer(""))
        assertEquals(OemBatteryKiller.NONE, OemBatteryKiller.forManufacturer("   "))
    }

    @Test
    fun `a manufacturer that merely contains a known name is not that manufacturer`() {
        assertEquals(OemBatteryKiller.NONE, OemBatteryKiller.forManufacturer("Vivolab"))
        assertEquals(OemBatteryKiller.NONE, OemBatteryKiller.forManufacturer("NotSamsung"))
    }

    @Test
    fun `the none case matches nothing by name`() {
        assertTrue(OemBatteryKiller.NONE.manufacturers.isEmpty())
    }

    @Test
    fun `no manufacturer is claimed twice`() {
        val claimed = OemBatteryKiller.entries.flatMap { it.manufacturers }

        assertEquals(claimed.toSet().size, claimed.size, "a manufacturer is claimed by two families: $claimed")
    }
}
