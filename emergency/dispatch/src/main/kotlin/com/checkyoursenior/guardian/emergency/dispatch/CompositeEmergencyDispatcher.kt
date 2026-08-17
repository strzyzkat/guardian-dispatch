package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.common.DiagnosedComponent
import com.checkyoursenior.guardian.common.WallClock

class CompositeEmergencyDispatcher(
    private val channels: Map<DispatchChannel, ChannelDispatcher>,
    private val timeSource: TimeSource,
    private val wallClock: WallClock,
    private val fallback: ChannelDispatcher? = null,
    private val delay: DispatchDelay = DispatchDelay.REAL,
    private val policy: DispatchPolicy = DispatchPolicy(),
    private val recorder: DispatchRecorder = DispatchRecorder.None,
) : IncidentDispatcher, DiagnosedComponent {
    @Volatile
    var lastFailure: RuntimeException? = null
        private set

    override val diagnosticName: String = "sending to your contacts"

    override val diagnosticFailure: String?
        get() = lastFailure?.toString()

    override suspend fun send(
        incident: IncidentSnapshot,
        targets: List<DispatchTarget>,
        kind: AlertKind,
    ): List<RecordedDispatch> = TODO()

    companion object {
        const val REFUSED_PHONE_CALL: String =
            "Guardian never places a call automatically."
    }
}