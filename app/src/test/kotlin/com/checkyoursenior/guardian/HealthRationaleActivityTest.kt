package com.checkyoursenior.guardian

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HealthRationaleActivityTest {
    private val packageManager: PackageManager = RuntimeEnvironment.getApplication().packageManager

    @Test
    fun `the pre-Android-14 rationale intent resolves to this screen`() {
        val resolved = packageManager.queryIntentActivities(
            Intent("androidx.health.connect.action.SHOW_PERMISSIONS_RATIONALE"),
            0,
        )

        assertEquals(1, resolved.size)
        assertEquals(
            HealthRationaleActivity::class.java.name,
            resolved.single().activityInfo.name,
        )
    }

    @Test
    fun `the Android-14 form resolves to the same screen through the alias`() {
        val resolved = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_VIEW_PERMISSION_USAGE)
                .addCategory("android.intent.category.HEALTH_PERMISSIONS"),
            0,
        )

        assertEquals(1, resolved.size)
        assertEquals(
            "com.checkyoursenior.guardian.HealthPermissionsRationaleAlias",
            resolved.single().activityInfo.name,
        )
    }

    @Test
    fun `the rationale screen is launchable by the provider at all`() {
        val activity = packageManager.getActivityInfo(
            ComponentName(RuntimeEnvironment.getApplication(), HealthRationaleActivity::class.java),
            0,
        )

        assertTrue("Health Connect cannot launch a screen this app keeps to itself", activity.exported)
    }

    @Test
    fun `the alias is guarded by the permission only the system holds`() {
        val alias = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_VIEW_PERMISSION_USAGE)
                .addCategory("android.intent.category.HEALTH_PERMISSIONS"),
            0,
        ).single().activityInfo

        assertTrue(alias.exported)
        assertEquals("android.permission.START_VIEW_PERMISSION_USAGE", alias.permission)
    }

    @Test
    fun `the screen opens and stays open`() {
        ActivityScenario.launch(HealthRationaleActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> assertTrue(!activity.isFinishing) }
        }
    }
}
