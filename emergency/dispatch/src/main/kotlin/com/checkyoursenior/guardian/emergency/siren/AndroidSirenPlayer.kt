package com.checkyoursenior.guardian.emergency.siren

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import com.checkyoursenior.guardian.common.DiagnosedComponent

class AndroidSirenPlayer : SirenPlayer, DiagnosedComponent {
    private var track: AudioTrack? = null

    var lastFailure: RuntimeException? = null
        private set

    override val diagnosticName: String = "the alarm sound"

    override val diagnosticFailure: String?
        get() = lastFailure?.toString()

    internal val audioTrack: AudioTrack? get() = track

    override fun start(volume: Float) {
        if (track != null) return
        val pcm = SirenTone.alarmPcm16()
        try {
            val opened = AudioTrack(alarmAttributes(), pcmFormat(), pcm.size, AudioTrack.MODE_STATIC, SESSION_ID)
            opened.write(pcm, 0, pcm.size)
            opened.setLoopPoints(0, SirenTone.frameCount, LOOP_FOREVER)
            opened.setVolume(volume)
            opened.play()
            track = opened
        } catch (e: IllegalStateException) {
            lastFailure = e
        }
    }

    override fun setVolume(volume: Float) {
        track?.setVolume(volume)
    }

    override fun stop() {
        val sounding = track ?: return
        track = null
        try {
            sounding.stop()
        } catch (e: IllegalStateException) {
            lastFailure = e
        } finally {
            sounding.release()
        }
    }

    private fun pcmFormat(): AudioFormat = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(SirenTone.SAMPLE_RATE_HZ)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()

    internal companion object {
        const val LOOP_FOREVER = -1
        const val SESSION_ID = AudioManager.AUDIO_SESSION_ID_GENERATE

        fun alarmAttributes(): AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }
}
