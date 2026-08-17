package com.checkyoursenior.guardian.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class GuardianWhenTest {
    @Test
    fun `the last check carries a time, because the question is whether it was recent`() {
        val checked = GuardianWhen.formatCheckedAt(WHEN, ZONE, Locale.UK)

        assertTrue("expected a time in \"$checked\"", checked.contains(":"))
    }

    @Test
    fun `the verification date carries no time`() {
        val verified = GuardianWhen.formatVerifiedOn(WHEN, ZONE, Locale.UK)

        assertFalse("expected no time in \"$verified\"", verified.contains(":"))
    }

    @Test
    fun `the three formats answer three different questions`() {
        val checked = GuardianWhen.formatCheckedAt(WHEN, ZONE, Locale.UK)
        val verified = GuardianWhen.formatVerifiedOn(WHEN, ZONE, Locale.UK)
        val incident = GuardianWhen.formatIncidentAt(WHEN, ZONE, Locale.UK)

        assertEquals(
            "expected three distinct renderings, got $checked / $verified / $incident",
            3,
            setOf(checked, verified, incident).size,
        )
        assertTrue("an incident spells its month: \"$incident\"", incident.contains("Jul"))
        assertFalse("the self-check does not: \"$checked\"", checked.contains("Jul"))
    }

    @Test
    fun `the date is written in the reader's language`() {
        val polish = GuardianWhen.formatIncidentAt(WHEN, ZONE, Locale.forLanguageTag("pl"))

        assertTrue("expected a Polish month in \"$polish\"", polish.contains("lip"))
    }

    @Test
    fun `the reader's zone is the one the incident is stated in`() {
        val utc = GuardianWhen.formatIncidentAt(WHEN, ZoneId.of("UTC"), Locale.UK)
        val warsaw = GuardianWhen.formatIncidentAt(WHEN, ZoneId.of("Europe/Warsaw"), Locale.UK)

        assertTrue("expected 12:32 in \"$utc\"", utc.contains("12:32"))
        assertTrue("expected 14:32 in \"$warsaw\"", warsaw.contains("14:32"))
    }

    @Test
    fun `the date is written the way the reader writes dates`() {
        val uk = GuardianWhen.formatCheckedAt(WHEN, ZONE, Locale.UK)
        val us = GuardianWhen.formatCheckedAt(WHEN, ZONE, Locale.US)

        assertTrue("expected a day-first date, got $uk", uk.startsWith("28/07"))
        assertTrue("expected a month-first date, got $us", us.startsWith("7/28"))
    }

    private companion object {
        const val WHEN = 1_753_705_920_000L
        val ZONE: ZoneId = ZoneId.of("UTC")
    }
}
