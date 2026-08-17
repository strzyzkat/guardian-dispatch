package com.checkyoursenior.guardian.data.persistence.db

import com.checkyoursenior.guardian.data.persistence.Fixtures
import com.checkyoursenior.guardian.model.incident.toRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ConvertersTest {
    @Test
    fun `a verdict round-trips through its column`() {
        val verdict = Fixtures.verdict().toRecord()

        assertEquals(verdict, Converters.stringToVerdict(Converters.verdictToString(verdict)))
    }

    @Test
    fun `a verdict full of NaN sentinels encodes rather than throwing`() {
        val unmeasurable = Fixtures.verdict(features = Fixtures.features()).toRecord()

        val read = Converters.stringToVerdict(Converters.verdictToString(unmeasurable))

        assertEquals(
            unmeasurable.features.freefallMinG.toRawBits(),
            read.features.freefallMinG.toRawBits(),
        )
        assertEquals(-1, read.features.saturatedSampleCount)
    }

    @Test
    fun `a corrupt verdict column is a failure rather than an empty incident`() {
        assertThrows(IllegalArgumentException::class.java) {
            Converters.stringToVerdict("{ not json")
        }
    }

    @Test
    fun `the heart-rate series round-trips`() {
        assertEquals("118,126,131", Converters.intListToString(listOf(118, 126, 131)))
        assertEquals(listOf(118, 126, 131), Converters.stringToIntList("118,126,131"))
    }

    @Test
    fun `an empty series survives the round trip as an empty series`() {
        assertEquals("", Converters.intListToString(emptyList()))
        assertEquals(emptyList<Int>(), Converters.stringToIntList(""))
    }

    @Test
    fun `a single-sample series is not mistaken for an empty one`() {
        assertEquals("126", Converters.intListToString(listOf(126)))
        assertEquals(listOf(126), Converters.stringToIntList("126"))
    }

    @Test
    fun `a corrupt heart-rate series is a failure rather than a series nobody measured`() {
        val thrown = assertThrows(IllegalArgumentException::class.java) {
            Converters.stringToIntList("118,x,131")
        }

        val message = requireNotNull(thrown.message)
        assertTrue(message, message.contains("heart_rate_samples_after"))
        assertTrue(message, message.contains("x"))
    }

    @Test
    fun `the near misses are corruption too, because this app writes none of them`() {
        listOf("118,", ",118", "118, 126", " 118", "126.0", "99999999999").forEach { encoded ->
            assertThrows(encoded, IllegalArgumentException::class.java) {
                Converters.stringToIntList(encoded)
            }
        }
    }
}
