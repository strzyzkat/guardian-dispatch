package com.checkyoursenior.guardian.emergency.dispatch

import android.content.Context
import com.checkyoursenior.contract.GeoFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pl")
class PolishAlertMessagesTest {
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
    fun `the whole template, in Polish, with a live fix`() {
        val text = messages("Halina").messageFor(
            incident(batteryPercent = 61, impactEpochMillis = impactMillis).copy(location = fix),
            target("ala"),
            AlertKind.ALERT,
        )

        assertEquals(
            "ALARM GUARDIAN: możliwy upadek, Halina nie reaguje od 30 sekund. Godzina 14:32. " +
                "Lokalizacja: https://maps.google.com/?q=52.22970,21.01220 (dokładność 12 m). " +
                "Bateria telefonu 61%. Jeśli nie możesz się z tą osobą skontaktować, sprawdź, " +
                "co się dzieje, lub wezwij pomoc.",
            text,
        )
    }

    @Test
    fun `the maps link keeps its decimal points in a locale that writes commas`() {
        val text = messages("Halina").messageFor(
            incident(impactEpochMillis = impactMillis).copy(location = fix),
            target("ala"),
            AlertKind.ALERT,
        )

        assertTrue(
            "a decimal comma turns one coordinate pair into four arguments: $text",
            text.contains("?q=52.22970,21.01220"),
        )
    }

    @Test
    fun `no fix at all still says so, in Polish`() {
        val text = messages("Halina").messageFor(
            incident(batteryPercent = 61, impactEpochMillis = impactMillis),
            target("ala"),
            AlertKind.ALERT,
        )

        assertTrue(text, text.contains("Lokalizacja niedostępna"))
        assertTrue("the battery still has to arrive: $text", text.contains("Bateria telefonu 61%"))
    }

    @Test
    fun `the unnamed subject reads as a clause, not as a label`() {
        val text = messages().messageFor(
            incident(impactEpochMillis = impactMillis),
            target("ala"),
            AlertKind.RETRACTION,
        )

        assertEquals(
            "GUARDIAN: FAŁSZYWY ALARM. osoba, która ma przy sobie ten telefon zgłasza, że nic " +
                "się nie stało i pomoc nie jest potrzebna. Zignoruj alarm wysłany o godzinie 14:32.",
            text,
        )
    }

    @Test
    fun `no sentence about the fall inflects for a gender Guardian was never told`() {
        val subjects = listOf(null, "Halina", "Marek")
        val texts = subjects.flatMap { name ->
            AlertKind.entries.map { kind ->
                messages(name).messageFor(
                    incident(impactEpochMillis = impactMillis).copy(location = fix),
                    target("ala"),
                    kind,
                )
            }
        }

        for (text in texts) {
            for (gendered in GENDERED_PAST_TENSES) {
                assertTrue(
                    "'$gendered' commits Guardian to a gender it was never told: $text",
                    !text.contains(gendered),
                )
            }
        }
        assertEquals(subjects.size * AlertKind.entries.size, texts.size)
        assertTrue("a forbidden-word check over empty strings proves nothing", texts.all { it.length > 60 })
        assertEquals(subjects.size, texts.count { it.startsWith("ALARM GUARDIAN: możliwy upadek,") })
    }

    private companion object {
        val GENDERED_PAST_TENSES = listOf(
            "upadła", "upadł", "przewróciła", "przewrócił", "mogła", "mógł ",
            "odpowiedziała", "odpowiedział", "wysłał(a)", "jest pewna", "jest pewien",
        )
    }

    @Test
    fun `the countdown length takes the right Polish form`() {
        val fell = incident(impactEpochMillis = impactMillis).copy(location = fix)
        fun text(seconds: Int) = messages("Halina", seconds).messageFor(fell, target("ala"), AlertKind.ALERT)

        assertTrue("many: ${text(30)}", text(30).contains("nie reaguje od 30 sekund."))
        assertTrue("few: ${text(22)}", text(22).contains("nie reaguje od 22 sekund."))
        assertTrue("one: ${text(1)}", text(1).contains("nie reaguje od 1 sekundy."))
    }
}
