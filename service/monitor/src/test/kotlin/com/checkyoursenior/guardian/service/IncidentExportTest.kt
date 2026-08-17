package com.checkyoursenior.guardian.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.toEntity
import com.checkyoursenior.guardian.data.persistence.trace.ImutTraceWriter
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.model.incident.IncidentExportRecord
import com.checkyoursenior.guardian.model.incident.IncidentExportRecords
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.toRecord
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class IncidentExportTest {
    @get:Rule
    val folder: TemporaryFolder = TemporaryFolder()

    private val context: Context = RuntimeEnvironment.getApplication()

    private lateinit var scratch: File
    private lateinit var traceRoot: File

    private var row: IncidentEntity? = null

    private val repository = object : IncidentRepository by IncidentRepository.None {
        override suspend fun rowFor(incidentId: String): IncidentEntity? =
            row?.takeIf { it.incidentId == incidentId }
    }

    private val files = object : ExportFiles {
        override fun scratchDirectory(): File = scratch

        override fun uriFor(file: File): Uri? = Uri.parse("content://test/${file.name}")
    }

    private fun subject(exportFiles: ExportFiles = files): IncidentExport {
        scratch = File(folder.root, "export")
        return IncidentExport(
            incidents = repository,
            traces = TraceFileStore(traceRoot, ImutTraceWriter(), wallClock = { 1_000L }),
            files = exportFiles,
        )
    }

    private fun givenIncident(withTrace: Boolean = true): IncidentEntity {
        traceRoot = folder.newFolder("traces-${row?.incidentId ?: "a"}-$withTrace")
        val trace = File(traceRoot, "1000-incident-1.imut").takeIf { withTrace }?.apply {
            writeText("#!imut/1 \n")
        }
        val entity = SNAPSHOT.toEntityForTest(trace?.absolutePath)
        row = entity
        return entity
    }

    @Test
    fun `the exported metadata carries no location, no vitals and no contact`() = runTest {
        givenIncident()

        val bundle = requireNotNull(subject().bundleFor("incident-1"))

        val json = File(scratch, IncidentExport.fileNameFor("incident-1")).readText()
        assertNotNull(bundle.metadata)
        assertFalse("the latitude is in the export:\n$json", json.contains("52.2297"))
        assertFalse("the longitude is in the export:\n$json", json.contains("21.0122"))
        assertFalse("the heart rate is in the export:\n$json", json.contains("126"))
        assertFalse("a contact's number is in the export:\n$json", json.contains("+15550101"))
    }

    @Test
    fun `the metadata carries what a regression case is made of`() = runTest {
        givenIncident()

        subject().bundleFor("incident-1")

        val record = IncidentExportRecords.decode(
            File(scratch, IncidentExport.fileNameFor("incident-1")).readText(),
        )
        assertEquals("incident-1", record.incidentId)
        assertEquals(IncidentOutcome.DISPATCHED.name, record.outcome)
        assertEquals(SNAPSHOT.verdict.toRecord(), record.verdict)
        assertEquals("pixel-6-imu-v1", record.deviceProfileId)
        assertEquals("1000-incident-1.imut", record.traceFileName)
        assertEquals(IncidentExportRecord.FORMAT_VERSION, record.format)
    }

    @Test
    fun `an incident whose trace the FIFO has evicted is still worth exporting`() = runTest {
        givenIncident(withTrace = false)

        val bundle = requireNotNull(subject().bundleFor("incident-1"))

        assertNull(bundle.trace)
        assertNotNull(bundle.metadata)
        assertNull(
            IncidentExportRecords.decode(
                File(scratch, IncidentExport.fileNameFor("incident-1")).readText(),
            ).traceFileName,
        )
    }

    @Test
    fun `the share intent grants read, once, and nothing else`() = runTest {
        givenIncident()
        val export = subject()
        val bundle = requireNotNull(export.bundleFor("incident-1"))

        val intent = export.shareIntent(bundle)

        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals(IncidentExportRecord.MIME_TYPE, intent.type)
        assertEquals(
            "the metadata and the trace, in that order",
            listOf(bundle.metadata, bundle.trace),
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java),
        )
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(
            "no persistable grant",
            0,
            intent.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
        assertEquals("and no write", 0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    @Test
    fun `an incident nothing is known about exports nothing, rather than an empty file`() =
        runTest {
            givenIncident()

            assertNull(subject().bundleFor("incident-does-not-exist"))
            assertFalse("nothing was written either", scratch.exists())
        }

    @Test
    fun `a directory the FileProvider does not cover is Degraded, not a crash`() = runTest {
        givenIncident()
        val refuses = object : ExportFiles by files {
            override fun uriFor(file: File): Uri? = null
        }

        assertNull(subject(refuses).bundleFor("incident-1"))
    }

    @Test
    fun `a previous export is cleared, so nobody shares somebody else's incident`() = runTest {
        givenIncident()
        subject().bundleFor("incident-1")
        val stale = File(scratch, IncidentExport.fileNameFor("incident-1"))
        assertTrue(stale.exists())

        row = SNAPSHOT.copy(incidentId = "incident-2").toEntityForTest(null)
        subject().bundleFor("incident-2")

        assertFalse("the previous export is still in the share directory", stale.exists())
        assertEquals(
            listOf(IncidentExport.fileNameFor("incident-2")),
            scratch.listFiles().orEmpty().map { it.name },
        )
    }

    @Test
    fun `an incident id with a slash in it cannot escape the share directory`() {
        assertEquals("guardian-a-b-c.json", IncidentExport.fileNameFor("a/b\\c"))
        assertFalse(IncidentExport.fileNameFor("../../etc/passwd").contains("/"))
    }

    @Test
    fun `the paths the provider declares are the ones the code writes to`() {
        assertEquals("traces", PersistenceModule.TRACE_DIRECTORY)
        assertEquals("export", AndroidExportFiles.EXPORT_DIRECTORY)
        assertEquals(".fileprovider", AndroidExportFiles.AUTHORITY_SUFFIX)
        assertEquals(
            File(context.cacheDir, "export"),
            AndroidExportFiles(context, "authority").scratchDirectory(),
        )
    }

    private fun IncidentSnapshot.toEntityForTest(tracePath: String?): IncidentEntity =
        toEntity(IncidentOutcome.DISPATCHED, DETECTED_AT).copy(tracePath = tracePath)

    private companion object {
        const val DETECTED_AT = 1_760_000_000_000L

        val SNAPSHOT: IncidentSnapshot = IncidentSnapshot(
            incidentId = "incident-1",
            verdict = verdict(isFall = true),
            impactEpochMillis = DETECTED_AT - 4_000L,
            location = geoFix(),
            vitals = com.checkyoursenior.contract.VitalsSnapshot(
                heartRateBpmBefore = 71,
                heartRateBpmAfter = 126,
                available = true,
            ),
            batteryPercent = 61,
            deviceProfileId = "pixel-6-imu-v1",
        )
    }
}
