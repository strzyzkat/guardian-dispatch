package com.checkyoursenior.guardian.emergency.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import com.checkyoursenior.guardian.emergency.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(RobolectricTestRunner::class)
class AndroidSpeakerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val speaker = AndroidSpeaker(context)

    @After
    fun tearDown() {
        speaker.close()
        ShadowTextToSpeech.reset()
    }

    private val engine: ShadowTextToSpeech
        get() = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())

    private fun reportReady(status: Int = TextToSpeech.SUCCESS) = engine.onInitListener.onInit(status)

    @Test
    fun `the prompt speaks on the alarm usage, which is what carries it through Do Not Disturb`() {
        assertEquals(AudioAttributes.USAGE_ALARM, AndroidSpeaker.ALARM_ATTRIBUTES.usage)
    }

    @Test
    fun `the content type says speech, unlike the siren's, so voice processing treats it as speech`() {
        assertEquals(AudioAttributes.CONTENT_TYPE_SPEECH, AndroidSpeaker.ALARM_ATTRIBUTES.contentType)
    }

    @Test
    fun `the legacy stream parameter names the alarm stream too, so the two cannot disagree`() {
        assertEquals(
            AudioManager.STREAM_ALARM,
            AndroidSpeaker.alarmParams().getInt(TextToSpeech.Engine.KEY_PARAM_STREAM),
        )
    }

    @Test
    fun `the prompt spoken is docs 05 §2's sentence, out of the resource and not out of the code`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        reportReady()

        assertEquals(context.getString(R.string.speech_prompt_are_you_okay), engine.lastSpokenText)
    }

    @Test
    fun `the resource is the sentence docs 05 §2 names`() {
        assertEquals(
            "Are you okay? Tap the big button if you are fine.",
            context.getString(R.string.speech_prompt_are_you_okay),
        )
    }

    @Test
    fun `a later prompt replaces the earlier one rather than queueing behind it`() {
        speaker.prepare()
        reportReady()

        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)

        assertEquals(
            "the twenty-second prompt exists because the eight-second one went unanswered",
            TextToSpeech.QUEUE_FLUSH,
            engine.queueMode,
        )
        assertEquals(2, engine.spokenTextList.size)
    }

    @Test
    fun `a prompt asked for while the engine is still binding is spoken when it is ready`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)

        assertNull("nothing can be said before the engine reports in", engine.lastSpokenText)

        reportReady()

        assertEquals(context.getString(R.string.speech_prompt_are_you_okay), engine.lastSpokenText)
    }

    @Test
    @Config(shadows = [EagerShadowTextToSpeech::class])
    fun `an engine that reports in from inside its own constructor still speaks`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)

        assertEquals(context.getString(R.string.speech_prompt_are_you_okay), engine.lastSpokenText)
    }

    @Test
    fun `prepare binds an engine without saying anything`() {
        speaker.prepare()
        reportReady()

        assertNull("warming up is not speaking", engine.lastSpokenText)
    }

    @Test
    fun `preparing twice does not bind a second engine`() {
        speaker.prepare()
        val first = ShadowTextToSpeech.getLastTextToSpeechInstance()

        speaker.prepare()

        assertEquals(first, ShadowTextToSpeech.getLastTextToSpeechInstance())
    }

    @Test
    fun `an engine that reports a failure is recorded and nothing is spoken`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)

        reportReady(TextToSpeech.ERROR)

        assertNotNull("a phone with no TTS engine installed must still show the countdown", speaker.lastFailure)
        assertNull(engine.lastSpokenText)
    }

    @Test
    fun `the voice is set to the locale the sentence was resolved in`() {
        ShadowTextToSpeech.addLanguageAvailability(context.resources.configuration.locales[0])

        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        reportReady()

        assertEquals(
            "handing Polish text to an English voice produces something nobody can act on",
            context.resources.configuration.locales[0],
            engine.currentLanguage,
        )
    }

    @Test
    fun `a device with no voice for that language still speaks, and says why in the diagnostics`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        reportReady()

        assertNotNull(speaker.lastFailure)
        assertNotNull(
            "nothing on the alert path may block it, and a mispronounced question beats silence",
            engine.lastSpokenText,
        )
    }

    @Test
    fun `closing stops the utterance and shuts the engine down`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        reportReady()
        val bound = engine

        speaker.close()

        assertTrue(bound.isStopped)
        assertTrue("an engine left bound is a process connection held against no incident", bound.isShutdown)
    }

    @Test
    fun `a second close does not reach a shut-down engine`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        reportReady()
        speaker.close()
        ShadowTextToSpeech.reset()

        speaker.close()

        assertNull(
            "a retraction can arrive after the ten-minute close",
            ShadowTextToSpeech.getLastTextToSpeechInstance(),
        )
    }

    @Test
    fun `closing something that was never prepared does nothing`() {
        speaker.close()

        assertNull(ShadowTextToSpeech.getLastTextToSpeechInstance())
    }

    @Test
    fun `a second incident binds a new engine after the first was closed`() {
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        reportReady()
        speaker.close()

        speaker.prepare()
        speaker.speak(SpeechPrompt.ARE_YOU_OKAY)
        reportReady()

        assertFalse("a shut-down engine cannot be reused", engine.isShutdown)
        assertNotNull(engine.lastSpokenText)
    }
}
