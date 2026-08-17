package com.checkyoursenior.guardian.data.persistence.security

import android.content.SharedPreferences
import java.security.SecureRandom

interface DatabasePassphrase {
    fun passphrase(): ByteArray
}

fun interface Entropy {
    fun bytes(count: Int): ByteArray
}

object SecureRandomEntropy : Entropy {
    private val random = SecureRandom()

    override fun bytes(count: Int): ByteArray = ByteArray(count).also(random::nextBytes)
}

class StoredDatabasePassphrase(
    securePreferences: SecurePreferences,
    private val entropy: Entropy = SecureRandomEntropy,
) : DatabasePassphrase {
    private val preferences: SharedPreferences by lazy { securePreferences.open(FILE_NAME) }

    override fun passphrase(): ByteArray {
        val stored = preferences.getString(KEY_PASSPHRASE, null)
        if (stored != null) {
            check(stored.isNotBlank()) {
                "the stored database passphrase is blank; refusing to open the incident database " +
                    "rather than replace it (which discards the incident history) or use it (which " +
                    "leaves the database unencrypted)"
            }
            return stored.toByteArray(Charsets.UTF_8)
        }
        val generated = entropy.bytes(ENTROPY_BYTES).toLowerCaseHex()
        check(preferences.edit().putString(KEY_PASSPHRASE, generated).commit()) {
            "could not store the generated database passphrase; refusing to open a database whose " +
                "key would not survive this process"
        }
        return generated.toByteArray(Charsets.UTF_8)
    }

    companion object {
        internal const val FILE_NAME: String = "guardian-keys"

        internal const val KEY_PASSPHRASE: String = "database-passphrase"

        private const val ENTROPY_BYTES: Int = 32

        private const val HEX_PER_BYTE = "%02x"

        private fun ByteArray.toLowerCaseHex(): String =
            joinToString(separator = "") { HEX_PER_BYTE.format(it) }
    }
}
