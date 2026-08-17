package com.checkyoursenior.contract

interface TimeSource {
    fun nowNanos(): Long
}

fun interface Cancellable {
    fun cancel()
}

interface Scheduler {
    fun scheduleAfter(delayNanos: Long, tag: String, task: () -> Unit): Cancellable

    fun schedulePeriodic(periodNanos: Long, tag: String, task: () -> Unit): Cancellable
}
