package com.checkyoursenior.guardian.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AlarmDiagnosticsTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `the watchdog alarm seam is the same object the diagnostics set gets`() {
        val concrete = WatchdogModule.androidWatchdogPlatform(context)

        assertSame(concrete, WatchdogModule.watchdogPlatform(concrete))
        assertSame(concrete, DiagnosticsComponentsModule.watchdogAlarmDiagnostics(concrete))
    }

    @Test
    fun `the window alarm seam is the same object the diagnostics set gets`() {
        val concrete = WindowAlarmModule.androidWindowAlarm(context)

        assertSame(concrete, WindowAlarmModule.windowAlarm(concrete))
        assertSame(concrete, DiagnosticsComponentsModule.windowAlarmDiagnostics(concrete))
    }

    @Test
    fun `the two alarms describe themselves differently and in plain words`() {
        val watchdog = WatchdogModule.androidWatchdogPlatform(context)
        val window = WindowAlarmModule.androidWindowAlarm(context)

        assertNotEquals(watchdog.diagnosticName, window.diagnosticName)
        assertEquals("checking on the monitor punctually", watchdog.diagnosticName)
        assertEquals("closing a false-alarm window on time", window.diagnosticName)
    }

    @Test
    fun `an alarm that was never refused reports nothing`() {
        assertNull(WatchdogModule.androidWatchdogPlatform(context).diagnosticFailure)
        assertNull(WindowAlarmModule.androidWindowAlarm(context).diagnosticFailure)
    }
}
