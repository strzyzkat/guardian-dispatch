package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.emergency.countdown.Refusal
import com.checkyoursenior.guardian.emergency.countdown.RefusalReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RefusedFallLogTest {
    private val log = RefusedFallLog(capacity = 3)

    @Test
    fun `an empty log has nothing to report and says so without throwing`() {
        assertEquals(emptyList<RefusedFall>(), log.refusals)
        assertNull(log.refusals.lastOrNull())
    }

    @Test
    fun `refusals are kept oldest first, with the verdict that confirmed the fall`() {
        val verdict = verdict(isFall = true)
        log.record(RefusedFall(refusal("incident-2"), verdict))
        log.record(RefusedFall(refusal("incident-3"), verdict))

        assertEquals(listOf("incident-2", "incident-3"), log.refusals.map { it.refusal.incidentId })
        assertEquals("the fall's own feature vector is what the log persists", verdict, log.refusals.first().verdict)
        assertEquals("incident-3", log.refusals.last().refusal.incidentId)
    }

    @Test
    fun `the oldest entry is evicted rather than the process growing for weeks`() {
        (2..6).forEach { log.record(RefusedFall(refusal("incident-$it"), verdict(isFall = true))) }

        assertEquals(3, log.refusals.size)
        assertEquals(listOf("incident-4", "incident-5", "incident-6"), log.refusals.map { it.refusal.incidentId })
    }

    @Test
    fun `a refusal whose verdict went missing is still recorded`() {
        log.record(RefusedFall(refusal("incident-2"), verdict = null))

        assertEquals(1, log.refusals.size)
        assertNull(log.refusals.single().verdict)
    }

    @Test
    fun `the list handed out is a copy, so a reader cannot be surprised mid-recompose`() {
        log.record(RefusedFall(refusal("incident-2"), verdict(isFall = true)))
        val held = log.refusals

        log.record(RefusedFall(refusal("incident-3"), verdict(isFall = true)))

        assertEquals(1, held.size)
        assertEquals(2, log.refusals.size)
    }

    @Test
    fun `a log with no room is refused at construction`() {
        assertThrows(IllegalArgumentException::class.java) { RefusedFallLog(capacity = 0) }
    }

    private fun refusal(incidentId: String) =
        Refusal(incidentId, LIVE_INCIDENT, RefusalReason.COUNTDOWN_LIVE)

    private companion object {
        const val LIVE_INCIDENT = "incident-1"
    }
}
