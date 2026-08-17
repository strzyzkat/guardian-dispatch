package com.checkyoursenior.guardian.emergency.countdown

import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.contract.TimeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CountdownSession(
    private val scheduler: Scheduler,
    timeSource: TimeSource,
    private val presentation: CountdownPresentation = CountdownPresentation.None,
    private val downstream: CountdownListener = CountdownListener.None,
    configSource: () -> CountdownConfig = { CountdownConfig() },
) {
    private val fixed = configSource()

    private val _state = MutableStateFlow(CountdownUiState.idle(fixed))

    val state: StateFlow<CountdownUiState> = _state.asStateFlow()

    private val controller = CountdownController(
        scheduler = scheduler,
        timeSource = timeSource,
        listener = Relay(),
        config = fixed,
        durationSource = { configSource().durationNanos },
    )

    fun start(incidentId: String) = onCountdownThread { controller.start(incidentId) }

    fun resume(incidentId: String, elapsedNanos: Long, onOutcome: (ResumeOutcome) -> Unit) =
        onCountdownThread { onOutcome(controller.resume(incidentId, elapsedNanos)) }

    fun cancel() = onCountdownThread { controller.cancel() }

    fun dispatchNow() = onCountdownThread { controller.dispatchNow() }

    fun closeOpenWindow() = onCountdownThread { controller.closeOpenWindow() }

    fun abandon() = onCountdownThread { controller.abandon() }

    private fun onCountdownThread(command: () -> Unit) {
        scheduler.scheduleAfter(0L, TAG_COMMAND) { command() }
    }

    private fun publish(phase: CountdownPhase, incidentId: String?, remainingNanos: Long) {
        _state.value = CountdownUiState(
            phase = phase,
            incidentId = incidentId,
            remainingSeconds = CountdownUiState.secondsCeiling(remainingNanos),
            totalSeconds = CountdownUiState.secondsCeiling(controller.activeDurationNanos),
        )
    }

    private inner class Relay : CountdownListener {
        override fun onStarted(incidentId: String, remainingNanos: Long) {
            publish(CountdownPhase.COUNTING, incidentId, remainingNanos)
            presentation.raise(incidentId)
            downstream.onStarted(incidentId, remainingNanos)
        }

        override fun onTick(incidentId: String, remainingNanos: Long) {
            publish(CountdownPhase.COUNTING, incidentId, remainingNanos)
            downstream.onTick(incidentId, remainingNanos)
        }

        override fun onCancelled(incidentId: String) {
            publish(CountdownPhase.IDLE, incidentId = null, remainingNanos = 0L)
            presentation.dismiss(incidentId)
            downstream.onCancelled(incidentId)
        }

        override fun onExpired(incidentId: String) {
            publish(CountdownPhase.OPEN, incidentId, remainingNanos = 0L)
            downstream.onExpired(incidentId)
        }

        override fun onRetracted(incidentId: String) {
            publish(CountdownPhase.IDLE, incidentId = null, remainingNanos = 0L)
            presentation.dismiss(incidentId)
            downstream.onRetracted(incidentId)
        }

        override fun onClosed(incidentId: String) {
            publish(CountdownPhase.IDLE, incidentId = null, remainingNanos = 0L)
            presentation.dismiss(incidentId)
            downstream.onClosed(incidentId)
        }

        override fun onRefused(refusal: Refusal) {
            downstream.onRefused(refusal)
        }
    }

    private companion object {
        const val TAG_COMMAND = "countdown-command"
    }
}

interface CountdownSessionOwner {
    val countdownSession: CountdownSession
}
