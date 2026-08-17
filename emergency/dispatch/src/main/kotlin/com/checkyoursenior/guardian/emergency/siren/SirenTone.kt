package com.checkyoursenior.guardian.emergency.siren

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

internal object SirenTone {
    const val SAMPLE_RATE_HZ: Int = 44_100

    const val SEGMENT_FRAMES: Int = SAMPLE_RATE_HZ / 2

    const val HIGH_HZ: Int = 880

    const val LOW_HZ: Int = 660

    const val BYTES_PER_FRAME: Int = 2

    private const val AMPLITUDE: Double = 0.9

    private const val BYTE_MASK: Int = 0xFF
    private const val BITS_PER_BYTE: Int = 8

    val frameCount: Int get() = SEGMENT_FRAMES * 2

    fun alarmPcm16(highHz: Int = HIGH_HZ, lowHz: Int = LOW_HZ): ByteArray {
        val pcm = ByteArray(frameCount * BYTES_PER_FRAME)
        writeSegment(pcm, offsetFrames = 0, frequencyHz = highHz)
        writeSegment(pcm, offsetFrames = SEGMENT_FRAMES, frequencyHz = lowHz)
        return pcm
    }

    fun joinsAtZeroCrossing(frequencyHz: Int): Boolean =
        (frequencyHz.toLong() * SEGMENT_FRAMES) % SAMPLE_RATE_HZ == 0L

    private fun writeSegment(pcm: ByteArray, offsetFrames: Int, frequencyHz: Int) {
        require(joinsAtZeroCrossing(frequencyHz)) {
            "$frequencyHz Hz does not complete a whole number of cycles in $SEGMENT_FRAMES frames"
        }
        @Suppress("MagicNumber")
        val radiansPerFrame = 2.0 * PI * frequencyHz / SAMPLE_RATE_HZ
        for (frame in 0 until SEGMENT_FRAMES) {
            val sample = (sin(frame * radiansPerFrame) * AMPLITUDE * Short.MAX_VALUE).roundToInt()
            val index = (offsetFrames + frame) * BYTES_PER_FRAME
            pcm[index] = (sample and BYTE_MASK).toByte()
            pcm[index + 1] = ((sample shr BITS_PER_BYTE) and BYTE_MASK).toByte()
        }
    }
}
