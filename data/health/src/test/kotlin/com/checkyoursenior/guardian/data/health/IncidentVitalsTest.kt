package com.checkyoursenior.guardian.data.health

import com.checkyoursenior.contract.VitalsSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IncidentVitalsTest {
    private val repository = FakeVitalsRepository()
    private val scope = TestScope(StandardTestDispatcher())
    private val subject = IncidentVitals(repository, scope)

    private val measured = VitalsSnapshot(
        heartRateBpmBefore = 71,
        heartRateBpmAfter = 126,
        stepsInPriorHour = 4_120L,
        available = true,
    )

    @Test
    fun `before any incident there is a snapshot and it says nothing was read`() {
        assertSame(IncidentVitals.NOT_READ, subject.snapshot)
        assertFalse(subject.snapshot.available)
    }

    @Test
    fun `the read is asked for at the impact instant, on the wall clock`() {
        subject.start(IMPACT)
        scope.runCurrent()

        assertEquals(listOf(IMPACT), repository.readsAt)
    }

    @Test
    fun `the answer is published once it arrives`() {
        repository.snapshot = measured

        subject.start(IMPACT)
        scope.runCurrent()

        assertEquals(126, subject.snapshot.heartRateBpmAfter)
        assertEquals(4_120L, subject.snapshot.stepsInPriorHour)
    }

    @Test
    fun `starting the read does no work on the calling thread`() {
        subject.start(IMPACT)

        assertTrue("the read ran inline", repository.readsAt.isEmpty())
    }

    @Test
    fun `a dispatch that lands before the provider answers gets an answer anyway`() {
        repository.suspendsUntil = CompletableDeferred()

        subject.start(IMPACT)
        scope.runCurrent()

        assertSame(IncidentVitals.NOT_READ, subject.snapshot)
        assertTrue(
            "the reason must say we did not wait: ${subject.snapshot.unavailableReason}",
            subject.snapshot.unavailableReason.orEmpty().contains("had not finished"),
        )
    }

    @Test
    fun `an unavailable provider is a snapshot like any other`() {
        repository.availability = VitalsAvailability.NOT_INSTALLED

        subject.start(IMPACT)
        scope.runCurrent()

        assertFalse(subject.snapshot.available)
        assertEquals(HealthConnectVitalsRepository.NOT_INSTALLED, subject.snapshot.unavailableReason)
    }

    @Test
    fun `a second incident clears the first one's vitals immediately`() {
        repository.snapshot = measured
        subject.start(IMPACT)
        scope.runCurrent()

        subject.start(IMPACT + 60_000L)

        assertSame(
            "the previous fall's pulse must not be attached to this one",
            IncidentVitals.NOT_READ,
            subject.snapshot,
        )
    }

    @Test
    fun `a late answer about the previous incident never overwrites the current one`() {
        val held = CompletableDeferred<Unit>()
        repository.suspendsUntil = held
        repository.snapshot = measured
        subject.start(IMPACT)
        scope.runCurrent()

        repository.suspendsUntil = null
        repository.snapshot = VitalsSnapshot(heartRateBpmAfter = 55, available = true)
        subject.start(IMPACT + 60_000L)
        scope.runCurrent()

        held.complete(Unit)
        scope.runCurrent()

        assertEquals(55, subject.snapshot.heartRateBpmAfter)
    }

    private companion object {
        const val IMPACT = 1_753_705_920_000L
    }
}
