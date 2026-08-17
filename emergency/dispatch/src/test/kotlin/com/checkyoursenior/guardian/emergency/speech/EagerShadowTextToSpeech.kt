package com.checkyoursenior.guardian.emergency.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowTextToSpeech

@Implements(TextToSpeech::class)
class EagerShadowTextToSpeech : ShadowTextToSpeech() {
    @Implementation
    @Suppress("FunctionNaming")
    override fun __constructor__(
        context: Context?,
        listener: TextToSpeech.OnInitListener?,
        engine: String?,
        packageName: String?,
        useFallback: Boolean,
    ) {
        super.__constructor__(context, listener, engine, packageName, useFallback)
        listener?.onInit(TextToSpeech.SUCCESS)
    }
}
