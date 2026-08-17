package com.checkyoursenior.guardian.data.persistence.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.checkyoursenior.guardian.data.persistence.db.GuardianDatabase
import com.checkyoursenior.guardian.data.persistence.entity.SettingsEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsDaoTest {
    private lateinit var db: GuardianDatabase

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, GuardianDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `an install that has never saved settings has no row, rather than a row of defaults`() = runTest {
        assertNull(db.settings().load())
        assertEquals(0, db.settings().count())
    }

    @Test
    fun `the settings a person chose round-trip`() = runTest {
        val chosen = settings(countdownSeconds = 60, sirenVolumePercent = 80)

        db.settings().save(chosen)

        assertEquals(chosen, db.settings().load())
    }

    @Test
    fun `saving twice replaces the row rather than adding a second`() = runTest {
        db.settings().save(settings(countdownSeconds = 20))
        db.settings().save(settings(countdownSeconds = 60))

        assertEquals(1, db.settings().count())
        assertEquals(60, requireNotNull(db.settings().load()).countdownSeconds)
    }

    @Test
    fun `a subject with no name and a language that follows the system are both storable`() = runTest {
        db.settings().save(settings(subjectName = null, languageTag = null))

        val read = requireNotNull(db.settings().load())
        assertNull(read.subjectName)
        assertNull(read.languageTag)
    }

    @Test
    fun `the settings row is deleted with everything else`() = runTest {
        db.settings().save(settings())

        db.settings().deleteAll()

        assertNull(db.settings().load())
    }

    private fun settings(
        sensitivityProfile: String = "BALANCED",
        countdownSeconds: Int = 30,
        sirenVolumePercent: Int = 100,
        dormancyEnabled: Boolean = true,
        monitoringEnabled: Boolean = false,
        languageTag: String? = "pl",
        subjectName: String? = "Halina",
    ) = SettingsEntity(
        sensitivityProfile = sensitivityProfile,
        countdownSeconds = countdownSeconds,
        sirenVolumePercent = sirenVolumePercent,
        dormancyEnabled = dormancyEnabled,
        monitoringEnabled = monitoringEnabled,
        languageTag = languageTag,
        subjectName = subjectName,
    )
}
