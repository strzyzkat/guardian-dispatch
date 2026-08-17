package com.checkyoursenior.guardian

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.result.contract.ActivityResultContract

class PickPhoneNumber : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

data class PickedContact(val displayName: String, val number: String)

class PhoneContactReader(private val resolver: ContentResolver) {
    fun read(uri: Uri): PickedContact? {
        val cursor = runCatching { resolver.query(uri, PROJECTION, null, null, null) }.getOrNull() ?: return null
        return cursor.use {
            if (!it.moveToFirst()) return@use null
            val number = it.getColumnIndex(NUMBER).takeIf { i -> i >= 0 }?.let(it::getString).orEmpty().trim()
            if (number.isEmpty()) return@use null
            val name = it.getColumnIndex(NAME).takeIf { i -> i >= 0 }?.let(it::getString)?.trim()
            PickedContact(displayName = if (name.isNullOrEmpty()) number else name, number = number)
        }
    }

    private companion object {
        const val NUMBER = ContactsContract.CommonDataKinds.Phone.NUMBER
        const val NAME = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME

        val PROJECTION = arrayOf(NUMBER, NAME)
    }
}
