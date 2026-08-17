package com.checkyoursenior.guardian.common

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.Scheduler
import java.util.PriorityQueue

class VirtualScheduler(private val clock: VirtualClock) : Scheduler {
    init {
        clock.scheduler = this
    }

    private class Entry(
        val sequence: Long,
        var dueNanos: Long,
        val periodNanos: Long,
        val tag: String,
        val task: () -> Unit,
    ) {
        var cancelled = false
        val isPeriodic: Boolean get() = periodNanos > 0
    }

    private val queue = PriorityQueue<Entry>(
        compareBy<Entry> { it.dueNanos }.thenBy { it.sequence },
    )

    private var sequence = 0L

    val scheduledTags: MutableList<String> = mutableListOf()

    val firedTags: MutableList<String> = mutableListOf()

    val pendingCount: Int
        get() = queue.count { !it.cancelled }

    override fun scheduleAfter(delayNanos: Long, tag: String, task: () -> Unit): Cancellable {
        require(delayNanos >= 0) { "cannot schedule '$tag' in the past ($delayNanos ns)" }
        val entry = Entry(
            sequence = sequence++,
            dueNanos = clock.nowNanos() + delayNanos,
            periodNanos = 0L,
            tag = tag,
            task = task,
        )
        queue.add(entry)
        scheduledTags += tag
        return Cancellable { entry.cancelled = true }
    }

    override fun schedulePeriodic(periodNanos: Long, tag: String, task: () -> Unit): Cancellable {
        require(periodNanos > 0) { "periodic task '$tag' needs a positive period" }
        val entry = Entry(
            sequence = sequence++,
            dueNanos = clock.nowNanos() + periodNanos,
            periodNanos = periodNanos,
            tag = tag,
            task = task,
        )
        queue.add(entry)
        scheduledTags += tag
        return Cancellable { entry.cancelled = true }
    }

    internal fun nextDueNanos(): Long? {
        while (true) {
            val head = queue.peek() ?: return null
            if (head.cancelled) {
                queue.poll()
                continue
            }
            return head.dueNanos
        }
    }

    internal fun runNextDue() {
        val entry = queue.poll() ?: return
        if (entry.cancelled) return

        if (entry.isPeriodic) {
            entry.dueNanos += entry.periodNanos
            queue.add(entry)
        }

        firedTags += entry.tag
        entry.task()
    }

    fun cancelAll() {
        queue.clear()
    }
}
