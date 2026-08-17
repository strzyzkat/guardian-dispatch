package com.checkyoursenior.guardian.service

import android.content.Context
import android.os.PowerManager
import java.util.concurrent.TimeUnit

class AndroidWakeLockGate(context: Context) : WakeLockGate {
    private val lock: PowerManager.WakeLock? =
        context.applicationContext.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG)
            ?.apply { setReferenceCounted(false) }

    override val isHeld: Boolean get() = lock?.isHeld == true

    override fun acquire(timeoutNanos: Long) {
        lock?.acquire(TimeUnit.NANOSECONDS.toMillis(timeoutNanos).coerceAtLeast(1L))
    }

    override fun release() {
        val wakeLock = lock ?: return
        if (wakeLock.isHeld) wakeLock.release()
    }

    private companion object {
        const val TAG = "com.checkyoursenior.guardian:monitor"
    }
}
