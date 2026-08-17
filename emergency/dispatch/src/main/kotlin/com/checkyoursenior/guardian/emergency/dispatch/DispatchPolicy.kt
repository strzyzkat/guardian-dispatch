package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.nanoseconds

data class DispatchPolicy(
    val retries: Int = DEFAULT_RETRIES,
    val firstBackoffNanos: Long = DEFAULT_FIRST_BACKOFF_NANOS,
    val backoffMultiplier: Long = DEFAULT_BACKOFF_MULTIPLIER,
    val newIncidentCooldownNanos: Long = DEFAULT_COOLDOWN_NANOS,
    val roundAllowanceNanos: Long = DEFAULT_ROUND_ALLOWANCE_NANOS,
) {
    init {
        require(retries >= 0) { "a negative retry count is not a policy, got $retries" }
        require(firstBackoffNanos > 0) { "the first backoff must be positive, got $firstBackoffNanos ns" }
        require(backoffMultiplier >= 1) {
            "a backoff that shrinks is not a backoff, got a multiplier of $backoffMultiplier"
        }
        require(newIncidentCooldownNanos > 0) {
            "the cooldown must be positive, got $newIncidentCooldownNanos ns"
        }
        require(roundAllowanceNanos > 0) {
            "a wakelock with no time to work in is not a hold, got $roundAllowanceNanos ns"
        }
    }

    fun backoffNanosFor(retry: Int): Long {
        require(retry >= 1) { "retries are counted from 1, got $retry" }
        var nanos = firstBackoffNanos
        repeat(retry - 1) { nanos *= backoffMultiplier }
        return nanos
    }

    val dispatchWakeNanos: Long
        get() = (1..retries).sumOf { backoffNanosFor(it) } + (retries + 1) * roundAllowanceNanos

    @Suppress("MagicNumber")
    companion object {
        private const val NANOS_PER_SECOND = 1_000_000_000L

        const val DEFAULT_RETRIES: Int = 2
        const val DEFAULT_FIRST_BACKOFF_NANOS: Long = 2L * NANOS_PER_SECOND
        const val DEFAULT_BACKOFF_MULTIPLIER: Long = 2L

        const val DEFAULT_COOLDOWN_NANOS: Long = 180L * NANOS_PER_SECOND

        const val DEFAULT_ROUND_ALLOWANCE_NANOS: Long = 5L * NANOS_PER_SECOND
    }
}

sealed interface DispatchOutcome {
    val detail: String

    val reason: DispatchReason

    data class Delivered(override val detail: String, override val reason: DispatchReason) : DispatchOutcome

    data class Retryable(override val detail: String, override val reason: DispatchReason) : DispatchOutcome

    data class Permanent(override val detail: String, override val reason: DispatchReason) : DispatchOutcome

    data class Unavailable(override val detail: String, override val reason: DispatchReason) : DispatchOutcome
}

interface ChannelDispatcher {
    suspend fun send(
        incident: IncidentSnapshot,
        target: DispatchTarget,
        kind: AlertKind,
    ): DispatchOutcome
}

fun interface DispatchRecorder {
    fun onAttempted(
        incidentId: String,
        kind: AlertKind,
        attemptNumber: Int,
        results: List<RecordedDispatch>,
    )

    companion object {
        val None: DispatchRecorder = DispatchRecorder { _, _, _, _ -> }
    }
}

fun interface DispatchDelay {
    suspend fun waitNanos(nanos: Long)

    companion object {
        val REAL: DispatchDelay = DispatchDelay { delay(it.nanoseconds) }
    }
}
