package com.checkyoursenior.guardian.service

import com.checkyoursenior.guardian.emergency.countdown.CountdownListener
import com.checkyoursenior.guardian.emergency.countdown.Refusal
import kotlinx.coroutines.CompletableDeferred

class CountdownWatch : CountdownListener {
    private class Watch(val incidentId: String) {
        val started = CompletableDeferred<Boolean>()

        val resolved = CompletableDeferred<Unit>()
    }

    @Volatile
    private var current: Watch? = null

    fun watch(incidentId: String) {
        current?.releaseAsNeverStarted()
        current = Watch(incidentId)
    }

    suspend fun awaitStarted(incidentId: String): Boolean =
        watchFor(incidentId)?.started?.await() ?: false

    suspend fun awaitResolved(incidentId: String) {
        watchFor(incidentId)?.resolved?.await()
    }

    override fun onStarted(incidentId: String, remainingNanos: Long) {
        watchFor(incidentId)?.started?.complete(true)
    }

    override fun onTick(incidentId: String, remainingNanos: Long) = Unit

    override fun onCancelled(incidentId: String) = resolve(incidentId)

    override fun onExpired(incidentId: String) = resolve(incidentId)

    override fun onRetracted(incidentId: String) = resolve(incidentId)

    override fun onClosed(incidentId: String) = resolve(incidentId)

    override fun onRefused(refusal: Refusal) {
        watchFor(refusal.incidentId)?.releaseAsNeverStarted()
    }

    private fun resolve(incidentId: String) {
        val watch = watchFor(incidentId) ?: return
        watch.started.complete(true)
        watch.resolved.complete(Unit)
    }

    private fun Watch.releaseAsNeverStarted() {
        started.complete(false)
        resolved.complete(Unit)
    }

    private fun watchFor(incidentId: String): Watch? = current?.takeIf { it.incidentId == incidentId }
}
