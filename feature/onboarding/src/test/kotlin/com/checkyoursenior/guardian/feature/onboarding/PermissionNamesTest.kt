package com.checkyoursenior.guardian.feature.onboarding

import android.Manifest
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionNamesTest {
    @Test
    fun `five runtime asks map to the platform's own names`() {
        assertEquals(
            listOf(Manifest.permission.POST_NOTIFICATIONS),
            permissionNamesOf(PermissionStep.NOTIFICATIONS),
        )
        assertEquals(
            listOf(Manifest.permission.ACTIVITY_RECOGNITION),
            permissionNamesOf(PermissionStep.ACTIVITY_RECOGNITION),
        )
        assertEquals(
            listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
            permissionNamesOf(PermissionStep.BACKGROUND_LOCATION),
        )
        assertEquals(listOf(Manifest.permission.SEND_SMS), permissionNamesOf(PermissionStep.SEND_SMS))
    }

    @Test
    fun `the location step asks for coarse alongside fine, or Android 12 ignores it`() {
        assertEquals(
            listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            permissionNamesOf(PermissionStep.FINE_LOCATION),
        )
    }

    @Test
    fun `approximate location alone satisfies the step`() {
        val step = PermissionStep.FINE_LOCATION
        assertTrue(permissionSatisfied(step) { it == Manifest.permission.ACCESS_COARSE_LOCATION })
        assertTrue(permissionSatisfied(step) { it == Manifest.permission.ACCESS_FINE_LOCATION })
        assertFalse(permissionSatisfied(step) { false })
    }

    @Test
    fun `two non-runtime asks have no permission name and are still steps`() {
        assertEquals(emptyList<String>(), permissionNamesOf(PermissionStep.HEALTH_CONNECT))
        assertEquals(emptyList<String>(), permissionNamesOf(PermissionStep.BATTERY_OPTIMISATION))

        assertEquals(7, PermissionStep.entries.size)
    }

    @Test
    fun `no two steps ask for the same permission`() {
        val names = PermissionStep.entries.flatMap(::permissionNamesOf)

        assertEquals(names.size, names.toSet().size)
    }
}
