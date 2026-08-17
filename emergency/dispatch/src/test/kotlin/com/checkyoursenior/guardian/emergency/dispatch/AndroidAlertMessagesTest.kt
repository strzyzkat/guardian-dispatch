package com.checkyoursenior.guardian.emergency.dispatch

import android.content.Context
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.VitalsSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.ZoneId
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class AndroidAlertMessagesTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private val zone = ZoneId.of("Europe/Warsaw")

    private val impactMillis = 1_753_705_920_000L

    private val fix = GeoFix(
        latitude = 52.2297,
        longitude = 21.0122,
        accuracyMetres = 12.4f,
        epochMillis = impactMillis,
        provider = "fused",
    )

    private fun messages(name: String? = null, seconds: Int = 30) =
        AndroidAlertMessages(context, name, zone, countdownSeconds = { seconds })

    @Test
    fun `the whole template, with a live fix`() {
        val text = messages("Halina").messageFor(
            incident(batteryPercent = 61, impactEpochMillis = impactMillis).copy(location = fix),
            target("ala"),
            AlertKind.ALERT,
        )

        assertEquals(
            "GUARDIAN ALERT: Halina may have fallen and did not answer for 30 seconds. " +
                "Time 14:32. Location: https://maps.google.com/?q=52.22970,21.01220 (within 12 m). " +
                "Phone battery 61%. If you cannot reach them, please check on them or call for help.",
            text,
        )
    }

    @Test
    fun `no fix at all still dispatches, and says so`() {
        val text = messages("Halina").messageFor(
            incident(batteryPercent = 61, impactEpochMillis = impactMillis),
            target("ala"),
            AlertKind.ALERT,
        )

        assertTrue("expected the absence stated: $text", text.contains("Location unavailable"))
        assertFalse("no link may appear without a fix: $text", text.contains("maps.google.com"))
        assertTrue(text.contains("Phone battery 61%"))
    }

    @Test
    fun `a cached fix is labelled as one`() {
        val text = messages("Halina").messageFor(
            incident(impactEpochMillis = impactMillis).copy(location = fix.copy(isStale = true)),
            target("ala"),
            AlertKind.ALERT,
        )

        assertTrue("expected the staleness stated: $text", text.contains("Last known location"))
        assertTrue("expected the caveat kept: $text", text.contains("may be out of date"))
    }

    @Test
    fun `the accuracy is in the message so a two-kilometre fix is not read as an address`() {
        val text = messages().messageFor(
            incident(impactEpochMillis = impactMillis).copy(location = fix.copy(accuracyMetres = 2140f)),
            target("ala"),
            AlertKind.ALERT,
        )

        assertTrue("expected the accuracy: $text", text.contains("within 2140 m"))
    }

    @Test
    fun `the coordinates carry a decimal point under a comma-decimal locale`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("pl-PL"))
            val text = messages().messageFor(
                incident(impactEpochMillis = impactMillis).copy(location = fix),
                target("ala"),
                AlertKind.ALERT,
            )

            assertTrue("a comma in the link is a broken link: $text", text.contains("q=52.22970,21.01220"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `with no profile yet the subject is named in words rather than left blank`() {
        val text = messages().messageFor(incident(impactEpochMillis = impactMillis), target("ala"), AlertKind.ALERT)

        assertTrue(
            "expected the placeholder subject: $text",
            text.startsWith("GUARDIAN ALERT: The person carrying this phone"),
        )
    }

    @Test
    fun `a blank name falls back the same way an absent one does`() {
        val text =
            messages("   ").messageFor(incident(impactEpochMillis = impactMillis), target("ala"), AlertKind.ALERT)

        assertTrue("expected the placeholder subject: $text", text.contains("The person carrying this phone"))
    }

    @Test
    fun `and docs06 7 no vitals reach the message`() {
        val withVitals = incident(impactEpochMillis = impactMillis).copy(
            location = fix,
            vitals = VitalsSnapshot(heartRateBpmAfter = 41, available = true),
        )

        val text = messages("Halina").messageFor(withVitals, target("ala"), AlertKind.ALERT)

        assertFalse("no heart rate may appear: $text", text.contains("41"))
    }

    @Test
    fun `the retraction says false alarm and names the alert it takes back`() {
        val text = messages("Halina").messageFor(
            incident(impactEpochMillis = impactMillis).copy(location = fix),
            target("ala"),
            AlertKind.RETRACTION,
        )

        assertEquals(
            "GUARDIAN: FALSE ALARM. Halina says they are fine and does not need help. " +
                "Please ignore the alert sent at 14:32.",
            text,
        )
    }

    @Test
    fun `the retraction is not a second alert and carries no location or battery`() {
        val text = messages("Halina").messageFor(
            incident(batteryPercent = 61, impactEpochMillis = impactMillis).copy(location = fix),
            target("ala"),
            AlertKind.RETRACTION,
        )

        assertFalse("a retraction must not open as an alert: $text", text.contains("GUARDIAN ALERT"))
        assertFalse("no map link in a retraction: $text", text.contains("maps.google.com"))
        assertFalse("no battery figure in a retraction: $text", text.contains("61%"))
    }

    @Test
    fun `the follow-up carries the better fix and refers back to the alert`() {
        val text = messages("Halina").messageFor(
            incident(impactEpochMillis = impactMillis).copy(location = fix),
            target("ala"),
            AlertKind.LOCATION_UPDATE,
        )

        assertEquals(
            "GUARDIAN UPDATE about the alert for Halina at 14:32: a better location is now known — " +
                "https://maps.google.com/?q=52.22970,21.01220 (within 12 m).",
            text,
        )
    }

    @Test
    fun `a follow-up with no fix falls back to the alert wording rather than crashing`() {
        val text = messages("Halina").messageFor(
            incident(impactEpochMillis = impactMillis),
            target("ala"),
            AlertKind.LOCATION_UPDATE,
        )

        assertTrue("expected the alert's own absence wording: $text", text.contains("Location unavailable"))
    }

    @Test
    fun `the alert names the countdown the user actually chose`() {
        val fell = incident(impactEpochMillis = impactMillis).copy(location = fix)
        val twenty = messages(seconds = 20).messageFor(fell, target("ala"), AlertKind.ALERT)
        val sixty = messages(seconds = 60).messageFor(fell, target("ala"), AlertKind.ALERT)

        assertTrue("expected 20 s in: $twenty", twenty.contains("did not answer for 20 seconds"))
        assertTrue("expected 60 s in: $sixty", sixty.contains("did not answer for 60 seconds"))
    }

    @Test
    fun `the stale-location and no-location alerts name it too`() {
        val staleFix = incident(impactEpochMillis = impactMillis).copy(location = fix.copy(isStale = true))
        val noFix = incident(impactEpochMillis = impactMillis)
        val stale = messages(seconds = 60).messageFor(staleFix, target("ala"), AlertKind.ALERT)
        val none = messages(seconds = 20).messageFor(noFix, target("ala"), AlertKind.ALERT)

        assertTrue("expected 60 s in: $stale", stale.contains("did not answer for 60 seconds"))
        assertTrue("expected 20 s in: $none", none.contains("did not answer for 20 seconds"))
    }

    @Test
    fun `the length is read when the message is composed, not when the factory is built`() {
        var seconds = 30
        val factory = AndroidAlertMessages(context, null, zone, countdownSeconds = { seconds })

        seconds = 60

        val fell = incident(impactEpochMillis = impactMillis).copy(location = fix)
        assertTrue(factory.messageFor(fell, target("ala"), AlertKind.ALERT).contains("60 seconds"))
    }
}
