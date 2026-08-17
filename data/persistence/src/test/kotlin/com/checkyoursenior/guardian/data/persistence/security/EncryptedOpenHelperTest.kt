package com.checkyoursenior.guardian.data.persistence.security

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EncryptedOpenHelperTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `the open helper factory the caller supplies is the one Room opens the file with`() {
        val factory = RecordingOpenHelperFactory(FrameworkSQLiteOpenHelperFactory())

        val database = GuardianDatabase.build(context, factory)
        try {
            runTest { database.settings().load() }

            assertEquals(listOf(GuardianDatabase.FILE_NAME), factory.asked)
        } finally {
            database.close()
        }
    }

    @Test
    fun `deferring the open is faithful - a database reached through it answers and closes`() {
        val delegate = RecordingOpenHelperFactory(FrameworkSQLiteOpenHelperFactory())
        val database = GuardianDatabase.build(context, DeferredOpenHelperFactory { delegate })
        try {
            assertEquals(
                "Room's builder asks for a helper immediately; deferral is the point of the wrapper",
                emptyList<String>(),
                delegate.asked,
            )

            runTest { assertNull(database.settings().load()) }

            assertEquals(listOf(GuardianDatabase.FILE_NAME), delegate.asked)
            assertTrue("the database is open and usable", database.isOpen)
        } finally {
            database.close()
        }
        assertFalse("and closing the wrapper closes what it opened", database.isOpen)
    }

    @Test
    fun `write-ahead logging set before the open is replayed onto the delegate`() {
        val delegate = RecordingOpenHelperFactory(FrameworkSQLiteOpenHelperFactory())
        val helper = DeferredOpenHelperFactory { delegate }.create(configuration())
        try {
            helper.setWriteAheadLoggingEnabled(true)

            assertEquals(
                "nothing is opened to carry the setting yet",
                emptyList<String>(),
                delegate.asked,
            )
            assertTrue(
                "and applying it opens the file exactly once",
                helper.writableDatabase.isWriteAheadLoggingEnabled,
            )
            assertEquals(listOf(NAME), delegate.asked)

            helper.setWriteAheadLoggingEnabled(false)
            assertFalse(helper.writableDatabase.isWriteAheadLoggingEnabled)
            assertEquals("and still only one open", listOf(NAME), delegate.asked)
        } finally {
            helper.close()
        }
    }

    @Test
    fun `a reader opens the file too, and there is still only one connection`() {
        val delegate = RecordingOpenHelperFactory(FrameworkSQLiteOpenHelperFactory())
        val helper = DeferredOpenHelperFactory { delegate }.create(configuration())
        try {
            assertEquals(emptyList<String>(), delegate.asked)

            val readable = helper.readableDatabase

            assertEquals(listOf(NAME), delegate.asked)
            assertTrue(readable.isOpen)
            assertSame("the same connection answers both", readable, helper.writableDatabase)
            assertEquals("and it was opened once", listOf(NAME), delegate.asked)
        } finally {
            helper.close()
        }
    }

    @Test
    fun `the passphrase is read when the database opens, not when the graph is built`() {
        val passphrase = RecordingPassphrase()

        val factory = SqlCipherOpenHelperFactory(passphrase)
        val helper = factory.create(configuration())

        assertEquals(
            "constructing the factory and creating the helper both happen inside " +
                "Room…build(), which runs while the Hilt graph for MonitoringService is assembled. " +
                "A Keystore read there is startup latency and a throw there is a fall detector that " +
                "does not start over a history table nothing has needed yet.",
            0,
            passphrase.reads,
        )
        assertEquals("and the name is answerable without opening anything", NAME, helper.databaseName)

        val failure = runCatching { helper.writableDatabase }.exceptionOrNull()

        assertEquals("read once, on the way to opening the file", 1, passphrase.reads)
        assertTrue(
            "expected SQLCipher's missing native library, got $failure",
            failure == null || failure is UnsatisfiedLinkError,
        )
    }

    @Test
    fun `a null factory is the platform's own helper, which is what every other test here relies on`() {
        val database = GuardianDatabase.build(context, openHelperFactory = null)
        try {
            runTest { assertNull(database.settings().load()) }
        } finally {
            database.close()
        }
    }

    private fun configuration(): SupportSQLiteOpenHelper.Configuration =
        SupportSQLiteOpenHelper.Configuration
            .builder(context)
            .name(NAME)
            .callback(
                object : SupportSQLiteOpenHelper.Callback(GuardianDatabase.VERSION) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int,
                    ) = Unit
                },
            )
            .build()

    private class RecordingOpenHelperFactory(
        private val delegate: SupportSQLiteOpenHelper.Factory,
    ) : SupportSQLiteOpenHelper.Factory {
        val asked = mutableListOf<String>()

        override fun create(
            configuration: SupportSQLiteOpenHelper.Configuration,
        ): SupportSQLiteOpenHelper {
            asked += configuration.name.orEmpty()
            return delegate.create(configuration)
        }
    }

    private class RecordingPassphrase : DatabasePassphrase {
        var reads = 0
            private set

        override fun passphrase(): ByteArray {
            reads++
            return "0123456789abcdef".toByteArray(Charsets.UTF_8)
        }
    }

    private companion object {
        const val NAME = "encryption-probe.db"
    }
}
