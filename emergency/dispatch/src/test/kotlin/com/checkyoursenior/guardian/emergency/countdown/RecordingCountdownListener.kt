package com.checkyoursenior.guardian.emergency.countdown

internal class RecordingCountdownListener : CountdownListener {
    val log = mutableListOf<String>()
    val ticks = mutableListOf<Long>()

    val refusals = mutableListOf<Refusal>()
    var ticksAfterSkip = 0
        private set

    private var skipped = false

    override fun onStarted(incidentId: String, remainingNanos: Long) {
        log += "started:$incidentId@${remainingNanos / 1_000_000L}"
    }

    override fun onTick(incidentId: String, remainingNanos: Long) {
        log += "tick:$incidentId@$remainingNanos"
        ticks += remainingNanos
        if (skipped) ticksAfterSkip++
    }

    override fun onCancelled(incidentId: String) {
        log += "cancelled:$incidentId"
    }

    override fun onExpired(incidentId: String) {
        log += "expired:$incidentId"
        skipped = true
    }

    override fun onRetracted(incidentId: String) {
        log += "retracted:$incidentId"
    }

    override fun onClosed(incidentId: String) {
        log += "closed:$incidentId"
    }

    override fun onRefused(refusal: Refusal) {
        log += "refused:${refusal.incidentId}"
        refusals += refusal
    }

    fun count(event: String): Int = log.count { it.startsWith("$event:") }
}
