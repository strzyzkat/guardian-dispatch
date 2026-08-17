package com.checkyoursenior.guardian

import android.util.Log
import kotlin.coroutines.cancellation.CancellationException

internal suspend fun wrote(what: String, block: suspend () -> Unit): Boolean =
    runCatching { block() }
        .onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "could not $what; the contact list on screen is not what is stored", it)
        }
        .isSuccess

private const val TAG = "GuardianContacts"
