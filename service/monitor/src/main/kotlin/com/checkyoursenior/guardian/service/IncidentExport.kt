package com.checkyoursenior.guardian.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.checkyoursenior.guardian.data.persistence.IncidentRepository
import com.checkyoursenior.guardian.data.persistence.entity.toExportRecord
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import com.checkyoursenior.guardian.model.incident.IncidentExportRecord
import com.checkyoursenior.guardian.model.incident.IncidentExportRecords
import java.io.File
import java.io.IOException

interface ExportFiles {
    fun scratchDirectory(): File

    fun uriFor(file: File): Uri?
}

class AndroidExportFiles(context: Context, private val authority: String) : ExportFiles {
    private val context = context.applicationContext

    override fun scratchDirectory(): File = File(this.context.cacheDir, EXPORT_DIRECTORY)

    override fun uriFor(file: File): Uri? = try {
        FileProvider.getUriForFile(context, authority, file)
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "$file is not covered by the FileProvider's paths; nothing can be shared", e)
        null
    }

    companion object {
        const val EXPORT_DIRECTORY: String = "export"

        const val AUTHORITY_SUFFIX: String = ".fileprovider"

        private const val TAG = "GuardianExport"
    }
}

data class IncidentExportBundle(val metadata: Uri, val trace: Uri?)

class IncidentExport(
    private val incidents: IncidentRepository,
    private val traces: TraceFileStore,
    private val files: ExportFiles,
) {
    suspend fun bundleFor(incidentId: String): IncidentExportBundle? {
        val row = incidents.rowFor(incidentId) ?: return null
        val trace = traces.traces().orEmpty().firstOrNull { it.absolutePath == row.tracePath }
        val record = row.toExportRecord()
        val metadata = write(record) ?: return null
        return IncidentExportBundle(
            metadata = files.uriFor(metadata) ?: return null,
            trace = trace?.let { files.uriFor(it) },
        )
    }

    fun shareIntent(bundle: IncidentExportBundle): Intent =
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = IncidentExportRecord.MIME_TYPE
            putParcelableArrayListExtra(
                Intent.EXTRA_STREAM,
                ArrayList(listOfNotNull(bundle.metadata, bundle.trace)),
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    private fun write(record: IncidentExportRecord): File? = try {
        val directory = files.scratchDirectory()
        directory.listFiles().orEmpty().forEach { it.delete() }
        directory.mkdirs()
        File(directory, fileNameFor(record.incidentId)).apply {
            writeText(IncidentExportRecords.encode(record))
        }
    } catch (e: IOException) {
        Log.w(TAG, "the metadata for ${record.incidentId} could not be written", e)
        null
    }

    companion object {
        private const val TAG = "GuardianExport"

        fun fileNameFor(incidentId: String): String =
            "guardian-${incidentId.map { if (it.isLetterOrDigit() || it == '-') it else '-' }.joinToString("")}.json"
    }
}
