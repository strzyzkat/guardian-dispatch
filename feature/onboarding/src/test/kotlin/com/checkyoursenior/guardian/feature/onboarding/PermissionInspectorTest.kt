package com.checkyoursenior.guardian.feature.onboarding

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PermissionInspectorTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun inspector(sdkInt: Int) = AndroidPermissionInspector(context, sdkInt)

    private fun grant(permission: String) {
        shadowOf(context.applicationContext as android.app.Application).grantPermissions(permission)
    }

    private fun deny(permission: String) {
        shadowOf(context.applicationContext as android.app.Application).denyPermissions(permission)
    }

    @Test
    fun `asks that predate minSdk are asked for normally`() {
        listOf(Build.VERSION_CODES.O, Build.VERSION_CODES.Q, Build.VERSION_CODES.TIRAMISU).forEach { sdk ->
            assertNull("$sdk", inspector(sdk).outcomeOf(PermissionStep.FINE_LOCATION))
            assertNull("$sdk", inspector(sdk).outcomeOf(PermissionStep.SEND_SMS))
        }
    }

    @Test
    fun `POST_NOTIFICATIONS is not a question below API 33`() {
        deny(android.Manifest.permission.POST_NOTIFICATIONS)

        assertEquals(
            PermissionOutcome.UNNECESSARY,
            inspector(Build.VERSION_CODES.S).outcomeOf(PermissionStep.NOTIFICATIONS),
        )
        assertNotEquals(
            PermissionOutcome.UNNECESSARY,
            inspector(Build.VERSION_CODES.TIRAMISU).outcomeOf(PermissionStep.NOTIFICATIONS),
        )
    }

    @Test
    fun `ACTIVITY_RECOGNITION and background location are not questions below API 29`() {
        val old = inspector(Build.VERSION_CODES.O)

        assertEquals(PermissionOutcome.UNNECESSARY, old.outcomeOf(PermissionStep.ACTIVITY_RECOGNITION))
        assertEquals(PermissionOutcome.UNNECESSARY, old.outcomeOf(PermissionStep.BACKGROUND_LOCATION))
    }

    @Test
    fun `both become real questions at API 29`() {
        val q = inspector(Build.VERSION_CODES.Q)

        assertNull(q.outcomeOf(PermissionStep.ACTIVITY_RECOGNITION))
        assertNull(q.outcomeOf(PermissionStep.BACKGROUND_LOCATION))
    }

    @Test
    fun `a granted permission is reported as granted`() {
        grant(android.Manifest.permission.ACCESS_FINE_LOCATION)

        assertEquals(
            PermissionOutcome.GRANTED,
            inspector(Build.VERSION_CODES.TIRAMISU).outcomeOf(PermissionStep.FINE_LOCATION),
        )
    }

    @Test
    fun `an unasked permission is unknown rather than denied`() {
        assertNull(inspector(Build.VERSION_CODES.TIRAMISU).outcomeOf(PermissionStep.SEND_SMS))
    }

    @Test
    @Config(shadows = [])
    fun `battery optimisation reports whether the exemption is already held`() {
        val power = shadowOf(context.getSystemService(android.os.PowerManager::class.java))
        power.setIgnoringBatteryOptimizations(context.packageName, true)

        assertEquals(
            PermissionOutcome.GRANTED,
            inspector(Build.VERSION_CODES.TIRAMISU).outcomeOf(PermissionStep.BATTERY_OPTIMISATION),
        )

        power.setIgnoringBatteryOptimizations(context.packageName, false)

        assertNull(inspector(Build.VERSION_CODES.TIRAMISU).outcomeOf(PermissionStep.BATTERY_OPTIMISATION))
    }

    @Test
    fun `Health Connect is always a question, because nothing here can answer it`() {
        listOf(Build.VERSION_CODES.O, Build.VERSION_CODES.TIRAMISU).forEach { sdk ->
            assertNull("$sdk", inspector(sdk).outcomeOf(PermissionStep.HEALTH_CONNECT))
        }
    }

    @Test
    fun `the inert inspector asks about everything`() {
        PermissionStep.entries.forEach { step ->
            assertNull("$step", PermissionInspector.NeedsAsking.outcomeOf(step))
        }
    }
}
