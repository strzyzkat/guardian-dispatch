package com.checkyoursenior.guardian.emergency.siren

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SirenToneTest {
    private val pcm = SirenTone.alarmPcm16()

    @Test
    fun `the loop is one high segment and one low segment of 16-bit mono`() {
        assertEquals(SirenTone.SEGMENT_FRAMES * 2, SirenTone.frameCount)
        assertEquals(SirenTone.frameCount * SirenTone.BYTES_PER_FRAME, pcm.size)
    }

    @Test
    fun `both tones complete a whole number of cycles, so no join clicks`() {
        assertTrue(SirenTone.joinsAtZeroCrossing(SirenTone.HIGH_HZ))
        assertTrue(SirenTone.joinsAtZeroCrossing(SirenTone.LOW_HZ))

        assertFalse(SirenTone.joinsAtZeroCrossing(SirenTone.HIGH_HZ + 1))
    }

    @Test
    fun `every join in the loop is continuous, so nothing clicks twice a second`() {
        assertEquals(0, sampleAt(0))
        assertEquals(0, sampleAt(SirenTone.SEGMENT_FRAMES))

        val wrapStep = abs(sampleAt(0) - sampleAt(SirenTone.frameCount - 1))
        val largestStep = (0 until SirenTone.frameCount - 1).maxOf { abs(sampleAt(it + 1) - sampleAt(it)) }
        assertTrue("the loop wraps with a step of $wrapStep against $largestStep", wrapStep <= largestStep)
    }

    @Test
    fun `the waveform stays off the rail so a device with makeup gain does not clip it`() {
        val peak = (0 until SirenTone.frameCount).maxOf { abs(sampleAt(it)) }

        assertTrue("peak $peak is at or over full scale", peak < Short.MAX_VALUE.toInt())
        assertTrue("peak $peak is too quiet to be an alarm", peak > Short.MAX_VALUE * 0.8)
    }

    @Test
    fun `the two halves really are two different tones`() {
        val high = zeroCrossings(0, SirenTone.SEGMENT_FRAMES)
        val low = zeroCrossings(SirenTone.SEGMENT_FRAMES, SirenTone.frameCount)

        assertEquals(440, high)
        assertEquals(330, low)
    }

    @Test
    fun `samples are little-endian, the byte order every Android PCM path assumes`() {
        val quarterCycle = SirenTone.SAMPLE_RATE_HZ / (4 * SirenTone.HIGH_HZ)
        val index = quarterCycle * SirenTone.BYTES_PER_FRAME
        val littleEndian = (pcm[index].toInt() and 0xFF) or (pcm[index + 1].toInt() shl 8)

        assertTrue("a byte-swapped peak reads as $littleEndian", littleEndian > Short.MAX_VALUE * 0.8)
    }

    @Test
    fun `a frequency that does not fit whole cycles is refused rather than clicking twice a second`() {
        assertFalse(SirenTone.joinsAtZeroCrossing(HZ_THAT_DOES_NOT_FIT))

        val refused = assertThrows(IllegalArgumentException::class.java) {
            SirenTone.alarmPcm16(highHz = HZ_THAT_DOES_NOT_FIT)
        }
        assertTrue(refused.message!!.contains("$HZ_THAT_DOES_NOT_FIT Hz"))
    }

    private fun sampleAt(frame: Int): Int {
        val index = frame * SirenTone.BYTES_PER_FRAME
        return ((pcm[index].toInt() and 0xFF) or (pcm[index + 1].toInt() shl 8)).toShort().toInt()
    }

    private fun zeroCrossings(fromFrame: Int, toFrame: Int): Int =
        (fromFrame until toFrame - 1).count { sampleAt(it) <= 0 && sampleAt(it + 1) > 0 }

    private companion object {
        const val HZ_THAT_DOES_NOT_FIT = 1_001
    }
}
