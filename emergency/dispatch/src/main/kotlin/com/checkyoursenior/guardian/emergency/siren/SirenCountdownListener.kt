package com.checkyoursenior.guardian.emergency.siren

import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.Refusal

class SirenCountdownListener(private val siren: Siren) : CountdownListener {
    override fun onStarted(incidentId: String, remainingNanos: Long) = siren.start()

    override fun onTick(incidentId: String, remainingNanos: Long) = Unit

    override fun onCancelled(incidentId: String) = siren.stop()

    override fun onExpired(incidentId: String) = Unit

    override fun onRetracted(incidentId: String) = siren.stop()

    override fun onClosed(incidentId: String) = siren.stop()

    override fun onRefused(refusal: Refusal) = Unit
}
