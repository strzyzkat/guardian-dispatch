package com.checkyoursenior.guardian.data.location

import android.location.Location
import com.checkyoursenior.contract.Cancellable

internal class RecordingFusedClient : FusedClient {
    var lastKnown: Location? = null

    val intervals: MutableList<Long> = mutableListOf()

    var cancelCount: Int = 0
        private set

    var updatesFailWith: SecurityException? = null

    var lastKnownFailWith: SecurityException? = null

    private var pendingLastKnown: ((Location?, Throwable?) -> Unit)? = null
    private var listener: ((Location) -> Unit)? = null

    val isSubscribed: Boolean get() = listener != null

    override fun requestLastKnown(onResult: (Location?, Throwable?) -> Unit) {
        lastKnownFailWith?.let { throw it }
        pendingLastKnown = onResult
    }

    override fun requestUpdates(intervalMillis: Long, onFix: (Location) -> Unit): Cancellable {
        updatesFailWith?.let { throw it }
        intervals += intervalMillis
        listener = onFix
        return Cancellable {
            cancelCount++
            listener = null
        }
    }

    fun answerLastKnown(location: Location? = lastKnown) {
        pendingLastKnown?.invoke(location, null)
        pendingLastKnown = null
    }

    fun failLastKnown(error: Throwable) {
        pendingLastKnown?.invoke(null, error)
        pendingLastKnown = null
    }

    fun emit(location: Location) {
        listener?.invoke(location)
    }
}
