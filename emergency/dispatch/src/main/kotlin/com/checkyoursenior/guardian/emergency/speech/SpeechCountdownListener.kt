package com.checkyoursenior.guardian.emergency.speech

import com.checkyoursenior.guardian.emergency.countdown.CountdownConfig
import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.Refusal

class SpeechCountdownListener(
    private val speaker: Speaker,
    private val config: SpeechConfig = SpeechConfig(),
) : CountdownListener {
    private var startedAtRemainingNanos: Long = 0L

    private var pending: List<Long> = emptyList()

    override fun onStarted(incidentId: String, remainingNanos: Long) {
        startedAtRemainingNanos = remainingNanos
        pending = config.promptMarksNanos
        speaker.prepare()
    }

    override fun onTick(incidentId: String, remainingNanos: Long) {
        if (pending.isEmpty()) return
        val elapsedNanos = startedAtRemainingNanos - remainingNanos
        val crossed = pending.count { it <= elapsedNanos }
        if (crossed == 0) return
        pending = pending.drop(crossed)
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
    }

    override fun onCancelled(incidentId: String) = settle()

    override fun onExpired(incidentId: String) = settle()

    override fun onRetracted(incidentId: String) = settle()

    override fun onClosed(incidentId: String) = settle()

    override fun onRefused(refusal: Refusal) = Unit

    private fun settle() {
        pending = emptyList()
        speaker.close()
    }
}

data class SpeechConfig(
    val promptMarksNanos: List<Long> = DEFAULT_PROMPT_MARKS_NANOS,
) {
    init {
        require(promptMarksNanos.all { it > 0L }) {
            "a prompt at or before the countdown's own start would talk over its arrival: $promptMarksNanos"
        }
        require(promptMarksNanos.zipWithNext().all { (a, b) -> a < b }) {
            "the marks are consumed in order and must be strictly ascending: $promptMarksNanos"
        }
    }

    @Suppress("MagicNumber")
    companion object {
        val DEFAULT_PROMPT_MARKS_NANOS: List<Long> = listOf(
            8L * CountdownConfig.NANOS_PER_SECOND,
            20L * CountdownConfig.NANOS_PER_SECOND,
        )
    }
}
