package com.checkyoursenior.guardian.common

import com.checkyoursenior.contract.TimeSource

class VirtualClock(startNanos: Long = 0L) : TimeSource {
    private var now: Long = startNanos

    internal var scheduler: VirtualScheduler? = null

    override fun nowNanos(): Long = now

    fun advanceBy(nanos: Long) {
        require(nanos >= 0) { "virtual time does not run backwards (asked for $nanos ns)" }
        advanceTo(now + nanos)
    }

    fun advanceByMillis(millis: Long): Unit = advanceBy(millis * 1_000_000L)

    fun advanceBySeconds(seconds: Double): Unit = advanceBy((seconds * 1e9).toLong())

    fun advanceTo(targetNanos: Long) {
        require(targetNanos >= now) { "virtual time does not run backwards ($now -> $targetNanos)" }
        val s = scheduler
        if (s == null) {
            now = targetNanos
            return
        }
        var due = s.nextDueNanos()
        while (due != null && due <= targetNanos) {
            now = maxOf(now, due)
            s.runNextDue()
            due = s.nextDueNanos()
        }
        now = targetNanos
    }

    fun runDueTasks() {
        advanceTo(now)
    }
}
