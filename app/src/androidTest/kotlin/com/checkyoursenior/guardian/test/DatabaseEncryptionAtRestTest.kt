package com.checkyoursenior.guardian.test

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.ContactEntity
import com.checkyoursenior.guardian.data.persistence.security.KeystoreSecurePreferences
import com.checkyoursenior.guardian.data.persistence.security.StoredDatabasePassphrase
import com.checkyoursenior.guardian.service.PersistenceModule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DatabaseEncryptionAtRestTest {
    private val target: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private val context = RedirectedDatabaseContext(target)

    private val databaseFile: File get() = context.getDatabasePath(GuardianDatabase.FILE_NAME)

    @Before
    fun clean() = wipe()

    @After
    fun tearDown() = wipe()

    private fun wipe() {
        databaseFile.parentFile?.listFiles()?.forEach { it.delete() }
    }

    private fun writeOneContactAndClose() {
        val passphrase = StoredDatabasePassphrase(KeystoreSecurePreferences(target))
        val database = PersistenceModule.guardianDatabase(context, passphrase)
        try {
            runBlocking {
                database.contacts().upsert(
                    ContactEntity(
                        contactId = "instrumentation-contact",
                        displayName = DISPLAY_NAME,
                        channel = "SMS",
                        address = ADDRESS,
                        priority = 0,
                        verifiedAtEpochMillis = null,
                        createdAtEpochMillis = 0L,
                    ),
                )
                assertEquals(1, database.contacts().all().size)
            }
        } finally {
            database.close()
        }
    }

    @Test
    fun the_database_file_does_not_begin_with_the_sqlite_header() {
        writeOneContactAndClose()

        assertTrue("no database file at $databaseFile", databaseFile.isFile)
        val header = databaseFile.readBytes().take(SQLITE_HEADER.length)
            .toByteArray().toString(Charsets.ISO_8859_1)

        assertNotEquals(
            "guardian.db opens with SQLite's own magic string, so it is a plain " +
                "database and the SQLCipher factory is not in the path that wrote it",
            SQLITE_HEADER,
            header,
        )
    }

    @Test
    fun a_contact_written_through_the_real_graph_is_not_in_the_file_bytes() {
        writeOneContactAndClose()

        val bytes = databaseFile.readBytes().toString(Charsets.ISO_8859_1)

        assertFalse(
            "the contact's display name is in guardian.db in the clear",
            DISPLAY_NAME in bytes,
        )
        assertFalse(
            "the contact's address is in guardian.db in the clear",
            ADDRESS in bytes,
        )
    }

    @Test
    fun the_platform_sqlite_opener_refuses_the_encrypted_file() {
        writeOneContactAndClose()

        val failure = runCatching {
            SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            ).use { it.rawQuery("SELECT * FROM contacts", null).use(::readAll) }
        }.exceptionOrNull()

        assertTrue(
            "the platform's own SQLite opened guardian.db and read from it without a " +
                "passphrase. Whatever else is true, this file is not encrypted at rest",
            failure != null,
        )
    }

    private fun readAll(cursor: android.database.Cursor) {
        while (cursor.moveToNext()) Unit
    }

    private class RedirectedDatabaseContext(base: Context) : ContextWrapper(base) {
        private val directory = File(base.filesDir, "instrumentation-db").apply { mkdirs() }

        override fun getDatabasePath(name: String): File = File(directory, name)

        override fun openOrCreateDatabase(
            name: String,
            mode: Int,
            factory: SQLiteDatabase.CursorFactory?,
        ): SQLiteDatabase = SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)

        override fun openOrCreateDatabase(
            name: String,
            mode: Int,
            factory: SQLiteDatabase.CursorFactory?,
            errorHandler: android.database.DatabaseErrorHandler?,
        ): SQLiteDatabase = SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)

        override fun deleteDatabase(name: String): Boolean = getDatabasePath(name).delete()
    }

    private companion object {
        const val SQLITE_HEADER = "SQLite format 3\u0000"

        const val DISPLAY_NAME = "instrumentation-contact-name-4f1a9c7e"

        const val ADDRESS = "+00000000000000-instrumentation-6b3d"
    }
}
