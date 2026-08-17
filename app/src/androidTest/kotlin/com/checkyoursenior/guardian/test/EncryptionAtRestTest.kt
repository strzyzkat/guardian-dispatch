package com.checkyoursenior.guardian.test

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.checkyoursenior.guardian.data.persistence.security.KeystoreSecurePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EncryptionAtRestTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun a_value_written_through_the_keystore_is_not_on_disk_in_the_clear() {
        val preferences = KeystoreSecurePreferences(context).open(ENCRYPTED_FILE)

        preferences.edit().putString(KEY, SECRET).commit()

        assertEquals(SECRET, preferences.getString(KEY, null))

        val file = sharedPrefsFile(ENCRYPTED_FILE)
        assertTrue("the encrypted preferences file was never written: $file", file.isFile)
        val bytes = file.readBytes().toString(Charsets.ISO_8859_1)

        assertFalse(
            "the value is on disk in the clear in ${file.name}. A scheme that has quietly " +
                "fallen back to plaintext passes every round-trip assertion ever written",
            SECRET in bytes,
        )
        assertFalse("the preference key is on disk in the clear", KEY in bytes)
    }

    @Test
    fun the_plaintext_preferences_file_is_deliberately_plaintext() {
        val plain = context.getSharedPreferences(PLAIN_FILE, android.content.Context.MODE_PRIVATE)

        plain.edit().putString(KEY, MARKER).commit()

        val file = sharedPrefsFile(PLAIN_FILE)
        assertTrue("the plaintext preferences file was never written: $file", file.isFile)
        assertTrue(
            "keeps monitor preferences in the clear so the boot receiver can read " +
                MARKER in file.readBytes().toString(Charsets.ISO_8859_1),
        )
    }

    private fun sharedPrefsFile(name: String) =
        File(File(context.applicationInfo.dataDir, "shared_prefs"), "$name.xml")

    private companion object {
        const val ENCRYPTED_FILE = "instrumentation-encrypted"
        const val PLAIN_FILE = "instrumentation-plain"

        const val KEY = "instrumentation-probe-key"

        const val SECRET = "instrumentation-secret-value-9d41c0f2-not-a-real-number"
        const val MARKER = "instrumentation-plaintext-marker-7b2e"
    }
}
