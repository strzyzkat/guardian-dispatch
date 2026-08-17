package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.guardian.emergency.countdown.Refusal

data class RefusedFall(val refusal: Refusal, val verdict: FallVerdict?)

class RefusedFallLog(private val capacity: Int = DEFAULT_CAPACITY) {
    init {
        require(capacity > 0) { "a log of nothing is the silence this class exists to end: $capacity" }
    }

    private val entries = ArrayDeque<RefusedFall>()

    val refusals: List<RefusedFall>
        @Synchronized get() = entries.toList()

    @Synchronized
    fun record(fall: RefusedFall) {
        entries.addLast(fall)
        if (entries.size > capacity) entries.removeFirst()
    }

    companion object {
        const val DEFAULT_CAPACITY: Int = 20
    }
}
