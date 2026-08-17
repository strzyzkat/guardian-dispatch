package com.checkyoursenior.guardian

import com.checkyoursenior.guardian.service.EngineHost
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BindingScopeTest {
    @Test
    fun `the engine host is one object however many ways the graph is asked for it`() {
        val activity = Robolectric.buildActivity(HomeActivity::class.java).create().get()

        assertSame(
            "two EngineHosts is two engine threads on one sensor",
            activity.monitor as EngineHost,
            activity.battery as EngineHost,
        )
    }
}
