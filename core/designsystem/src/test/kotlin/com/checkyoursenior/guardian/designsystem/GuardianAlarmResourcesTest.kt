package com.checkyoursenior.guardian.designsystem

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GuardianAlarmResourcesTest {
    @Test
    fun `the window background is the colour Compose then draws`() {
        val context: Context = ApplicationProvider.getApplicationContext()

        val resource = Color(ContextCompat.getColor(context, R.color.guardian_alarm_surface))

        assertEquals(GuardianAlarmPalette.surface, resource)
    }
}
