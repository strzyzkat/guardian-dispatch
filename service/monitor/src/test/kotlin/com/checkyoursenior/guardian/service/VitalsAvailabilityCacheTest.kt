package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.data.health.VitalsAvailability
import com.checkyoursenior.guardian.data.health.VitalsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VitalsAvailabilityCacheTest {
    private var answer: VitalsAvailability = VitalsAvailability.AVAILABLE
    private var asked = 0

    private val repository = object : VitalsRepository {
        override suspend fun availability(): VitalsAvailability {
            asked++
            return answer
        }

        override suspend fun read(impactEpochMillis: Long): VitalsSnapshot =
            error("this cache never reads vitals, only their availability")
    }

    private val cache = VitalsAvailabilityCache(repository)

    @Test
    fun `before the first refresh the cache says nothing rather than guessing`() {
        assertNull(cache.availability)
        assertEquals("the cache must not ask on construction", 0, asked)
    }

    @Test
    fun `a refresh records what Health Connect answered`() = runBlocking {
        answer = VitalsAvailability.NOT_INSTALLED

        cache.refresh()

        assertEquals(VitalsAvailability.NOT_INSTALLED, cache.availability)
    }

    @Test
    fun `a later refresh replaces the earlier answer`() = runBlocking {
        answer = VitalsAvailability.NOT_INSTALLED
        cache.refresh()

        answer = VitalsAvailability.AVAILABLE
        cache.refresh()

        assertEquals(VitalsAvailability.AVAILABLE, cache.availability)
    }
}
