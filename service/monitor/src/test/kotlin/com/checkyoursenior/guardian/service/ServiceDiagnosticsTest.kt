package com.checkyoursenior.guardian.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceDiagnosticsTest {
    private val subject = ServiceDiagnostics()

    @Test
    fun `a healthy service reports nothing on either component`() {
        assertNull(subject.publishing.diagnosticFailure)
        assertNull(subject.foreground.diagnosticFailure)
    }

    @Test
    fun `a publisher that threw is readable on the screen, not just recorded`() {
        subject.lastPublishFailure = IllegalStateException("the engine host died")

        assertTrue(subject.publishing.diagnosticFailure.orEmpty().contains("the engine host died"))
        assertNull("and it is not the foreground's failure", subject.foreground.diagnosticFailure)
    }

    @Test
    fun `a refused foreground promotion is readable on the screen`() {
        subject.lastForegroundFailure = IllegalStateException("start not allowed")

        assertTrue(subject.foreground.diagnosticFailure.orEmpty().contains("start not allowed"))
        assertNull("and it is not the publisher's failure", subject.publishing.diagnosticFailure)
    }

    @Test
    fun `the two components are named apart`() {
        assertNotEquals(subject.publishing.diagnosticName, subject.foreground.diagnosticName)
        assertEquals("publishing what Guardian is doing", subject.publishing.diagnosticName)
        assertEquals("staying switched on in the background", subject.foreground.diagnosticName)
    }
}
