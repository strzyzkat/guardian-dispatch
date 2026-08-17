package com.checkyoursenior.guardian.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class HomeFormattingTest {
    @Test
    fun `the drain figure follows the reader's language`() {
        assertEquals("1.4", formatPercent(1.4, Locale.UK))
        assertEquals("1,4", formatPercent(1.4, Locale.forLanguageTag("pl")))
    }

    @Test
    fun `the drain is rounded to one place, not truncated to none`() {
        assertEquals("1.4", formatPercent(1.44, Locale.UK))
        assertEquals("1.5", formatPercent(1.45, Locale.UK))
        assertEquals("2.0", formatPercent(2.0, Locale.UK))
    }

    private companion object {
        const val WHEN_TESTED = 1_753_705_920_000L
    }
}
