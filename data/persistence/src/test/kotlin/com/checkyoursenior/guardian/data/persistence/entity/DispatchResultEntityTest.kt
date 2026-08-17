package com.checkyoursenior.guardian.data.persistence.entity

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.guardian.data.persistence.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DispatchResultEntityTest {
    @Test
    fun `a dispatch result round-trips`() {
        val result = Fixtures.dispatchResult()

        val row = result.toEntity(Fixtures.INCIDENT_ID, alertKind = "ALERT", attemptNumber = 1)

        assertEquals(Fixtures.INCIDENT_ID, row.incidentId)
        assertEquals("ALERT", row.alertKind)
        assertEquals(1, row.attemptNumber)
        assertEquals(result, row.toDispatchResult())
    }

    @Test
    fun `the row carries the whole target rather than a reference to a contact`() {
        val target = Fixtures.target(
            id = "contact-bea",
            displayName = "Bea",
            address = "+48987654321",
            priority = 2,
        )

        val row = Fixtures.dispatchResult(target = target)
            .toEntity(Fixtures.INCIDENT_ID, "ALERT", attemptNumber = 1)

        assertEquals("contact-bea", row.target.id)
        assertEquals("Bea", row.target.displayName)
        assertEquals("+48987654321", row.target.address)
        assertEquals(DispatchChannel.SMS.name, row.target.channel)
        assertEquals(2, row.target.priority)
    }

    @Test
    fun `the local alarm is recorded with an empty address`() {
        val alarm = Fixtures.target(
            id = "local-alarm",
            displayName = "this phone",
            channel = DispatchChannel.LOCAL_ALARM,
            address = "",
        )

        val row = Fixtures.dispatchResult(target = alarm)
            .toEntity(Fixtures.INCIDENT_ID, "ALERT", attemptNumber = 1)

        assertEquals("", row.target.address)
        assertEquals(alarm, requireNotNull(row.toDispatchResult()).target)
    }

    @Test
    fun `the alert kind survives so a retraction is not read as a second alert`() {
        val kinds = listOf("ALERT", "RETRACTION", "LOCATION_UPDATE", "A_KIND_FROM_THE_FUTURE")

        val rows = kinds.map {
            Fixtures.dispatchResult().toEntity(Fixtures.INCIDENT_ID, it, attemptNumber = 1)
        }

        assertEquals(kinds, rows.map { it.alertKind })
    }

    @Test
    fun `a failed attempt keeps its diagnostic detail`() {
        val failure = Fixtures.dispatchResult(
            success = false,
            detail = "rate limited [attempt 2]",
        )

        val row = failure.toEntity(Fixtures.INCIDENT_ID, "ALERT", attemptNumber = 2)

        assertEquals(false, row.success)
        assertEquals("rate limited [attempt 2]", row.detail)
        assertEquals(2, row.attemptNumber)
    }

    @Test
    fun `a result on an unknown channel is not resolved to a known one`() {
        val row = Fixtures.dispatchResult().toEntity(Fixtures.INCIDENT_ID, "ALERT", 1)
            .let { it.copy(target = it.target.copy(channel = "SATELLITE_UPLINK")) }

        assertNull(row.toDispatchResult())
    }
}
