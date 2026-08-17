package com.checkyoursenior.guardian.emergency.dispatch

import android.content.Context
import com.checkyoursenior.contract.GeoFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class SmsSegmentBudgetTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val impactMillis = 1_753_705_920_000L

    private val fix = GeoFix(
        latitude = 52.2297,
        longitude = 21.0122,
        accuracyMetres = 12.4f,
        epochMillis = impactMillis,
        provider = "fused",
    )

    private fun alert(context: Context): String = AndroidAlertMessages(context, "Halina", zone)
        .messageFor(
            incident(batteryPercent = 61, impactEpochMillis = impactMillis).copy(location = fix),
            target("ala"),
            AlertKind.ALERT,
        )

    @Test
    fun `the English alert fits two segments, and only just`() {
        val text = alert(RuntimeEnvironment.getApplication())

        assertTrue("the English copy left GSM-7: $text", isGsm7(text))
        assertEquals(2, segmentsOf(text))
        assertTrue("only ${306 - text.length} characters of headroom left", text.length > 230)
    }

    @Test
    @Config(qualifiers = "pl")
    fun `the Polish alert cannot fit two segments, and this is the figure`() {
        val text = alert(RuntimeEnvironment.getApplication())

        assertFalse("Polish without diacritics is not the language: $text", isGsm7(text))
        assertEquals("the budget is 2 segments; this is what the shipped copy costs", 4, segmentsOf(text))
        assertEquals("the Polish alert has changed length", 266, text.length)
    }

    @Test
    fun `the retraction is one segment in English and two in Polish, and cannot be one`() {
        val counts = listOf(null, "pl").associateWith { qualifier ->
            val text = AndroidAlertMessages(contextFor(qualifier), "Halina", zone).messageFor(
                incident(impactEpochMillis = impactMillis),
                target("ala"),
                AlertKind.RETRACTION,
            )
            segmentsOf(text) to text.length
        }

        assertEquals(1 to 111, counts[null])
        assertEquals(2 to 131, counts["pl"])
    }

    private fun contextFor(qualifier: String?): Context {
        val context: Context = RuntimeEnvironment.getApplication()
        if (qualifier == null) return context
        val configuration = android.content.res.Configuration(context.resources.configuration)
        configuration.setLocale(java.util.Locale.forLanguageTag(qualifier))
        return context.createConfigurationContext(configuration)
    }

    private companion object {
        const val GSM7 =
            "@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?" +
                "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"

        const val GSM7_SINGLE = 160
        const val GSM7_MULTIPART = 153
        const val UCS2_SINGLE = 70
        const val UCS2_MULTIPART = 67

        fun isGsm7(text: String): Boolean = text.all { it in GSM7 }

        fun segmentsOf(text: String): Int {
            val (single, multipart) =
                if (isGsm7(text)) GSM7_SINGLE to GSM7_MULTIPART else UCS2_SINGLE to UCS2_MULTIPART
            if (text.length <= single) return 1
            return (text.length + multipart - 1) / multipart
        }
    }
}
