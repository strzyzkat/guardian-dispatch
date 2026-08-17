package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.contract.TimeSource
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.health.vitalsUnavailable
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.emergency.dispatch.IncidentSnapshotSource

interface DeviceProfileSource {
    val deviceProfileId: String
}

class GuardianIncidentSnapshots(
    private val locator: IncidentLocator,
    private val vitals: IncidentVitals,
    private val battery: BatteryLevelReader,
    private val deviceProfile: DeviceProfileSource,
    private val timeSource: TimeSource,
    private val wallClock: WallClock,
) : IncidentSnapshotSource {
    private data class Live(
        val incidentId: String,
        val verdict: FallVerdict,
        val impactEpochMillis: Long,
        val tracePath: String? = null,
    )

    @Volatile
    private var live: Live? = null

    fun onFallConfirmed(incidentId: String, verdict: FallVerdict): Long {
        val impactEpochMillis = impactEpochMillisFor(verdict)
        live = Live(incidentId, verdict, impactEpochMillis)
        return impactEpochMillis
    }

    fun onIncidentResumed(incidentId: String, verdict: FallVerdict, impactEpochMillis: Long) {
        live = Live(incidentId, verdict, impactEpochMillis)
    }

    fun attachTrace(incidentId: String, tracePath: String?) {
        val current = live ?: return
        if (current.incidentId != incidentId) return
        live = current.copy(tracePath = tracePath)
    }

    override suspend fun snapshotFor(incidentId: String): IncidentSnapshot? {
        val current = live?.takeIf { it.incidentId == incidentId } ?: return null
        return IncidentSnapshot(
            incidentId = current.incidentId,
            verdict = current.verdict,
            impactEpochMillis = current.impactEpochMillis,
            location = locator.bestFix,
            vitals = vitals.snapshot,
            batteryPercent = battery.capacityPercent,
            deviceProfileId = deviceProfile.deviceProfileId,
            tracePath = current.tracePath,
        )
    }

    fun refusedSnapshot(incidentId: String, verdict: FallVerdict): IncidentSnapshot = IncidentSnapshot(
        incidentId = incidentId,
        verdict = verdict,
        impactEpochMillis = impactEpochMillisFor(verdict),
        location = null,
        vitals = vitalsUnavailable(REFUSED_FALL_HAS_NO_VITALS),
        batteryPercent = battery.capacityPercent,
        deviceProfileId = deviceProfile.deviceProfileId,
        tracePath = null,
    )

    private fun impactEpochMillisFor(verdict: FallVerdict): Long {
        val now = wallClock.nowMillis()
        if (verdict.impactTimestampNanos < 0) return now
        val agoNanos = (timeSource.nowNanos() - verdict.impactTimestampNanos).coerceAtLeast(0L)
        return now - agoNanos / NANOS_PER_MILLI
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L

        const val REFUSED_FALL_HAS_NO_VITALS =
            "no countdown served this fall, so Health Connect was never read"
    }
}
