package com.checkyoursenior.guardian.data.persistence.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.data.persistence.Fixtures
import com.checkyoursenior.guardian.data.persistence.entity.IncidentEntity
import com.checkyoursenior.guardian.data.persistence.entity.toEntity
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.incident.VerdictRecords
import com.checkyoursenior.guardian.model.incident.toRecord
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GuardianDatabaseVersion2MigrationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `an incident recorded at version 1 is still there at version 2`() {
        createVersion1DatabaseWithOneIncident()

        val db = GuardianDatabase.build(context, openHelperFactory = null)
        val row = try {
            runBlocking { db.incidents().byId(OLD_INCIDENT_ID) }
        } finally {
            db.close()
        }

        assertEquals(OLD_INCIDENT_ID, row?.incidentId)
        assertEquals(IncidentOutcome.DISPATCHED.name, row?.outcome)
        assertEquals(OLD_DETECTED_AT, row?.detectedAtEpochMillis)
        assertEquals(
            "the verdict blob is carried across untouched",
            0.83f,
            row?.verdict?.features?.fallConfidence,
        )
    }

    @Test
    fun `an incident from version 1 answers null for the two columns version 2 added`() {
        createVersion1DatabaseWithOneIncident()

        val db = GuardianDatabase.build(context, openHelperFactory = null)
        val row = try {
            runBlocking { db.incidents().byId(OLD_INCIDENT_ID) }
        } finally {
            db.close()
        }

        assertNull(row?.liveIncidentId)
        assertNull(row?.refusalReason)
    }

    @Test
    fun `a refusal recorded after the update round-trips through the new columns`() {
        createVersion1DatabaseWithOneIncident()

        val db = GuardianDatabase.build(context, openHelperFactory = null)
        val row = try {
            runBlocking {
                db.incidents().upsert(
                    Fixtures.snapshot(incidentId = NEW_INCIDENT_ID).toEntity(
                        outcome = IncidentOutcome.REFUSED,
                        detectedAtEpochMillis = NEW_DETECTED_AT,
                        liveIncidentId = OLD_INCIDENT_ID,
                        refusalReason = "INCIDENT_OPEN",
                    ),
                )
                db.incidents().byId(NEW_INCIDENT_ID)
            }
        } finally {
            db.close()
        }

        assertEquals(OLD_INCIDENT_ID, row?.liveIncidentId)
        assertEquals("INCIDENT_OPEN", row?.refusalReason)
    }

    private fun createVersion1DatabaseWithOneIncident() {
        val file = context.getDatabasePath(GuardianDatabase.FILE_NAME)
        file.parentFile?.mkdirs()
        file.delete()

        val schema = Json.parseToJsonElement(readCommittedSchema(version = 1))
            .jsonObject.getValue("database").jsonObject

        SQLiteDatabase.openOrCreateDatabase(file, null).use { raw ->
            schema.getValue("entities").jsonArray.forEach { entity ->
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                raw.execSQL(entity.jsonObject.getValue("createSql").jsonPrimitive.content.forTable(table))
                entity.jsonObject["indices"]?.jsonArray.orEmpty().forEach { index ->
                    raw.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.forTable(table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { raw.execSQL(it.jsonPrimitive.content) }
            raw.insertOrThrow(IncidentEntity.TABLE, null, versionOneIncident())
            raw.version = 1
        }
    }

    private fun versionOneIncident() = ContentValues().apply {
        put("incident_id", OLD_INCIDENT_ID)
        put("outcome", IncidentOutcome.DISPATCHED.name)
        put("detected_at_epoch_millis", OLD_DETECTED_AT)
        put("impact_epoch_millis", OLD_DETECTED_AT - 4_000)
        put("verdict", VERSION_ONE_VERDICT)
        put("battery_percent", 61)
        put("device_profile_id", "sm-a546b-accel16g")
        put("vitals_available", 0)
        put("vitals_heart_rate_samples_after", "")
    }

    private fun readCommittedSchema(version: Int): String {
        val dir = requireNotNull(System.getProperty("guardian.roomSchemaDir")) {
            "guardian.roomSchemaDir is not set; see data/persistence/build.gradle.kts"
        }
        val file = File(dir, "${GuardianDatabase::class.java.canonicalName}/$version.json")
        check(file.isFile) { "no exported schema at $file — version 1's export is what this migrates from" }
        return file.readText()
    }

    private fun String.forTable(table: String) = replace("\${TABLE_NAME}", table)

    private companion object {
        const val OLD_INCIDENT_ID = "incident-recorded-before-the-update"
        const val NEW_INCIDENT_ID = "incident-refused-after-the-update"
        const val OLD_DETECTED_AT = 1_760_000_000_000L
        const val NEW_DETECTED_AT = 1_790_000_000_000L

        val VERSION_ONE_VERDICT: String = VerdictRecords.encode(
            Fixtures.verdict(isFall = true)
                .let { it.copy(features = it.features.copy(fallConfidence = 0.83f)) }
                .toRecord(),
        )
    }
}
