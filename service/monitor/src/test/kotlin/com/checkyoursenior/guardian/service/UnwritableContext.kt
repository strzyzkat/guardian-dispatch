package com.checkyoursenior.guardian.service

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences

internal class UnwritableContext(base: Context) : ContextWrapper(base) {
    override fun getApplicationContext(): Context = this

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        UnwritablePreferences(baseContext.getSharedPreferences(name, mode))
}

private class UnwritablePreferences(
    private val delegate: SharedPreferences,
) : SharedPreferences by delegate {
    override fun edit(): SharedPreferences.Editor = RefusingEditor(delegate.edit())

    private class RefusingEditor(
        private val delegate: SharedPreferences.Editor,
    ) : SharedPreferences.Editor by delegate {
        override fun commit(): Boolean {
            delegate.commit()
            return false
        }
    }
}
