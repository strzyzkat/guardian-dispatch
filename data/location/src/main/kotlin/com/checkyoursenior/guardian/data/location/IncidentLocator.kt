package com.checkyoursenior.guardian.data.location

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.GeoFix
import com.checkyoursenior.contract.Scheduler

data class LocationUpdate(
    val fix: GeoFix,
    val improvementMetres: Float?,
) {
    val isFollowUp: Boolean get() = improvementMetres != null
}

fun interface FixListener {
    fun onLocation(update: LocationUpdate)
}

class IncidentLocator(
    private val provider: LocationProvider,
    private val scheduler: Scheduler,
    private val config: LocationConfig = LocationConfig(),
) {
    private var generation: Long = 0L

    private var locating: Boolean = false

    private var incidentId: String? = null
    private var subscription: Cancellable? = null
    private var windowTask: Cancellable? = null
    private var publishedAccuracyMetres: Float? = null

    @Volatile
    var bestFix: GeoFix? = null
        private set

    val isLocating: Boolean get() = locating

    fun start(incidentId: String, listener: FixListener): Boolean {
        if (isLocating) return false

        val armed = ++generation
        this.incidentId = incidentId
        locating = true
        bestFix = null
        publishedAccuracyMetres = null

        when (provider.availability()) {
            LocationAvailability.PERMISSION_DENIED -> Unit

            LocationAvailability.LOCATION_DISABLED,
            LocationAvailability.NO_PROVIDER,
            -> askForCachedFix(armed, listener)

            LocationAvailability.AVAILABLE -> {
                askForCachedFix(armed, listener)
                subscription = provider.requestUpdates { fix ->
                    ifStillCurrent(armed) { offer(fix, listener) }
                }
            }
        }
        return true
    }

    private fun askForCachedFix(armed: Long, listener: FixListener) {
        provider.requestLastKnown { fix -> ifStillCurrent(armed) { fix?.let { offer(it, listener) } } }
    }

    @Suppress("ReturnCount")
    fun beginRefinementWindow(incidentId: String) {
        if (this.incidentId != incidentId || !locating) return
        if (windowTask != null) return
        val armed = generation
        windowTask = scheduler.scheduleAfter(config.refinementWindowNanos, TAG_WINDOW) {
            ifStillCurrent(armed) { stop() }
        }
    }

    @Suppress("ReturnCount")
    fun onLocationSent(incidentId: String, accuracyMetres: Float?) {
        if (this.incidentId != incidentId) return
        publishedAccuracyMetres = accuracyMetres ?: Float.POSITIVE_INFINITY
    }

    fun stop() {
        generation++
        subscription?.cancel()
        windowTask?.cancel()
        subscription = null
        windowTask = null
        locating = false
    }

    private fun offer(fix: GeoFix, listener: FixListener) {
        if (!isBetterThanBest(fix)) return
        bestFix = fix

        val published = publishedAccuracyMetres
        if (published == null) {
            publish(LocationUpdate(fix, improvementMetres = null), listener)
            return
        }
        val improvement = published - fix.accuracyMetres
        if (improvement > config.followUpImprovementMetres) {
            publish(LocationUpdate(fix, improvementMetres = improvement), listener)
        }
    }

    private fun isBetterThanBest(candidate: GeoFix): Boolean {
        val current = bestFix ?: return true
        if (current.isStale != candidate.isStale) return current.isStale
        return candidate.accuracyMetres < current.accuracyMetres
    }

    private fun publish(update: LocationUpdate, listener: FixListener) {
        publishedAccuracyMetres = update.fix.accuracyMetres
        listener.onLocation(update)
    }

    private inline fun ifStillCurrent(armed: Long, body: () -> Unit) {
        if (armed == generation) body()
    }

    private companion object {
        const val TAG_WINDOW = "location-refinement-window"
    }
}
