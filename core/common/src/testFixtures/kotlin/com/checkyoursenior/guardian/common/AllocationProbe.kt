package com.checkyoursenior.guardian.common

import java.lang.management.ManagementFactory

object AllocationProbe {
    private val bean: com.sun.management.ThreadMXBean? =
        ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean

    val isSupported: Boolean
        get() = bean?.isThreadAllocatedMemorySupported == true

    fun threadAllocatedBytes(): Long {
        val b = bean ?: return -1
        if (!b.isThreadAllocatedMemorySupported) return -1
        if (!b.isThreadAllocatedMemoryEnabled) b.isThreadAllocatedMemoryEnabled = true
        return b.getThreadAllocatedBytes(Thread.currentThread().id)
    }
}
