package com.checkyoursenior.guardian.data.persistence.security

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StoredDatabasePassphraseTest {
    private val preferences: SharedPreferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences("passphrase-test", Context.MODE_PRIVATE)

    private val secure = RecordingSecurePreferences(preferences)

    private val entropy = RecordingEntropy()

    private val passphrase = StoredDatabasePassphrase(secure, entropy)

    @Test
    fun `the key lives in its own file, not beside the settings`() {
        assertEquals(emptyList<String>(), secure.opened)

        passphrase.passphrase()

        assertEquals(listOf(StoredDatabasePassphrase.FILE_NAME), secure.opened)
        assertTrue(
            "and it is not the plaintext settings file",
            StoredDatabasePassphrase.FILE_NAME != "guardian-monitor",
        )
    }

    @Test
    fun `a fresh install generates a passphrase and writes it down`() {
        val generated = passphrase.passphrase()

        assertTrue("a passphrase was produced", generated.isNotEmpty())
        assertNotNull(
            "and it is on disk — a passphrase held only in memory is a database that cannot be " +
                "opened again after the process dies",
            preferences.getString(StoredDatabasePassphrase.KEY_PASSPHRASE, null),
        )
    }

    @Test
    fun `the passphrase carries 256 bits of entropy from the platform`() {
        val generated = passphrase.passphrase()

        assertEquals("the generator is asked for 32 bytes", listOf(32), entropy.requested)
        assertEquals(64, generated.toString(Charsets.UTF_8).length)
        assertTrue(
            "lower-case hex and nothing else: ${generated.toString(Charsets.UTF_8)}",
            generated.toString(Charsets.UTF_8).all { it in "0123456789abcdef" },
        )
    }

    @Test
    fun `the passphrase survives the process that generated it`() {
        val first = passphrase.passphrase()

        val second = StoredDatabasePassphrase(
            RecordingSecurePreferences(preferences),
            RecordingEntropy(),
        ).passphrase()

        assertEquals(first.toString(Charsets.UTF_8), second.toString(Charsets.UTF_8))
    }

    @Test
    fun `a stored passphrase is never regenerated, because regenerating it is the history gone`() {
        preferences.edit().putString(StoredDatabasePassphrase.KEY_PASSPHRASE, EXISTING).commit()

        assertEquals(EXISTING, passphrase.passphrase().toString(Charsets.UTF_8))
        assertEquals("the generator was never reached", emptyList<Int>(), entropy.requested)
    }

    @Test
    fun `a passphrase that could not be written is refused rather than used`() {
        val refusing = StoredDatabasePassphrase(
            RecordingSecurePreferences(UnwritablePreferences(preferences)),
            entropy,
        )

        val thrown = assertThrows(IllegalStateException::class.java) { refusing.passphrase() }

        assertTrue(
            "the message has to say what was lost: ${thrown.message}",
            thrown.message.orEmpty().contains("passphrase"),
        )
    }

    @Test
    fun `a blank stored passphrase is refused rather than quietly replaced`() {
        preferences.edit().putString(StoredDatabasePassphrase.KEY_PASSPHRASE, "").commit()

        assertThrows(IllegalStateException::class.java) { passphrase.passphrase() }
        assertEquals("and it is not overwritten", emptyList<Int>(), entropy.requested)
    }

    private class RecordingSecurePreferences(
        private val preferences: SharedPreferences,
    ) : SecurePreferences {
        val opened = mutableListOf<String>()

        override fun open(name: String): SharedPreferences {
            opened += name
            return preferences
        }
    }

    private class RecordingEntropy : Entropy {
        val requested = mutableListOf<Int>()

        override fun bytes(count: Int): ByteArray {
            requested += count
            return ByteArray(count) { index -> index.toByte() }
        }
    }

    private class UnwritablePreferences(
        private val delegate: SharedPreferences,
    ) : SharedPreferences by delegate {
        override fun edit(): SharedPreferences.Editor = UnwritableEditor(delegate.edit())

        private class UnwritableEditor(
            delegate: SharedPreferences.Editor,
        ) : SharedPreferences.Editor by delegate {
            override fun putString(key: String, value: String?): SharedPreferences.Editor = this

            override fun commit(): Boolean = false
        }
    }

    private companion object {
        const val EXISTING = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
    }
}
