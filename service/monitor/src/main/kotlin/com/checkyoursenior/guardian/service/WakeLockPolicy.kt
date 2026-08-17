package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.TimeSource

enum class WakeReason {
    ARMED,

    COUNTDOWN,

    DISPATCH,
}

interface WakeLockGate {
    val isHeld: Boolean

    fun acquire(timeoutNanos: Long)

    fun release()
}

class WakeLockPolicy(
    private val gate: WakeLockGate,
    private val timeSource: TimeSource,
) {
    private val deadlines = linkedMapOf<WakeReason, Long>()

    val heldReasons: Set<WakeReason>
        @Synchronized get() {
            val now = timeSource.nowNanos()
            return deadlines.filterValues { it > now }.keys
        }

    @Synchronized
    fun hold(reason: WakeReason, timeoutNanos: Long) {
        require(timeoutNanos > 0) { "every wakelock has a timeout; $reason asked for $timeoutNanos ns" }
        deadlines[reason] = timeSource.nowNanos() + timeoutNanos
        reconcile()
    }

    @Synchronized
    fun holdAtLeast(reason: WakeReason, timeoutNanos: Long) {
        require(timeoutNanos > 0) { "every wakelock has a timeout; $reason asked for $timeoutNanos ns" }
        val deadline = timeSource.nowNanos() + timeoutNanos
        val existing = deadlines[reason]
        if (existing != null && existing >= deadline) return
        deadlines[reason] = deadline
        reconcile()
    }

    @Synchronized
    fun release(reason: WakeReason) {
        if (deadlines.remove(reason) == null) return
        reconcile()
    }

    @Synchronized
    fun releaseAll() {
        if (deadlines.isEmpty()) return
        deadlines.clear()
        reconcile()
    }

    private fun reconcile() {
        val now = timeSource.nowNanos()
        deadlines.entries.removeAll { it.value <= now }
        val furthest = deadlines.values.maxOrNull()
        if (furthest == null) gate.release() else gate.acquire(furthest - now)
    }
}
