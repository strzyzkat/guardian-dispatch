package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.contract.Scheduler
import com.checkyoursenior.guardian.emergency.siren.Siren
import com.checkyoursenior.guardian.emergency.vibration.VibrationPattern
import com.checkyoursenior.guardian.emergency.vibration.VibrationPlayer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class LocalAlarmDispatcher(
    private val siren: Siren,
    private val vibration: VibrationPlayer,
    private val scheduler: Scheduler,
    private val pattern: VibrationPattern = VibrationPattern.ALARM,
) : ChannelDispatcher {
    override suspend fun send(
        incident: IncidentSnapshot,
        target: DispatchTarget,
        kind: AlertKind,
    ): DispatchOutcome = suspendCancellableCoroutine { continuation ->
        scheduler.scheduleAfter(0L, TAG_SOUND) {
            val alreadySounding = siren.isSounding
            siren.start()
            vibration.start(pattern)
            if (continuation.isActive) {
                continuation.resume(
                    if (alreadySounding) {
                        DispatchOutcome.Delivered(SOUNDING, DispatchReason.ALARM_ALREADY_SOUNDING)
                    } else {
                        DispatchOutcome.Delivered(STARTED_NOW, DispatchReason.ALARM_STARTED)
                    },
                )
            }
        }
    }

    companion object {
        const val SOUNDING: String = "the alarm on this phone was already sounding"

        const val STARTED_NOW: String = "the alarm on this phone was started now"

        private const val TAG_SOUND = "local-alarm-dispatch"
    }
}
