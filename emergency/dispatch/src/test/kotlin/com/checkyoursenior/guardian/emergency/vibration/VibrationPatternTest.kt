package com.checkyoursenior.guardian.emergency.vibration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class VibrationPatternTest {
    @Test
    fun `the alarm pattern buzzes at full amplitude`() {
        assertEquals(
            "the alarm is strong; anything below the maximum is a choice nobody asked for",
            listOf(255, 0, 255, 0),
            VibrationPattern.ALARM.amplitudes,
        )
    }

    @Test
    fun `the alarm pattern repeats from its first segment`() {
        assertEquals(0, VibrationPattern.ALARM.repeatIndex)
    }

    @Test
    fun `each alarm buzz is long enough to be felt rather than ticked`() {
        val buzzes = VibrationPattern.ALARM.timingsMillis
            .filterIndexed { i, _ -> VibrationPattern.ALARM.amplitudes[i] > 0 }

        assertTrue(
            "a notification tick is tens of milliseconds; this has to be felt through a pocket: $buzzes",
            buzzes.all { it >= MIN_PERCEPTIBLE_BUZZ_MILLIS },
        )
    }

    @Test
    fun `the alarm pattern has a silent gap, so it reads as a rhythm and not as a continuous buzz`() {
        val silences = VibrationPattern.ALARM.timingsMillis
            .filterIndexed { i, _ -> VibrationPattern.ALARM.amplitudes[i] == 0 }

        assertTrue("a pattern with no silence in it is just 'on': $silences", silences.any { it > 0 })
    }

    @Test
    fun `one cycle of the alarm pattern is a couple of seconds, so the rhythm is legible`() {
        assertEquals(2200L, VibrationPattern.ALARM.cycleMillis)
    }

    @Test
    fun `the timings-only form starts with a silence, because index zero is off in that call`() {
        assertEquals(
            listOf(0L, 600L, 200L, 600L, 800L),
            VibrationPattern.ALARM.onOffTimingsMillis,
        )
    }

    @Test
    fun `the repeat index moves with the leading silence`() {
        assertEquals(
            "repeating from segment 0 of the amplitude form is segment 1 of the legacy one",
            VibrationPattern.ALARM.repeatIndex + 1,
            VibrationPattern.ALARM.onOffRepeatIndex,
        )
    }

    @Test
    fun `both forms describe the same total buzzing time`() {
        val amplitudeForm = VibrationPattern.ALARM.timingsMillis
            .filterIndexed { i, _ -> VibrationPattern.ALARM.amplitudes[i] > 0 }
            .sum()
        val legacyForm = VibrationPattern.ALARM.onOffTimingsMillis
            .filterIndexed { i, _ -> i % 2 == 1 }
            .sum()

        assertEquals(amplitudeForm, legacyForm)
    }

    @Test
    fun `a pattern whose timings and amplitudes disagree in length is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(timingsMillis = listOf(100L, 100L), amplitudes = listOf(255), repeatIndex = 0)
        }
    }

    @Test
    fun `an amplitude above the maximum is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(100L), listOf(VibrationPattern.MAX_AMPLITUDE + 1), 0)
        }
    }

    @Test
    fun `a negative timing is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(600L, -1L), listOf(255, 0), 0)
        }
    }

    @Test
    fun `a pattern whose every buzz is zero-length is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(0L, 100L), listOf(255, 0), 0)
        }
    }

    @Test
    fun `a negative amplitude is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(100L), listOf(-1), 0)
        }
    }

    @Test
    fun `a repeat index past the end of the pattern is refused, and the message says which field`() {
        val refused = assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(100L, 100L), listOf(255, 0), 2)
        }

        assertTrue("said: ${refused.message}", refused.message.orEmpty().contains("repeat index"))
    }

    @Test
    fun `a negative repeat index is refused, and the message says which field`() {
        val refused = assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(100L, 100L), listOf(255, 0), -1)
        }

        assertTrue("said: ${refused.message}", refused.message.orEmpty().contains("repeat index"))
    }

    @Test
    fun `a repeat cycle of zero total duration is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(600L, 0L), listOf(255, 0), 1)
        }
    }

    @Test
    fun `a pattern that does not alternate on and off is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(100L, 100L), listOf(255, 128), 0)
        }
    }

    @Test
    fun `a pattern that starts silent is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            VibrationPattern(listOf(100L, 100L), listOf(0, 255), 0)
        }
    }

    private companion object {
        const val MIN_PERCEPTIBLE_BUZZ_MILLIS = 300L
    }
}
