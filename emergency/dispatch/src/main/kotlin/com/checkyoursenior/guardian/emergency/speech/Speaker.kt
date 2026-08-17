package com.checkyoursenior.guardian.emergency.speech

enum class SpeechPrompt {
    ARE_YOU_OKAY,
}

interface Speaker {
    fun prepare()

    fun speak(prompt: SpeechPrompt)

    fun close()

    object None : Speaker {
        override fun prepare() = Unit

        override fun speak(prompt: SpeechPrompt) = Unit

        override fun close() = Unit
    }
}
