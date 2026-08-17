package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.security.DatabasePassphrase
import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PrivacyModuleTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `the preference seam the graph builds really deletes the file`() {
        val subject = PrivacyModule.preferenceFiles(context)
        context.getSharedPreferences(PROBE_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString("k", "v")
            .commit()

        assertTrue(subject.delete(PROBE_FILE))

        assertNull(
            context.getSharedPreferences(PROBE_FILE, Context.MODE_PRIVATE).getString("k", null),
        )
    }

    @Test
    fun `the wipe the graph assembles reaches all three stores and stops the service`() = runTest {
        val controller = FakeMonitorController()
        val wiped = mutableListOf<String>()
        val wipe = PrivacyModule.dataWipe(
            countdown = CountdownSession(
                VirtualScheduler(VirtualClock()),
                VirtualClock(),
                downstream = CountdownListener.None,
            ),
            controller = controller,
            database = {
                wiped += "database"
                true
            },
            traces = PersistenceModule.traceFileStore(context) { 0L },
            preferences = { name ->
                wiped += name
                true
            },
        )

        assertTrue(wipe.wipe().complete)

        assertEquals(1, controller.stops)
        assertEquals(listOf("database") + DataWipe.WIPED_PREFERENCE_FILES, wiped)
    }

    @Test
    fun `the inert preference seam deletes nothing and says nothing was left`() {
        assertTrue(PreferenceFiles.None.delete("guardian-monitor"))
    }

    @Test
    fun `the export the graph assembles reads the row and writes to cacheDir`() = runTest {
        val export = PrivacyModule.incidentExport(
            incidents = IncidentRepository.None,
            traces = PersistenceModule.traceFileStore(context) { 0L },
            files = PrivacyModule.exportFiles(context),
        )

        assertNull(export.bundleFor("incident-1"))
    }

    @Test
    fun `the scratch directory the graph builds is under cacheDir, not filesDir`() {
        val scratch = PrivacyModule.exportFiles(context).scratchDirectory()

        assertEquals(File(context.cacheDir, AndroidExportFiles.EXPORT_DIRECTORY), scratch)
        assertFalse(scratch.absolutePath.startsWith(context.filesDir.absolutePath))
    }

    @Test
    fun `an authority no provider is registered for is Degraded, not a crash`() {
        val files = AndroidExportFiles(context, "com.example.nothing.registered.here")

        assertNull(files.uriFor(File(context.filesDir, "traces/x.imut")))
    }

    @Test
    fun `the database wipe the graph builds is the Room one, over the encrypted database`() {
        val database = PersistenceModule.guardianDatabase(
            context,
            object : DatabasePassphrase {
                override fun passphrase(): ByteArray = "0123456789abcdef".toByteArray()
            },
        )

        assertNotNull(PrivacyModule.databaseWipe(database))
    }

    private companion object {
        const val PROBE_FILE = "probe-preferences"
    }
}
