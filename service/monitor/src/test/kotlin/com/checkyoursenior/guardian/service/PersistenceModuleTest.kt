package com.checkyoursenior.guardian.service

import android.content.Context
import com.checkyoursenior.guardian.data.persistence.security.DatabasePassphrase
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
class PersistenceModuleTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `the database the graph hands out is opened through SQLCipher`() {
        val passphrase = RecordingPassphrase()

        val database = PersistenceModule.guardianDatabase(context, passphrase)
        try {
            assertEquals(
                "building it must not read the key: this provider runs while the graph for " +
                    "MonitoringService is assembled",
                0,
                passphrase.reads,
            )

            var failure: Throwable? = null
            runTest { failure = runCatching { database.settings().load() }.exceptionOrNull() }

            assertEquals("the key is read on the first query", 1, passphrase.reads)
            assertTrue(
                "expected SQLCipher's missing native library on this JVM, got $failure",
                failure is UnsatisfiedLinkError || failure?.cause is UnsatisfiedLinkError,
            )
        } finally {
            runCatching { database.close() }
        }
    }

    @Test
    fun `the passphrase binding reads the key file and not the settings file`() {
        val secure = RecordingSecurePreferences(context)

        PersistenceModule.databasePassphrase(secure).passphrase()

        assertEquals(listOf("guardian-keys"), secure.opened)
    }

    @Test
    fun `the secure preferences binding is free to construct on a device with no Keystore`() {
        assertNotNull(PersistenceModule.securePreferences(context))
    }

    @Test
    fun `traces are stored in filesDir, not in cacheDir and not on external storage`() {
        val root = PersistenceModule.traceFileStore(context) { 0L }.root

        assertEquals(File(context.filesDir, "traces"), root)
        assertTrue("under filesDir", root.absolutePath.startsWith(context.filesDir.absolutePath))
        assertFalse("not under cacheDir", root.absolutePath.startsWith(context.cacheDir.absolutePath))
        assertNull(
            "and not on external storage, which every app on the phone can read",
            context.getExternalFilesDir(null)
                ?.absolutePath
                ?.takeIf { external -> root.absolutePath.startsWith(external) },
        )
    }

    @Test
    fun `the directory the FileProvider will declare is the one the store writes to`() {
        assertEquals("traces", PersistenceModule.TRACE_DIRECTORY)
        assertEquals(
            PersistenceModule.TRACE_DIRECTORY,
            PersistenceModule.traceFileStore(context) { 0L }.root.name,
        )
    }

    private class RecordingPassphrase : DatabasePassphrase {
        var reads = 0
            private set

        override fun passphrase(): ByteArray {
            reads++
            return "0123456789abcdef".toByteArray(Charsets.UTF_8)
        }
    }
}
