package com.checkyoursenior.guardian.model.contacts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ContactIdTest {
    @Test
    fun `one phone number typed four ways is one contact`() {
        val ids = listOf(
            "+48111222333",
            "+48 111 222 333",
            "48 111 222 333",
            "(+48) 111-222-333",
        ).map(::contactIdFor)

        assertEquals(1, ids.distinct().size, "expected one id, got $ids")
    }

    @Test
    fun `two different numbers are two contacts`() {
        assertNotEquals(contactIdFor("+48111222333"), contactIdFor("+48111222334"))
    }

    @Test
    fun `an id says what it is an id for`() {
        assertEquals("contact-48111222333", contactIdFor("+48 111 222 333"))
    }

    @Test
    fun `a number with no digits still produces a distinguishable id`() {
        assertEquals("contact-", contactIdFor("+-- --"))
    }
}
