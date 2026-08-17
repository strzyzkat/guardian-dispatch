package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot

fun interface ContactBook {
    suspend fun targets(): List<DispatchTarget>

    companion object {
        val EMPTY: ContactBook = ContactBook { emptyList() }
    }
}

object DispatchTargets {
    const val LOCAL_ALARM_ID: String = "local-alarm"

    val LOCAL_ALARM: DispatchTarget = DispatchTarget(
        id = LOCAL_ALARM_ID,
        displayName = "this phone",
        channel = DispatchChannel.LOCAL_ALARM,
        address = "",
    )
}

fun interface IncidentSnapshotSource {
    suspend fun snapshotFor(incidentId: String): IncidentSnapshot?
}

interface AlertWakeLock {
    fun hold(timeoutNanos: Long)

    fun release()

    object None : AlertWakeLock {
        override fun hold(timeoutNanos: Long) = Unit

        override fun release() = Unit
    }
}
