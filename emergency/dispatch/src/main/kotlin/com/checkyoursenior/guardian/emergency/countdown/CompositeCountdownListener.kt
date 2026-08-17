package com.checkyoursenior.guardian.emergency.countdown

import com.checkyoursenior.guardian.common.DiagnosedComponent

class CompositeCountdownListener(private val listeners: List<CountdownListener>) :
    CountdownListener, DiagnosedComponent {
    var lastFailure: RuntimeException? = null
        private set

    override val diagnosticName: String = "the countdown's own effects"

    override val diagnosticFailure: String?
        get() = lastFailure?.toString()

    override fun onStarted(incidentId: String, remainingNanos: Long) =
        each { it.onStarted(incidentId, remainingNanos) }

    override fun onTick(incidentId: String, remainingNanos: Long) =
        each { it.onTick(incidentId, remainingNanos) }

    override fun onCancelled(incidentId: String) = each { it.onCancelled(incidentId) }

    override fun onExpired(incidentId: String) = each { it.onExpired(incidentId) }

    override fun onRetracted(incidentId: String) = each { it.onRetracted(incidentId) }

    override fun onClosed(incidentId: String) = each { it.onClosed(incidentId) }

    override fun onRefused(refusal: Refusal) = each { it.onRefused(refusal) }

    @Suppress("TooGenericExceptionCaught")
    private inline fun each(deliver: (CountdownListener) -> Unit) {
        listeners.forEach { listener ->
            try {
                deliver(listener)
            } catch (e: RuntimeException) {
                lastFailure = e
            }
        }
    }

    companion object {
        fun of(vararg listeners: CountdownListener): CompositeCountdownListener =
            CompositeCountdownListener(listeners.toList())
    }
}
