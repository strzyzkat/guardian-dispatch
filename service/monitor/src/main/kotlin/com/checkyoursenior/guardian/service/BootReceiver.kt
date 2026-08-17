package com.checkyoursenior.guardian.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in BOOT_ACTIONS) return
        context.requireWatchdog().check(WatchdogTrigger.BOOT)
    }

    private companion object {
        val BOOT_ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)
    }
}

class HeartbeatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        context.requireWatchdog().check(WatchdogTrigger.HEARTBEAT_ALARM)
    }
}

class WindowCloseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val owner = context.applicationContext as? CountdownSessionOwner ?: return
        owner.countdownSession.closeOpenWindow()
    }
}
