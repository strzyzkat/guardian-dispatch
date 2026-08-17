package com.checkyoursenior.guardian.data.persistence.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

fun interface SecurePreferences {
    fun open(name: String): SharedPreferences
}

class KeystoreSecurePreferences(context: Context) : SecurePreferences {
    private val applicationContext = context.applicationContext

    private val masterKey by lazy {
        MasterKey.Builder(applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    override fun open(name: String): SharedPreferences = EncryptedSharedPreferences.create(
        applicationContext,
        name,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
}
