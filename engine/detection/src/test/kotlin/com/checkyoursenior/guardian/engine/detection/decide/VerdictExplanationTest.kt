package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.guardian.engine.detection.featureVector
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VerdictExplanationTest {
    private val specRate = 208f

    @Test
    fun the_fall_line_of_the_spec_is_reproduced_field_for_field() {
        val features = specFallExample().copy(fallConfidence = 0.92f, dropConfidence = 0.01f)

        val line = VerdictExplanation.render("FALL", features, FULL_RATE_HZ)

        assertEquals(
            "FALL  conf=0.92 drop=0.01 | ff 0.41g/310ms | imp 4.2g w=58ms j=1.9e3 sat=0 | " +
                "rot 74°/aw 21° | post 81° | drop 1.12m | imm 0.93 resp 0.07 | rate 205Hz",
            line,
        )
    }

    @Test
    fun the_drop_line_of_the_spec_is_reproduced_field_for_field() {
        val features = specDropExample().copy(fallConfidence = 0.44f, dropConfidence = 0.81f)

        val line = VerdictExplanation.render("DROP", features, specRate)

        assertEquals(
            "DROP  conf=0.44 drop=0.81 | ff 0.08g/455ms | imp 31.5g w=4ms j=2.1e4 sat=6 reb=2 | " +
                "rot 120°/aw 71° | post 96° | drop 0.98m | imm 0.99 resp 0.00 | rate 208Hz",
            line,
        )
    }

    @Test
    fun the_rebound_token_is_omitted_only_when_the_count_is_a_measured_zero() {
        val zero = VerdictExplanation.render("FALL", specFallExample(), FULL_RATE_HZ)
        val two = VerdictExplanation.render("DROP", specDropExample(), specRate)
        val absent = VerdictExplanation.render(
            "FALL",
            specFallExample().copy(reboundPeakCount = -1),
            FULL_RATE_HZ,
        )

        assertFalse(zero.contains("reb="), "a measured zero is the default state and says so by omission")
        assertTrue(two.contains(" reb=2 "))
        assertTrue(absent.contains(" reb=n/a "), "an unmeasured count must not look like a measured zero")
    }

    @Test
    fun every_unmeasured_slot_prints_n_slash_a_and_no_label_moves() {
        val line = VerdictExplanation.render("ENGINE_MUTED", featureVector(), Float.NaN)

        assertEquals(
            "ENGINE_MUTED conf=n/a drop=n/a | ff n/a/n/a | imp n/a w=n/a j=n/a sat=n/a reb=n/a | " +
                "rot n/a/aw n/a | post n/a | drop n/a | imm n/a resp n/a | rate n/a",
            line,
        )
    }

    @Test
    fun a_slump_entry_prints_no_freefall_numbers_but_keeps_the_rest() {
        val slump = specFallExample().copy(
            freefallMinG = Float.NaN,
            freefallDurationNanos = -1L,
            freefallDepthRatio = Float.NaN,
            fallConfidence = 0.80f,
            dropConfidence = 0.10f,
        )

        val line = VerdictExplanation.render("FALL", slump, FULL_RATE_HZ)

        assertTrue(line.contains("| ff n/a/n/a |"), line)
        assertTrue(line.contains("| imp 4.2g"), line)
    }

    @Test
    fun the_line_is_locale_independent_so_a_polish_device_does_not_log_decimal_commas() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            val line = VerdictExplanation.render("FALL", specFallExample(), FULL_RATE_HZ)
            assertFalse(line.contains(','), "a comma decimal separator breaks every log parser: $line")
            assertTrue(line.contains("1.12m"), line)
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun the_line_carries_no_newline_so_one_verdict_is_one_log_record() {
        val line = VerdictExplanation.render("DROP", specDropExample(), specRate)

        assertFalse(line.any { it == '\n' || it == '\r' })
    }

    @Test
    fun a_long_reason_tag_still_leaves_exactly_one_space_before_the_confidences() {
        val line = VerdictExplanation.render("NO_IMPACT_IN_WINDOW", featureVector(), Float.NaN)

        assertTrue(line.startsWith("NO_IMPACT_IN_WINDOW conf="), line)
    }

    @Test
    fun jerk_is_printed_as_one_significant_decimal_and_an_exponent() {
        fun jerk(value: Float) =
            VerdictExplanation.render("FALL", featureVector(impactJerk = value), Float.NaN)
                .substringAfter("j=").substringBefore(' ')

        assertEquals("1.9e3", jerk(1_900f))
        assertEquals("2.1e4", jerk(21_000f))
        assertEquals("5.0e0", jerk(5f))
        assertEquals("8.0e-1", jerk(0.8f))
        assertEquals("0.0e0", jerk(0f))
    }

    @Test
    fun a_mantissa_that_rounds_up_to_ten_is_renormalised_rather_than_printed_as_ten() {
        val line = VerdictExplanation.render("FALL", featureVector(impactJerk = 9_990f), Float.NaN)

        assertTrue(line.contains("j=1.0e4"), "9990 m/s³ must read 1.0e4, never 10.0e3: $line")
    }

    @Test
    fun an_infinite_jerk_reads_as_unmeasured_rather_than_as_the_word_infinity() {
        val line = VerdictExplanation.render("FALL", featureVector(impactJerk = Float.POSITIVE_INFINITY), 0f)

        assertTrue(line.contains("j=n/a"), line)
    }
}
