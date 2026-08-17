package com.checkyoursenior.guardian.data.persistence.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GuardianDatabaseMigrationTest {
    @Test
    fun `a database from a future version is refused rather than wiped`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val file = context.getDatabasePath(GuardianDatabase.FILE_NAME)
        file.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { raw ->
            raw.execSQL("CREATE TABLE evidence (id INTEGER PRIMARY KEY)")
            raw.execSQL("INSERT INTO evidence (id) VALUES (1)")
            raw.execSQL("PRAGMA user_version = ${GuardianDatabase.VERSION + FUTURE_VERSION_OFFSET}")
        }

        val db = GuardianDatabase.build(context, openHelperFactory = null)
        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking { db.incidents().count() }
        }
        db.close()

        assertTrue(
            "expected a refusal for want of a migration, got: ${thrown.message}",
            thrown.message.orEmpty().contains("migration", ignoreCase = true),
        )
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { raw ->
            raw.rawQuery("SELECT COUNT(*) FROM evidence", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun `a dispatch recorded before schema 3 survives it, saying no reason was recorded`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val file = context.getDatabasePath(GuardianDatabase.FILE_NAME)
        file.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { raw ->
            schemaSqlFor(version = 2).forEach(raw::execSQL)
            raw.execSQL(
                "INSERT INTO incidents (incident_id, outcome, detected_at_epoch_millis, " +
                    "impact_epoch_millis, verdict, battery_percent, device_profile_id, " +
                    "vitals_heart_rate_samples_after, vitals_available) " +
                    "VALUES ('incident-1', 'DISPATCHED', 1, 1, '{}', 50, 'p', '[]', 0)",
            )
            raw.execSQL(
                "INSERT INTO dispatch_results (incident_id, alert_kind, success, detail, " +
                    "attempted_at_epoch_millis, attempt_number, target_id, target_display_name, " +
                    "target_channel, target_address, target_priority) " +
                    "VALUES ('incident-1', 'ALERT', 1, 'texted Ala', 2, 1, 'contact-ala', 'Ala', " +
                    "'SMS', '+48111222333', 0)",
            )
            raw.execSQL("PRAGMA user_version = 2")
        }

        val db = GuardianDatabase.build(context, openHelperFactory = null)
        val rows = runBlocking { db.dispatchResults().forIncident("incident-1") }
        db.close()

        assertEquals("the attempt itself must survive the migration", 1, rows.size)
        assertEquals("texted Ala", rows.single().detail)
        assertEquals(
            "a row from before schema 3 knows of no reason, and must not be given a plausible one",
            "UNKNOWN",
            rows.single().reason,
        )
    }

    private fun schemaSqlFor(version: Int): List<String> {
        val dir = requireNotNull(System.getProperty("guardian.roomSchemaDir")) {
            "guardian.roomSchemaDir is not set; see data/persistence/build.gradle.kts"
        }
        val file = File(dir, "${GuardianDatabase::class.java.canonicalName}/$version.json")
        check(file.isFile) { "no exported schema at $file to migrate from" }
        val database = Json.parseToJsonElement(file.readText()).jsonObject.getValue("database").jsonObject

        val entities = database.getValue("entities").jsonArray.map { it.jsonObject }
        return entities.flatMap { entity ->
            val table = entity.getValue("tableName").jsonPrimitive.content
            val create = entity.getValue("createSql").jsonPrimitive.content.replace(TABLE_TOKEN, table)
            val indices = entity["indices"]?.jsonArray.orEmpty().map {
                it.jsonObject.getValue("createSql").jsonPrimitive.content.replace(TABLE_TOKEN, table)
            }
            listOf(create) + indices
        }
    }

    private companion object {
        const val FUTURE_VERSION_OFFSET = 98

        const val TABLE_TOKEN = "\${TABLE_NAME}"
    }
}
