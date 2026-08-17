package com.checkyoursenior.guardian.emergency.vibration

import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.Refusal

class VibrationCountdownListener(
    private val player: VibrationPlayer,
    private val pattern: VibrationPattern = VibrationPattern.ALARM,
) : CountdownListener {
    override fun onStarted(incidentId: String, remainingNanos: Long) = player.start(pattern)

    override fun onTick(incidentId: String, remainingNanos: Long) = Unit

    override fun onCancelled(incidentId: String) = player.stop()

    override fun onExpired(incidentId: String) = Unit

    override fun onRetracted(incidentId: String) = player.stop()

    override fun onClosed(incidentId: String) = player.stop()

    override fun onRefused(refusal: Refusal) = Unit
}
