package com.checkyoursenior.guardian.model.contacts

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import kotlin.test.Test
import kotlin.test.assertEquals

class ContactOrderTest {
    private val ala = saved("ala")
    private val basia = saved("basia")
    private val celina = saved("celina")
    private val list = listOf(ala, basia, celina)

    @Test
    fun `moving somebody down swaps them with the person below`() {
        assertEquals(listOf("basia", "ala", "celina"), list.movedBy(ala, 1))
    }

    @Test
    fun `moving somebody up swaps them with the person above`() {
        assertEquals(listOf("ala", "celina", "basia"), list.movedBy(celina, -1))
    }

    @Test
    fun `the order names everybody, not only the person who moved`() {
        assertEquals(list.size, list.movedBy(basia, -1).size)
    }

    @Test
    fun `moving the first contact up changes nothing`() {
        assertEquals(listOf("ala", "basia", "celina"), list.movedBy(ala, -1))
    }

    @Test
    fun `moving the last contact down changes nothing`() {
        assertEquals(listOf("ala", "basia", "celina"), list.movedBy(celina, 1))
    }

    @Test
    fun `a move past the end lands at the end`() {
        assertEquals(listOf("basia", "celina", "ala"), list.movedBy(ala, 5))
    }

    @Test
    fun `moving somebody who is no longer in the list leaves it untouched`() {
        assertEquals(listOf("ala", "basia", "celina"), list.movedBy(saved("dorota"), -1))
    }

    @Test
    fun `a contact is found by id, even when the rest of the row has changed`() {
        val restated = ala.copy(verifiedAtEpochMillis = 1_753_705_920_000L)

        assertEquals(listOf("basia", "ala", "celina"), list.movedBy(restated, 1))
    }

    @Test
    fun `an empty list has no order to change`() {
        assertEquals(emptyList(), emptyList<SavedContact>().movedBy(ala, 1))
    }

    private fun saved(id: String) = SavedContact(
        DispatchTarget(id, id.replaceFirstChar { it.uppercase() }, DispatchChannel.SMS, "+4811122233"),
    )
}
