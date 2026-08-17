package com.checkyoursenior.guardian.service

import android.content.Context

interface WatchdogOwner {
    val watchdog: Watchdog
}

internal fun Context.requireWatchdog(): Watchdog =
    (applicationContext as? WatchdogOwner)?.watchdog
        ?: error(
            "The Application must implement WatchdogOwner. Without it the boot restart and " +
                "the watchdog are both dead code, and the failure would only ever show up as " +
                "monitoring that silently stopped.",
        )
