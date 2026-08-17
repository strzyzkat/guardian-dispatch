package com.checkyoursenior.guardian.service

import android.os.Handler
import android.os.SystemClock
import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.Scheduler

class HandlerScheduler(private val handler: Handler) : Scheduler {
    var firings: Long = 0L
        private set

    override fun scheduleAfter(delayNanos: Long, tag: String, task: () -> Unit): Cancellable {
        val token = Token(tag)
        handler.postAtTime(
            {
                firings++
                task()
            },
            token,
            SystemClock.uptimeMillis() + delayNanos.toMillisCeil(),
        )
        return Cancellable { handler.removeCallbacksAndMessages(token) }
    }

    override fun schedulePeriodic(periodNanos: Long, tag: String, task: () -> Unit): Cancellable {
        val periodMillis = periodNanos.toMillisCeil().coerceAtLeast(1L)
        val periodic = Periodic(tag, periodMillis, task)
        periodic.start()
        return periodic
    }

    private inner class Periodic(
        tag: String,
        private val periodMillis: Long,
        private val task: () -> Unit,
    ) : Cancellable, Runnable {
        private val token = Token(tag)
        private var nextAtMillis = 0L
        private var cancelled = false

        fun start() {
            nextAtMillis = SystemClock.uptimeMillis() + periodMillis
            handler.postAtTime(this, token, nextAtMillis)
        }

        override fun run() {
            if (cancelled) return
            firings++
            task()
            if (cancelled) return

            nextAtMillis += periodMillis
            val now = SystemClock.uptimeMillis()
            if (nextAtMillis <= now) {
                nextAtMillis = now + periodMillis
            }
            handler.postAtTime(this, token, nextAtMillis)
        }

        override fun cancel() {
            cancelled = true
            handler.removeCallbacksAndMessages(token)
        }
    }

    private class Token(private val tag: String) {
        override fun toString(): String = "guardian-scheduler:$tag"
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L

        fun Long.toMillisCeil(): Long =
            if (this <= 0L) 0L else (this + NANOS_PER_MILLI - 1) / NANOS_PER_MILLI
    }
}
