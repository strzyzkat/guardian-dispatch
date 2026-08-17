package com.checkyoursenior.guardian.data.location

import com.checkyoursenior.contract.Cancellable
import com.checkyoursenior.contract.GeoFix

internal class FakeLocationProvider : LocationProvider {
    var availability: LocationAvailability = LocationAvailability.AVAILABLE

    var coarseOnly: Boolean = false

    var lastKnown: GeoFix? = null

    var deferLastKnown: Boolean = false

    val log: MutableList<String> = mutableListOf()

    private val pendingLastKnown = mutableListOf<(GeoFix?) -> Unit>()
    private val live = mutableListOf<(GeoFix) -> Unit>()
    private val cancelled = mutableListOf<(GeoFix) -> Unit>()

    val subscriptionCount: Int get() = live.size + cancelled.size

    val cancelCount: Int get() = cancelled.size

    val isSubscribed: Boolean get() = live.isNotEmpty()

    override fun availability(): LocationAvailability {
        log += "availability"
        return availability
    }

    override fun coarseOnly(): Boolean {
        log += "coarseOnly"
        return coarseOnly
    }

    override fun requestLastKnown(onResult: (GeoFix?) -> Unit) {
        log += "requestLastKnown"
        if (deferLastKnown) pendingLastKnown += onResult else onResult(lastKnown)
    }

    override fun requestUpdates(onFix: (GeoFix) -> Unit): Cancellable {
        log += "requestUpdates"
        live += onFix
        return Cancellable {
            log += "cancelUpdates"
            if (live.remove(onFix)) cancelled += onFix
        }
    }

    fun answerLastKnown(fix: GeoFix? = lastKnown) {
        pendingLastKnown.removeFirstOrNull()?.invoke(fix)
    }

    val pendingLastKnownCount: Int get() = pendingLastKnown.size

    fun emit(fix: GeoFix) {
        live.toList().forEach { it(fix) }
    }

    fun emitAfterCancel(fix: GeoFix) {
        cancelled.toList().forEach { it(fix) }
    }
}
