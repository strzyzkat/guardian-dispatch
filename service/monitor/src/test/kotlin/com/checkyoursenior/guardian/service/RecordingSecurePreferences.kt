package com.checkyoursenior.guardian.service

import android.content.Context
import android.content.SharedPreferences
import com.checkyoursenior.guardian.data.persistence.security.SecurePreferences

internal class RecordingSecurePreferences(private val context: Context) : SecurePreferences {
    val opened = mutableListOf<String>()

    override fun open(name: String): SharedPreferences {
        opened += name
        return context.getSharedPreferences(name, Context.MODE_PRIVATE)
    }
}
