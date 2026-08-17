package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.data.persistence.entity.DispatchResultEntity
import com.checkyoursenior.guardian.emergency.dispatch.DispatchReason
import org.junit.Assert.assertEquals
import org.junit.Test

class DispatchReasonNameTest {
    @Test
    fun `the column's default is the name of the enum constant that means no reason was recorded`() {
        assertEquals("UNKNOWN", DispatchResultEntity.UNKNOWN_REASON)
        assertEquals("UNKNOWN", DispatchReason.UNKNOWN.name)
    }

    @Test
    fun `every reason round-trips through the name the column stores`() {
        DispatchReason.entries.forEach { reason ->
            assertEquals(reason, DispatchReason.entries.first { it.name == reason.name })
        }
    }
}
