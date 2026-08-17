package com.checkyoursenior.guardian.data.location

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class IncidentLocatorTest {
    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)
    private val provider = FakeLocationProvider()
    private val published = mutableListOf<LocationUpdate>()

    private fun locator(config: LocationConfig = LocationConfig()) =
        IncidentLocator(provider, scheduler, config)

    private fun start(config: LocationConfig = LocationConfig()): IncidentLocator =
        locator(config).also { it.start(INCIDENT) { update -> published += update } }

    private fun fix(
        accuracyMetres: Float,
        isStale: Boolean = false,
        latitude: Double = 52.2297,
        longitude: Double = 21.0122,
    ) = GeoFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMetres = accuracyMetres,
        epochMillis = 1_700_000_000_000L,
        provider = "test",
        isStale = isStale,
    )

    @Test
    fun `the cached fix is published as soon as the incident starts`() {
        provider.lastKnown = fix(accuracyMetres = 1_800f, isStale = true)

        val locator = start()

        assertEquals(1, published.size)
        assertEquals(1_800f, published.single().fix.accuracyMetres, 0f)
        assertTrue(published.single().fix.isStale)
        assertEquals(1_800f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `the first publication is not a follow-up, because there is nothing to follow up`() {
        provider.lastKnown = fix(accuracyMetres = 1_800f, isStale = true)

        start()

        assertNull(published.single().improvementMetres)
        assertFalse(published.single().isFollowUp)
    }

    @Test
    fun `with no cached fix the first fresh one takes its place`() {
        provider.lastKnown = null

        start()
        assertTrue(published.isEmpty())

        provider.emit(fix(accuracyMetres = 40f))

        assertEquals(1, published.size)
        assertNull(published.single().improvementMetres)
    }

    @Test
    fun `an improvement of more than a hundred metres is published as a follow-up`() {
        provider.lastKnown = fix(accuracyMetres = 2_000f, isStale = true)
        val locator = start()

        provider.emit(fix(accuracyMetres = 12f))

        assertEquals(2, published.size)
        assertEquals(1_988f, published[1].improvementMetres!!, 0f)
        assertTrue(published[1].isFollowUp)
        assertEquals(12f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `an improvement of a hundred metres exactly is not enough - should be more than that`() {
        provider.lastKnown = fix(accuracyMetres = 400f, isStale = true)
        start()

        provider.emit(fix(accuracyMetres = 300f))

        assertEquals(1, published.size)
    }

    @Test
    fun `a small improvement updates the fix dispatch will attach without messaging anybody`() {
        provider.lastKnown = fix(accuracyMetres = 400f, isStale = true)
        val locator = start()

        provider.emit(fix(accuracyMetres = 380f))

        assertEquals(1, published.size)
        assertEquals(380f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `the threshold is measured against the fix contacts were sent, not against the best one`() {
        provider.lastKnown = fix(accuracyMetres = 2_000f, isStale = true)
        start()

        provider.emit(fix(accuracyMetres = 1_950f))
        provider.emit(fix(accuracyMetres = 1_930f))
        assertEquals(1, published.size)

        provider.emit(fix(accuracyMetres = 1_890f))

        assertEquals(2, published.size)
        assertEquals(110f, published[1].improvementMetres!!, 0f)
    }

    @Test
    fun `a worse fix is neither published nor kept`() {
        provider.lastKnown = fix(accuracyMetres = 40f, isStale = true)
        val locator = start()

        provider.emit(fix(accuracyMetres = 5_000f, isStale = true))

        assertEquals(1, published.size)
        assertEquals(40f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `a fresh fix replaces the cached one even when it is less accurate`() {
        provider.lastKnown = fix(accuracyMetres = 8f, isStale = true)
        val locator = start()

        provider.emit(fix(accuracyMetres = 1_500f))

        assertEquals(1_500f, locator.bestFix?.accuracyMetres)
        assertFalse(locator.bestFix!!.isStale)
        assertEquals(1, published.size)
    }

    @Test
    fun `a cached fix arriving late never displaces a fresh one`() {
        provider.deferLastKnown = true
        provider.lastKnown = fix(accuracyMetres = 8f, isStale = true)
        val locator = start()

        provider.emit(fix(accuracyMetres = 1_500f))
        provider.answerLastKnown()

        assertEquals(1_500f, locator.bestFix?.accuracyMetres)
        assertEquals(1, published.size)
    }

    @Test
    fun `nothing closes the search until the alert is due`() {
        start()

        clock.advanceBy(10L * 60L * NANOS_PER_SECOND)

        assertTrue("the minute ran while the person was still being counted down to", provider.isSubscribed)
        assertEquals(0, provider.cancelCount)
    }

    @Test
    fun `a fix arriving one second inside the window is still taken`() {
        val locator = start()
        locator.beginRefinementWindow(INCIDENT)
        clock.advanceBy(59L * NANOS_PER_SECOND)

        provider.emit(fix(accuracyMetres = 9f))

        assertEquals(1, published.size)
        assertTrue(provider.isSubscribed)
    }

    @Test
    fun `the platform is released sixty seconds after the alert`() {
        val locator = start()
        clock.advanceBy(30L * NANOS_PER_SECOND)
        locator.beginRefinementWindow(INCIDENT)

        clock.advanceBy(59L * NANOS_PER_SECOND)
        assertTrue("the minute is measured from the alert, not from the fall", provider.isSubscribed)

        clock.advanceBy(1L * NANOS_PER_SECOND)
        assertFalse(provider.isSubscribed)
        assertEquals(1, provider.cancelCount)
    }

    @Test
    fun `a fix delivered after the window closed changes nothing`() {
        provider.lastKnown = fix(accuracyMetres = 2_000f, isStale = true)
        val locator = start()
        locator.beginRefinementWindow(INCIDENT)
        clock.advanceBy(60L * NANOS_PER_SECOND)

        provider.emitAfterCancel(fix(accuracyMetres = 5f))

        assertEquals(1, published.size)
        assertEquals(2_000f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `the window is configurable and the scheduler is what enforces it`() {
        val locator = start(LocationConfig(refinementWindowNanos = 10L * NANOS_PER_SECOND))
        locator.beginRefinementWindow(INCIDENT)

        clock.advanceBy(9L * NANOS_PER_SECOND)
        assertTrue(provider.isSubscribed)

        clock.advanceBy(1L * NANOS_PER_SECOND)
        assertFalse(provider.isSubscribed)
    }

    @Test
    fun `arming the minute twice arms one timer, not two`() {
        val locator = start()
        locator.beginRefinementWindow(INCIDENT)
        assertEquals(1, scheduler.pendingCount)
        clock.advanceBy(30L * NANOS_PER_SECOND)

        locator.beginRefinementWindow(INCIDENT)

        assertEquals("a second arming armed a second timer", 1, scheduler.pendingCount)
        clock.advanceBy(30L * NANOS_PER_SECOND)
        assertFalse("the second arming moved the deadline out", provider.isSubscribed)
    }

    @Test
    fun `a closing task already in flight when the next incident starts does not end its search`() {
        val leaky = LeakyScheduler(clock)
        val locator = IncidentLocator(provider, leaky, LocationConfig())
        locator.start(INCIDENT) { }
        locator.beginRefinementWindow(INCIDENT)

        locator.stop()
        clock.advanceBy(1L * NANOS_PER_SECOND)
        locator.start("incident-2") { }
        locator.beginRefinementWindow("incident-2")

        clock.advanceBy(59L * NANOS_PER_SECOND)

        assertTrue("the previous incident's timer closed this one's search", provider.isSubscribed)
        clock.advanceBy(1L * NANOS_PER_SECOND)
        assertFalse("and this one's own minute still ends it", provider.isSubscribed)
    }

    @Test
    fun `an alert due for another incident does not open this one's minute`() {
        val locator = start()

        locator.beginRefinementWindow("incident-from-the-last-fall")
        clock.advanceBy(60L * NANOS_PER_SECOND)

        assertTrue(provider.isSubscribed)
    }

    @Test
    fun `the minute cannot be opened on an incident that is no longer being located`() {
        val locator = start()
        locator.stop()

        locator.beginRefinementWindow(INCIDENT)

        assertEquals("a settled incident armed a timer", 0, scheduler.pendingCount)
    }

    @Test
    fun `a denied permission asks the platform for nothing at all`() {
        provider.availability = LocationAvailability.PERMISSION_DENIED
        provider.lastKnown = fix(accuracyMetres = 30f, isStale = true)

        val locator = start()

        assertEquals(listOf("availability"), provider.log)
        assertNull(locator.bestFix)
        assertTrue(published.isEmpty())
    }

    @Test
    fun `location switched off still reads the cached fix but subscribes to nothing`() {
        provider.availability = LocationAvailability.LOCATION_DISABLED
        provider.lastKnown = fix(accuracyMetres = 900f, isStale = true)

        val locator = start()

        assertEquals(listOf("availability", "requestLastKnown"), provider.log)
        assertEquals(900f, locator.bestFix?.accuracyMetres)
        assertEquals(0, provider.subscriptionCount)
    }

    @Test
    fun `a device with no location hardware behaves the same way`() {
        provider.availability = LocationAvailability.NO_PROVIDER
        provider.lastKnown = null

        val locator = start()

        assertEquals(listOf("availability", "requestLastKnown"), provider.log)
        assertNull(locator.bestFix)
        assertEquals(0, provider.subscriptionCount)
    }

    @Test
    fun `a provider that never answers leaves dispatch with no fix and no wait`() {
        provider.deferLastKnown = true

        val locator = start()

        assertNull(locator.bestFix)
        assertTrue(published.isEmpty())
        assertTrue(locator.isLocating)
    }

    @Test
    fun `a second incident does not displace the one being located`() {
        val locator = locator()
        assertTrue(locator.start(INCIDENT) { published += it })

        assertFalse(locator.start(INCIDENT) { published += it })
        assertEquals(1, provider.subscriptionCount)
    }

    @Test
    fun `stopping releases the platform and disarms the window`() {
        val locator = start()

        locator.stop()

        assertFalse(provider.isSubscribed)
        assertFalse(locator.isLocating)
        assertEquals(0, scheduler.pendingCount)
    }

    @Test
    fun `the fix survives stopping, because dispatch reads it afterwards`() {
        provider.lastKnown = fix(accuracyMetres = 25f, isStale = true)
        val locator = start()

        locator.stop()

        assertEquals(25f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `the next incident starts from nothing`() {
        provider.lastKnown = fix(accuracyMetres = 25f, isStale = true)
        val locator = start()
        locator.stop()

        provider.lastKnown = null
        locator.start(INCIDENT) { published += it }

        assertNull(locator.bestFix)
    }

    @Test
    fun `the next incident's first fix is published however much worse it is`() {
        provider.lastKnown = fix(accuracyMetres = 9f, isStale = true)
        val locator = start()
        locator.stop()
        published.clear()

        provider.lastKnown = fix(accuracyMetres = 2_000f, isStale = true)
        locator.start(INCIDENT) { published += it }

        assertEquals(1, published.size)
        assertNull(published.single().improvementMetres)
        assertEquals(2_000f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `a cached fix answered after the incident settled is dropped`() {
        provider.deferLastKnown = true
        provider.lastKnown = fix(accuracyMetres = 25f, isStale = true)
        val locator = start()
        locator.stop()

        provider.answerLastKnown()

        assertNull(locator.bestFix)
        assertTrue(published.isEmpty())
    }

    @Test
    fun `a cached fix owed to a settled incident is not credited to the next one`() {
        provider.deferLastKnown = true
        provider.lastKnown = fix(accuracyMetres = 25f, isStale = true)
        val locator = start()
        locator.stop()
        locator.start(INCIDENT) { published += it }

        assertEquals(2, provider.pendingLastKnownCount)
        provider.answerLastKnown(fix(accuracyMetres = 25f, isStale = true))

        assertNull(locator.bestFix)
        assertTrue(published.isEmpty())

        provider.answerLastKnown(fix(accuracyMetres = 30f, isStale = true))
        assertEquals(30f, locator.bestFix?.accuracyMetres)
    }

    @Test
    fun `stopping something that was never started is not an error`() {
        val locator = locator()

        locator.stop()

        assertFalse(locator.isLocating)
    }

    @Test
    fun `the defaults are sixty seconds and hundred metres`() {
        val config = LocationConfig()

        assertEquals(60L * NANOS_PER_SECOND, config.refinementWindowNanos)
        assertEquals(100f, config.followUpImprovementMetres, 0f)
    }

    @Test
    fun `a config that could never publish a follow-up is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            LocationConfig(refinementWindowNanos = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LocationConfig(followUpImprovementMetres = -1f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            LocationConfig(updateIntervalNanos = 0L)
        }
    }

    @Test
    fun `the alert going out is what moves the follow-up baseline`() {
        val locator = start()
        provider.emit(fix(accuracyMetres = 400f))
        provider.emit(fix(accuracyMetres = 320f))
        assertEquals("the 80 m gain is not worth a message", 1, published.size)

        locator.onLocationSent(INCIDENT, locator.bestFix?.accuracyMetres)
        provider.emit(fix(accuracyMetres = 299f))

        assertEquals("21 m over what was sent is not hundred", 1, published.size)
    }

    @Test
    fun `a gain of more than a hundred metres over what was sent is a follow-up`() {
        val locator = start()
        provider.emit(fix(accuracyMetres = 400f))
        provider.emit(fix(accuracyMetres = 320f))
        locator.onLocationSent(INCIDENT, locator.bestFix?.accuracyMetres)

        provider.emit(fix(accuracyMetres = 180f))

        assertEquals(2, published.size)
        assertTrue(published.last().isFollowUp)
        assertEquals(140f, published.last().improvementMetres!!, 0f)
    }

    @Test
    fun `then an alert that carried no fix leaves an unbounded baseline`() {
        val locator = start()
        locator.onLocationSent(INCIDENT, null)

        provider.emit(fix(accuracyMetres = 1_500f))

        assertEquals(1, published.size)
        assertTrue(published.single().isFollowUp)
    }

    @Test
    fun `an alert-sent post about the previous incident cannot set this one's baseline`() {
        val locator = start()
        locator.stop()
        published.clear()

        locator.start("incident-2") { update -> published += update }
        locator.onLocationSent(INCIDENT, accuracyMetres = 12f)
        provider.emit(fix(accuracyMetres = 1_500f))

        assertEquals("the new incident's first fix was suppressed", 1, published.size)
        assertFalse(published.single().isFollowUp)
    }

    private class LeakyScheduler(private val clock: VirtualClock) : Scheduler {
        private val delegate = VirtualScheduler(clock)

        override fun scheduleAfter(delayNanos: Long, tag: String, task: () -> Unit): Cancellable {
            delegate.scheduleAfter(delayNanos, tag, task)
            return Cancellable { }
        }

        override fun schedulePeriodic(periodNanos: Long, tag: String, task: () -> Unit): Cancellable {
            delegate.schedulePeriodic(periodNanos, tag, task)
            return Cancellable { }
        }
    }

    @Test
    fun `bestFix is volatile, because the only reader is on another thread`() {
        val field = IncidentLocator::class.java.getDeclaredField("bestFix")

        assertTrue(
            "bestFix is read from Dispatchers.IO and written on the countdown's looper",
            Modifier.isVolatile(field.modifiers),
        )
    }

    private companion object {
        const val NANOS_PER_SECOND = 1_000_000_000L
        const val INCIDENT = "incident-1"
    }
}
