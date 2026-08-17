package com.checkyoursenior.guardian.service

import android.content.SharedPreferences

internal inline fun SharedPreferences.commitChecked(edits: SharedPreferences.Editor.() -> Unit): Boolean {
    val editor = edit()
    editor.edits()
    return editor.commit()
}
