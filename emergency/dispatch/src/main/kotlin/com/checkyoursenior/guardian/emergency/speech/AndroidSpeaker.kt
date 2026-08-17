package com.checkyoursenior.guardian.emergency.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.emergency.R

class AndroidSpeaker(private val context: Context) : Speaker, DiagnosedComponent {
    private var engine: TextToSpeech? = null

    private var initStatus: Int? = null

    private var ready: TextToSpeech? = null

    private var pending: SpeechPrompt? = null

    var lastFailure: RuntimeException? = null
        private set

    override val diagnosticName: String = "the spoken prompt"

    override val diagnosticFailure: String?
        get() = lastFailure?.toString()

    override fun prepare() {
        if (engine != null) return
        initStatus = null
        engine = TextToSpeech(context) { status -> onInit(status) }
        applyInit()
    }

    override fun speak(prompt: SpeechPrompt) {
        prepare()
        val usable = ready
        if (usable == null) {
            pending = prompt
            return
        }
        utter(usable, prompt)
    }

    override fun close() {
        val speaking = engine ?: return
        engine = null
        ready = null
        pending = null
        initStatus = null
        speaking.stop()
        speaking.shutdown()
    }

    private fun onInit(status: Int) {
        initStatus = status
        applyInit()
    }

    private fun applyInit() {
        val bound = engine ?: return
        val status = initStatus ?: return
        if (status != TextToSpeech.SUCCESS) {
            lastFailure = IllegalStateException("no usable TextToSpeech engine: init status $status")
            return
        }
        bound.setAudioAttributes(ALARM_ATTRIBUTES)
        applyLanguage(bound)
        ready = bound
        pending?.let {
            pending = null
            utter(bound, it)
        }
    }

    private fun applyLanguage(ready: TextToSpeech) {
        val locale = context.resources.configuration.locales[0]
        if (ready.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) {
            lastFailure = IllegalStateException("no $locale voice installed; the prompt will be mispronounced")
            return
        }
        ready.setLanguage(locale)
    }

    private fun utter(engine: TextToSpeech, prompt: SpeechPrompt) {
        engine.speak(context.getString(textOf(prompt)), TextToSpeech.QUEUE_FLUSH, alarmParams(), prompt.name)
    }

    internal companion object {
        val ALARM_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        fun alarmParams(): Bundle = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
        }

        fun textOf(prompt: SpeechPrompt): Int = when (prompt) {
            SpeechPrompt.ARE_YOU_OKAY -> R.string.speech_prompt_are_you_okay
        }
    }
}
