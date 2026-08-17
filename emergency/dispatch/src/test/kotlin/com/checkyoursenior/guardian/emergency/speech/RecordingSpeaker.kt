package com.checkyoursenior.guardian.emergency.speech

internal class RecordingSpeaker : Speaker {
    val log = mutableListOf<String>()

    val spoken = mutableListOf<SpeechPrompt>()

    val prepareCount: Int get() = log.count { it == "prepare" }

    val closeCount: Int get() = log.count { it == "close" }

    override fun prepare() {
        log += "prepare"
    }

    override fun speak(prompt: SpeechPrompt) {
        log += "speak"
        spoken += prompt
    }

    override fun close() {
        log += "close"
    }
}
