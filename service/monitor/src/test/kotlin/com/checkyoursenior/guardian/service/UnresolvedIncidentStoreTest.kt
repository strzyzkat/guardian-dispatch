package com.checkyoursenior.guardian.service

import android.content.Context
import android.content.SharedPreferences
import com.checkyoursenior.guardian.data.persistence.security.SecurePreferences
import com.checkyoursenior.guardian.model.incident.UnresolvedIncident
import com.checkyoursenior.guardian.model.incident.toRecord
import com.checkyoursenior.guardian.model.incident.toVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException
import java.security.GeneralSecurityException

@RunWith(RobolectricTestRunner::class)
class UnresolvedIncidentStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private val secure = RecordingSecurePreferences(context)

    private val store = SharedPreferencesUnresolvedIncidentStore(secure)

    @Test
    fun `reading the record is what opens the encrypted file, so writing one never has to`() {
        assertEquals("nothing is opened before it is asked for", emptyList<String>(), secure.opened)

        store.load()
        val afterRead = secure.opened.size
        assertEquals("the read did not open the file", 1, afterRead)

        store.save(INCIDENT)

        assertEquals(
            "the save opened the encrypted file, so a Keystore unwrap is on the countdown path",
            afterRead,
            secure.opened.size,
        )
    }

    @Test
    fun `a fresh install has no countdown to resume`() {
        assertNull(store.load())
    }

    @Test
    fun `an interrupted countdown survives the process that wrote it`() {
        store.save(INCIDENT)

        val restored = SharedPreferencesUnresolvedIncidentStore(secure).load()

        assertEquals(INCIDENT, restored)
        assertEquals(1_760_000_000_000L, restored?.startedAtEpochMillis)
        assertEquals(1_759_999_996_000L, restored?.impactEpochMillis)
        assertEquals(verdict(isFall = true), restored?.verdict?.toVerdict())
    }

    @Test
    fun `a resolved incident leaves nothing behind`() {
        store.save(INCIDENT)

        store.clear()

        assertNull(SharedPreferencesUnresolvedIncidentStore(secure).load())
    }

    @Test
    fun `a record this build cannot read is no record, not a crash on the boot path`() {
        secure.open(SharedPreferencesUnresolvedIncidentStore.FILE_NAME)
            .edit()
            .putString(KEY, "{ not the json we left here }")
            .commit()

        assertNull(store.load())
    }

    @Test
    fun `the verdict is not written into the plaintext settings file`() {
        store.save(INCIDENT)

        assertEquals(
            listOf(SharedPreferencesUnresolvedIncidentStore.FILE_NAME),
            secure.opened,
        )
        assertNull(
            "nothing of the unresolved incident is in the settings file",
            context.getSharedPreferences(SETTINGS_FILE_NAME, Context.MODE_PRIVATE)
                .getString(KEY, null),
        )
    }

    @Test
    fun `a Keystore that will not answer degrades resumption rather than breaking the app`() {
        val refusing = SharedPreferencesUnresolvedIncidentStore(
            SecurePreferences { throw GeneralSecurityException("no keystore on this device") },
        )

        assertNull("no record to resume", refusing.load())
        assertFalse("and a write that says it did not land", refusing.save(INCIDENT))
        assertFalse(refusing.clear())
    }

    @Test
    fun `an unreadable key file degrades the same way a missing Keystore does`() {
        val refusing = SharedPreferencesUnresolvedIncidentStore(
            SecurePreferences { throw IOException("the key file will not open") },
        )

        assertNull(refusing.load())
        assertFalse(refusing.save(INCIDENT))
        assertFalse(refusing.clear())
    }

    @Test
    fun `a write the file refuses is reported as a write that did not land`() {
        val refusing = SharedPreferencesUnresolvedIncidentStore(
            SecurePreferences { UnwritablePreferences(context.getSharedPreferences(it, Context.MODE_PRIVATE)) },
        )

        assertFalse("a countdown that was not recorded cannot be resumed", refusing.save(INCIDENT))
        assertFalse("and a record that was not cleared will be resumed twice", refusing.clear())
        assertNull("nothing reached the file", refusing.load())
    }

    @Test
    fun `the store the graph binds is the one this file has been asserting about`() {
        ResumeModule.unresolvedIncidentStore(secure).save(INCIDENT)

        assertEquals(INCIDENT, store.load())
    }

    @Test
    fun `the boot flag is still readable beside it, in the file it has always been in`() {
        SharedPreferencesMonitorEnabledStore(context).setEnabled(true)

        store.save(INCIDENT)
        store.clear()

        assertTrue(
            "moving the unresolved incident out of guardian-monitor must not disturb what stayed",
            SharedPreferencesMonitorEnabledStore(context).enabled,
        )
    }

    private class UnwritablePreferences(
        private val delegate: SharedPreferences,
    ) : SharedPreferences by delegate {
        override fun edit(): SharedPreferences.Editor = UnwritableEditor(delegate.edit())

        private class UnwritableEditor(
            delegate: SharedPreferences.Editor,
        ) : SharedPreferences.Editor by delegate {
            override fun putString(key: String, value: String?): SharedPreferences.Editor = this

            override fun remove(key: String): SharedPreferences.Editor = this

            override fun commit(): Boolean = false
        }
    }

    private companion object {
        const val SETTINGS_FILE_NAME = "guardian-monitor"
        const val KEY = "unresolved-incident"

        val INCIDENT = UnresolvedIncident(
            incidentId = "incident-2000",
            startedAtEpochMillis = 1_760_000_000_000L,
            impactEpochMillis = 1_759_999_996_000L,
            verdict = verdict(isFall = true).toRecord(),
        )
    }
}
