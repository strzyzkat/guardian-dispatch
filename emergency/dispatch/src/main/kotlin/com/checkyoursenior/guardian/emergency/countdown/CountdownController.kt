package com.checkyoursenior.guardian.emergency.countdown

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.TimeSource

data class CountdownConfig(
    val durationNanos: Long = DEFAULT_DURATION_NANOS,
    val tickPeriodNanos: Long = NANOS_PER_SECOND,
    val openWindowNanos: Long = DEFAULT_OPEN_WINDOW_NANOS,
    val resumeWindowNanos: Long = DEFAULT_RESUME_WINDOW_NANOS,
) {
    init {
        require(durationNanos > 0) { "a countdown needs a positive length, got $durationNanos ns" }
        require(tickPeriodNanos > 0) { "the tick needs a positive period, got $tickPeriodNanos ns" }
        require(openWindowNanos > 0) { "the open window needs a positive length, got $openWindowNanos ns" }
        require(resumeWindowNanos > 0) { "the resume window needs a positive length, got $resumeWindowNanos ns" }
    }

    @Suppress("MagicNumber")
    companion object {
        const val NANOS_PER_SECOND: Long = 1_000_000_000L

        const val DEFAULT_DURATION_NANOS: Long = 30L * NANOS_PER_SECOND

        const val DEFAULT_OPEN_WINDOW_NANOS: Long = 600L * NANOS_PER_SECOND

        const val DEFAULT_RESUME_WINDOW_NANOS: Long = 300L * NANOS_PER_SECOND
    }
}

enum class CountdownPhase {
    IDLE,

    COUNTING,

    OPEN,
}

enum class CancelOutcome {
    CANCELLED,

    RETRACTED,

    NOTHING_TO_CANCEL,
}

enum class RefusalReason {
    COUNTDOWN_LIVE,

    INCIDENT_OPEN,
}

data class Refusal(
    val incidentId: String,
    val liveIncidentId: String,
    val reason: RefusalReason,
)

enum class ResumeOutcome {
    RESUMED,

    DISPATCHED_IMMEDIATELY,

    REFUSED_TOO_OLD,

    REFUSED_ALREADY_RUNNING,
}

interface CountdownListener {
    fun onStarted(incidentId: String, remainingNanos: Long)

    fun onTick(incidentId: String, remainingNanos: Long)

    fun onCancelled(incidentId: String)

    fun onExpired(incidentId: String)

    fun onRetracted(incidentId: String)

    fun onClosed(incidentId: String)

    fun onRefused(refusal: Refusal)

    object None : CountdownListener {
        override fun onStarted(incidentId: String, remainingNanos: Long) = Unit

        override fun onTick(incidentId: String, remainingNanos: Long) = Unit

        override fun onCancelled(incidentId: String) = Unit

        override fun onExpired(incidentId: String) = Unit

        override fun onRetracted(incidentId: String) = Unit

        override fun onClosed(incidentId: String) = Unit

        override fun onRefused(refusal: Refusal) = Unit
    }
}

class CountdownController(
    private val scheduler: Scheduler,
    private val timeSource: TimeSource,
    private val listener: CountdownListener,
    private val config: CountdownConfig = CountdownConfig(),
    private val durationSource: () -> Long = { config.durationNanos },
) {
    var activeDurationNanos: Long = config.durationNanos
        private set

    val phase: CountdownPhase get() = TODO()

    val incidentId: String? get() = TODO()

    val remainingNanos: Long get() = TODO()

    fun start(incidentId: String): Boolean = TODO()

    fun resume(incidentId: String, elapsedNanos: Long): ResumeOutcome = TODO()

    fun dispatchNow(): Boolean = TODO()

    fun cancel(): CancelOutcome = TODO()

    fun closeOpenWindow(): Boolean = TODO()

    fun abandon(): Boolean = TODO()
}