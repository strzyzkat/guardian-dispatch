package com.checkyoursenior.guardian.data.persistence.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GuardianDatabaseSchemaTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `the schema this build compiles is the one that was reviewed`() {
        assertEquals(
            "the compiled database schema changed and GuardianDatabase.VERSION did not — " +
                "see this class's KDoc for the only two legal responses",
            SCHEMA_IDENTITY_HASH,
            compiledIdentityHash(),
        )
    }

    @Test
    fun `the committed schema describes what this build compiles`() {
        val exported = Json.parseToJsonElement(readCommittedSchema(GuardianDatabase.VERSION))
            .jsonObject.getValue("database").jsonObject

        assertEquals("${GuardianDatabase.VERSION}", exported.getValue("version").jsonPrimitive.content)
        assertEquals(
            "schemas/…/${GuardianDatabase.VERSION}.json is not the schema this build compiles. It is " +
                "committed as the record of what is on a user's phone and the next version's migration " +
                "will be written from it, so a stale one is a migration written from the wrong " +
                "reference. Re-run `./gradlew :data:persistence:kaptDebugKotlin --rerun-tasks` and " +
                "commit the result.",
            compiledIdentityHash(),
            exported.getValue("identityHash").jsonPrimitive.content,
        )
    }

    @Test
    fun `the shipped version one export is unchanged`() {
        val exported = Json.parseToJsonElement(readCommittedSchema(version = 1))
            .jsonObject.getValue("database").jsonObject

        assertEquals("1", exported.getValue("version").jsonPrimitive.content)
        assertEquals(
            "schemas/…/1.json has been regenerated. It is the schema on a user's phone and the " +
                "reference MIGRATION_1_2 was written from; restore it from git rather than accepting " +
                "the new hash.",
            SCHEMA_1_IDENTITY_HASH,
            exported.getValue("identityHash").jsonPrimitive.content,
        )
    }

    @Test
    fun `every version bump has a migration, in an unbroken chain from one`() {
        assertEquals(
            "each version needs exactly one migration into it",
            GuardianDatabase.VERSION - 1,
            GuardianDatabase.MIGRATIONS.size,
        )
        GuardianDatabase.MIGRATIONS.sortedBy { it.startVersion }.forEachIndexed { index, migration ->
            assertEquals("migration ${index + 1} starts where the last one ended", index + 1, migration.startVersion)
            assertEquals("and ends one version later", index + 2, migration.endVersion)
        }
        assertTrue(
            "the chain must reach this build",
            GuardianDatabase.MIGRATIONS.any { it.endVersion == GuardianDatabase.VERSION },
        )
    }

    private fun compiledIdentityHash(): String {
        val db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
        return try {
            runBlocking { db.settings().count() }
            db.openHelper.readableDatabase
                .query("SELECT identity_hash FROM room_master_table WHERE id = 42")
                .use { cursor ->
                    check(cursor.moveToFirst()) { "Room created no room_master_table row" }
                    cursor.getString(0)
                }
        } finally {
            db.close()
        }
    }

    private fun readCommittedSchema(version: Int): String {
        val dir = requireNotNull(System.getProperty("guardian.roomSchemaDir")) {
            "guardian.roomSchemaDir is not set; see data/persistence/build.gradle.kts"
        }
        val file = File(dir, "${GuardianDatabase::class.java.canonicalName}/$version.json")
        check(file.isFile) {
            "no exported schema at $file. Either `exportSchema = true` was removed from @Database, " +
                "or the schema directory was dropped from the guardian.room convention plugin. " +
                "Without it there is nothing for the first migration to migrate from."
        }
        return file.readText()
    }

    private companion object {
        const val SCHEMA_IDENTITY_HASH = "546889828b5d955dacad9c68ca374552"

        const val SCHEMA_1_IDENTITY_HASH = "65e42d7f60af90a0488a415533835730"
    }
}
