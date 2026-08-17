package com.checkyoursenior.guardian.emergency.siren

import android.media.AudioTrack
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioTrack

@Implements(AudioTrack::class)
class RecordingShadowAudioTrack : ShadowAudioTrack() {
    @Implementation
    override fun native_write_byte(
        audioData: ByteArray?,
        offsetInBytes: Int,
        sizeInBytes: Int,
        format: Int,
        blocking: Boolean,
    ): Int {
        writes += Write(audioData?.size ?: 0, sizeInBytes, format)
        return super.native_write_byte(audioData, offsetInBytes, sizeInBytes, format, blocking)
    }

    @Implementation
    fun setLoopPoints(startInFrames: Int, endInFrames: Int, loopCount: Int): Int {
        loops += Loop(startInFrames, endInFrames, loopCount)
        return AudioTrack.SUCCESS
    }

    @Implementation
    fun setVolume(gain: Float): Int {
        gains += gain
        return AudioTrack.SUCCESS
    }

    data class Write(val bufferBytes: Int, val sizeInBytes: Int, val encoding: Int)

    data class Loop(val startInFrames: Int, val endInFrames: Int, val loopCount: Int)

    companion object {
        val writes = mutableListOf<Write>()
        val loops = mutableListOf<Loop>()
        val gains = mutableListOf<Float>()

        fun reset() {
            writes.clear()
            loops.clear()
            gains.clear()
        }
    }
}

@Implements(AudioTrack::class)
class RefusingShadowAudioTrack : ShadowAudioTrack() {
    @Implementation
    fun play(): Unit = error("play() called on uninitialized AudioTrack.")
}

@Implements(AudioTrack::class)
class UnstoppableShadowAudioTrack : ShadowAudioTrack() {
    @Implementation
    fun stop(): Unit = error("stop() called on uninitialized AudioTrack.")

    @Implementation
    fun release() {
        releases++
    }

    companion object {
        var releases: Int = 0

        fun reset() {
            releases = 0
        }
    }
}
