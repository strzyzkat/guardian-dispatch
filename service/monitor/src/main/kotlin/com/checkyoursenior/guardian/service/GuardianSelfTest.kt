package com.checkyoursenior.guardian.service

import android.util.Log
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.dispatch.AlertKind
import com.checkyoursenior.guardian.emergency.dispatch.AlertMessageFactory
import com.checkyoursenior.guardian.emergency.dispatch.ContactBook
import com.checkyoursenior.guardian.emergency.dispatch.IncidentSnapshotSource
import com.checkyoursenior.guardian.emergency.dispatch.SelfTestIncidents
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import com.checkyoursenior.guardian.model.selftest.SelfTest
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.model.selftest.SelfTestOutcome
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

class GuardianSelfTest(
    private val countdown: CountdownSession,
    private val collectors: IncidentCollectors,
    private val watch: CountdownWatch,
    private val snapshots: IncidentSnapshotSource,
    private val contacts: ContactBook,
    private val messages: AlertMessageFactory,
    private val monitor: StateFlow<MonitorUiState>,
    private val setup: SetupStore,
    private val wallClock: WallClock,
    private val seeds: () -> String,
) : SelfTest {
    override suspend fun run(): SelfTestOutcome {
        blockedBy()?.let { return SelfTestOutcome.Unavailable(it) }

        val incidentId = SelfTestIncidents.idFor(seeds())
        watch.watch(incidentId)
        collectors.arm(incidentId, SIMULATED_FALL)
        countdown.start(incidentId)

        if (!watch.awaitStarted(incidentId)) {
            return SelfTestOutcome.Unavailable(SelfTestBlocker.INCIDENT_IN_PROGRESS)
        }

        val preview = preview(incidentId)

        watch.awaitResolved(incidentId)

        if (preview is SelfTestOutcome.Completed) {
            return preview.copy(
                checkTimeSaved = setup.setLastSelfTestAtEpochMillis(wallClock.nowMillis()),
            )
        }

        return preview
    }

    private fun blockedBy(): SelfTestBlocker? = when {
        countdown.state.value.isLive -> SelfTestBlocker.INCIDENT_IN_PROGRESS
        monitor.value.detail == MonitorDetail.NO_ACCELEROMETER -> SelfTestBlocker.NO_SENSORS
        monitor.value.status != MonitorStatus.MONITORING &&
            monitor.value.status != MonitorStatus.DEGRADED -> SelfTestBlocker.NOT_MONITORING

        else -> null
    }

    private suspend fun preview(incidentId: String): SelfTestOutcome {
        val snapshot = snapshots.snapshotFor(incidentId) ?: return SelfTestOutcome.Unavailable(
            SelfTestBlocker.NOT_MONITORING,
        )
        val stored = runCatching { withTimeoutOrNull(CONTACT_READ_TIMEOUT_MILLIS) { contacts.targets() } }.getOrElse {
            if (it is CancellationException) throw it
            Log.w(TAG, "the contact book could not be read; the drill has nobody to address", it)
            null
        }
        val first = stored?.firstOrNull() ?: return SelfTestOutcome.Unavailable(
            if (stored == null) SelfTestBlocker.CONTACTS_UNREADABLE else SelfTestBlocker.NO_CONTACTS,
        )
        return SelfTestOutcome.Completed(messages.messageFor(snapshot, first, AlertKind.ALERT))
    }

    private companion object {
        const val TAG = "GuardianSelfTest"

        const val CONTACT_READ_TIMEOUT_MILLIS = ContactReadBound.MILLIS

        val SIMULATED_FALL = FallVerdict(
            isFall = true,
            features = FeatureVectors.unmeasurable(),
            suppressionReason = null,
            explanation = "a simulated fall, run by the self-test",
            decidedAtNanos = 0L,
            impactTimestampNanos = 0L,
        )
    }
}

internal object ContactReadBound {
    const val MILLIS = 5_000L
}
