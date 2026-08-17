package com.checkyoursenior.guardian.emergency.dispatch

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DispatchPolicyTest {
    @Test
    fun `the defaults are the numbers the requirements state`() {
        val policy = DispatchPolicy()

        assertEquals("retry failed SMS twice", 2, policy.retries)
        assertEquals("three minutes per contact", 180_000_000_000L, policy.newIncidentCooldownNanos)
    }

    @Test
    fun `the backoff doubles`() {
        val policy = DispatchPolicy()

        assertEquals(2_000_000_000L, policy.backoffNanosFor(1))
        assertEquals(4_000_000_000L, policy.backoffNanosFor(2))
        assertEquals(8_000_000_000L, policy.backoffNanosFor(3))
    }

    @Test
    fun `a multiplier of one is a constant backoff`() {
        val policy = DispatchPolicy(backoffMultiplier = 1)

        assertEquals(policy.backoffNanosFor(1), policy.backoffNanosFor(3))
    }

    @Test
    fun `retries are counted from one`() {
        assertRefused { DispatchPolicy().backoffNanosFor(0) }
    }

    @Test
    fun `a policy that cannot be honoured is refused at construction`() {
        assertRefused { DispatchPolicy(retries = -1) }
        assertRefused { DispatchPolicy(firstBackoffNanos = 0) }
        assertRefused { DispatchPolicy(backoffMultiplier = 0) }
        assertRefused { DispatchPolicy(newIncidentCooldownNanos = 0) }
    }

    @Test
    fun `no retries at all is a policy, not an error`() {
        assertEquals(0, DispatchPolicy(retries = 0).retries)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `the production delay waits the nanoseconds it is given, not the milliseconds`() {
        runTest {
            val before = testScheduler.currentTime

            DispatchDelay.REAL.waitNanos(DispatchPolicy().backoffNanosFor(1))

            assertEquals(2_000L, testScheduler.currentTime - before)
        }
    }

    private fun assertRefused(build: () -> Any) {
        val thrown = runCatching(build).exceptionOrNull()
        assertTrue("expected the value to be refused, got $thrown", thrown is IllegalArgumentException)
    }

    @Test
    fun `the dispatch hold covers every backoff this policy can ask for, plus the sends`() {
        assertEquals(2_000_000_000L + 4_000_000_000L + 3 * 5_000_000_000L, DispatchPolicy().dispatchWakeNanos)
    }

    @Test
    fun `a policy with no retries still holds the processor for its one round`() {
        assertEquals(5_000_000_000L, DispatchPolicy(retries = 0).dispatchWakeNanos)
    }

    @Test
    fun `a hold with no time to work in is refused`() {
        val thrown = runCatching { DispatchPolicy(roundAllowanceNanos = 0L) }.exceptionOrNull()

        assertTrue("expected the policy refused, got $thrown", thrown is IllegalArgumentException)
    }
}
