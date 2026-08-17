package com.checkyoursenior.guardian.data.persistence.trace

import android.util.Log
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.model.trace.ImutHeader
import java.io.File
import java.io.IOException

data class TraceStoreLimits(
    val maxFiles: Int = MAX_FILES,
    val maxBytes: Long = MAX_BYTES,
    val maxAgeMillis: Long = MAX_AGE_MILLIS,
) {
    init {
        require(maxFiles > 0 && maxBytes > 0 && maxAgeMillis > 0) {
            "a trace store with a non-positive bound would evict the trace it had just written"
        }
    }

    companion object {
        const val MAX_FILES: Int = 200

        const val MAX_BYTES: Long = 100L * 1024 * 1024

        const val MAX_AGE_MILLIS: Long = 90L * 24 * 60 * 60 * 1000
    }
}

class TraceFileStore(
    val root: File,
    private val writer: ImutTraceWriter,
    private val wallClock: WallClock,
    private val limits: TraceStoreLimits = TraceStoreLimits(),
) {
    @Synchronized
    fun write(
        incidentId: String,
        samples: List<ImuSample>,
        header: ImutHeader,
        comments: List<String> = emptyList(),
        supersedes: File? = null,
    ): File? {
        val name = fileName(wallClock.nowMillis(), incidentId)
        val temporary = File(root, "$name$TEMPORARY_SUFFIX")
        val target = File(root, name)
        return try {
            root.mkdirs()
            temporary.bufferedWriter().use { sink -> writer.write(sink, samples, header, comments) }
            check(temporary.renameTo(target)) { "could not publish $name" }
            supersedes?.let { old -> if (old != target) remove(old) }
            prune()
            target
        } catch (e: IOException) {
            failed(temporary, e)
        } catch (e: IllegalStateException) {
            failed(temporary, e)
        } catch (e: IllegalArgumentException) {
            failed(temporary, e)
        }
    }

    private fun remove(old: File) {
        if (old.exists() && !old.delete()) {
            Log.w(TAG, "${old.name} was superseded but could not be removed")
        }
    }

    private fun failed(temporary: File, e: Exception): File? {
        Log.w(TAG, "a trace was not stored; the incident is unaffected", e)
        temporary.delete()
        return null
    }

    fun traces(): List<File>? =
        entriesOrNull()?.let { entries -> stored(entries).sortedByDescending { it.writtenAtMillis }.map { it.file } }

    fun deleteAll(): Boolean {
        val entries = entriesOrNull()
        if (entries == null) {
            Log.w(TAG, "the trace directory could not be read; nothing can be promised about it")
            return false
        }
        val survivors = entries.filterNot { it.delete() }
        if (survivors.isNotEmpty()) {
            Log.w(TAG, "${survivors.size} trace file(s) could not be deleted")
        }
        return survivors.isEmpty()
    }

    @Synchronized
    fun prune(): Int? {
        val now = wallClock.nowMillis()
        val entries = entriesOrNull() ?: run {
            Log.w(TAG, "the trace directory could not be read; nothing was swept")
            return null
        }
        entries.filter { it.name.endsWith(TEMPORARY_SUFFIX) }.forEach { it.delete() }
        var remaining = stored(entries).sortedBy { it.writtenAtMillis }
        var totalBytes = remaining.sumOf { it.file.length() }
        var evicted = 0

        fun evictOldest() {
            val oldest = remaining.first()
            remaining = remaining.drop(1)
            totalBytes -= oldest.file.length()
            if (oldest.file.delete()) evicted++ else Log.w(TAG, "could not evict ${oldest.file.name}")
        }

        while (remaining.isNotEmpty() && now - remaining.first().writtenAtMillis > limits.maxAgeMillis) {
            evictOldest()
        }
        while (remaining.size > limits.maxFiles) evictOldest()
        while (remaining.isNotEmpty() && totalBytes > limits.maxBytes) evictOldest()
        return evicted
    }

    private fun stored(entries: Array<out File>): List<StoredTrace> = entries
        .filter { it.isFile && it.name.endsWith(SUFFIX) }
        .map { StoredTrace(it, writtenAtMillis = it.name.substringBefore('-').toLongOrNull() ?: OLDEST) }

    private fun entriesOrNull(): Array<out File>? =
        if (!root.exists()) emptyArray() else root.listFiles()

    private class StoredTrace(val file: File, val writtenAtMillis: Long)

    private companion object {
        const val TAG = "GuardianTrace"
        const val SUFFIX = ".imut"
        const val TEMPORARY_SUFFIX = ".tmp"

        const val OLDEST = Long.MIN_VALUE

        fun fileName(atMillis: Long, incidentId: String): String {
            val safeId = incidentId.map { c -> if (c.isLetterOrDigit() || c == '.' || c == '_') c else '_' }
                .joinToString("")
            return "%013d-%s%s".format(atMillis, safeId, SUFFIX)
        }
    }
}
