package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DispatchTargetsTest {
    @Test
    fun `the local alarm addresses nobody, which is what keeps it out of the contact book`() {
        assertTrue(
            "DispatchTargets.LOCAL_ALARM.address must stay blank: :data:persistence's " +
                "toContactEntity refuses a blank address, and that is the only thing stopping the " +
                "local alarm becoming a contact Phase 6's CRUD can delete.",
            DispatchTargets.LOCAL_ALARM.address.isBlank(),
        )
    }

    @Test
    fun `the local alarm is on its own channel and carries the id the dispatcher orders on`() {
        assertEquals(DispatchChannel.LOCAL_ALARM, DispatchTargets.LOCAL_ALARM.channel)
        assertEquals(DispatchTargets.LOCAL_ALARM_ID, DispatchTargets.LOCAL_ALARM.id)
    }

    @Test
    fun `the local alarm has a display name a person would recognise`() {
        assertTrue(DispatchTargets.LOCAL_ALARM.displayName.isNotBlank())
        assertEquals(DispatchTargets.LOCAL_ALARM.displayName.lowercase(), DispatchTargets.LOCAL_ALARM.displayName)
    }
}
