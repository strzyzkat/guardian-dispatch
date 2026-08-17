package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.IncidentSnapshot
import com.checkyoursenior.contract.VitalsSnapshot
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.WallClock
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.nanoseconds

internal class RecordingChannelDispatcher(
    private val script: MutableList<DispatchOutcome> = mutableListOf(),
    private val default: DispatchOutcome = DispatchOutcome.Delivered("sent", DispatchReason.SENT),
) : ChannelDispatcher {
    val sent: MutableList<Pair<String, String>> = mutableListOf()

    val kinds: MutableList<AlertKind> = mutableListOf()

    var throws: RuntimeException? = null

    var neverAnswers: Boolean = false

    val targetIds: List<String> get() = sent.map { it.second }

    fun willAnswer(vararg outcomes: DispatchOutcome) {
        script += outcomes
    }

    override suspend fun send(
        incident: IncidentSnapshot,
        target: DispatchTarget,
        kind: AlertKind,
    ): DispatchOutcome {
        sent += incident.incidentId to target.id
        kinds += kind
        throws?.let { throw it }
        if (neverAnswers) awaitCancellation()
        return if (script.isEmpty()) default else script.removeAt(0)
    }
}

internal class RecordingDispatchDelay(private val clock: VirtualClock? = null) : DispatchDelay {
    val waitsNanos: MutableList<Long> = mutableListOf()

    var onWait: (() -> Unit)? = null

    var suspendsOnVirtualTime: Boolean = false

    override suspend fun waitNanos(nanos: Long) {
        onWait?.invoke()
        waitsNanos += nanos
        clock?.advanceBy(nanos)
        if (suspendsOnVirtualTime) delay(nanos.nanoseconds)
    }
}

internal class RecordingSmsSender(
    var availability: SmsAvailability = SmsAvailability.AVAILABLE,
    var result: SmsSendResult = SmsSendResult.Sent(segmentCount = 1),
) : SmsSender {
    val sent: MutableList<Pair<String, String>> = mutableListOf()

    override fun availability(): SmsAvailability = availability

    override suspend fun send(address: String, message: String): SmsSendResult {
        sent += address to message
        return result
    }
}

internal class RecordingAlertNotifier(
    var result: AlertNotifyResult = AlertNotifyResult.Posted,
) : AlertNotifier {
    val posted: MutableList<Pair<String, String>> = mutableListOf()

    override fun notifyToSend(target: DispatchTarget, message: String): AlertNotifyResult {
        posted += target.id to message
        return result
    }
}

internal class StubAlertMessages(private val text: String = "ALERT") : AlertMessageFactory {
    val asked: MutableList<String> = mutableListOf()

    val kinds: MutableList<AlertKind> = mutableListOf()

    override fun messageFor(incident: IncidentSnapshot, target: DispatchTarget, kind: AlertKind): String {
        asked += target.id
        kinds += kind
        return "$text($kind) for ${target.displayName}"
    }
}

internal class FixedWallClock(var millis: Long = FIRST_MILLIS) : WallClock {
    override fun nowMillis(): Long = millis

    companion object {
        const val FIRST_MILLIS: Long = 1_753_700_000_123L
    }
}

internal fun target(
    id: String,
    channel: DispatchChannel = DispatchChannel.SMS,
    priority: Int = 0,
    displayName: String = id,
    address: String = "+15550100",
): DispatchTarget = DispatchTarget(
    id = id,
    displayName = displayName,
    channel = channel,
    address = address,
    priority = priority,
)

internal fun incident(
    incidentId: String = "incident-1",
    batteryPercent: Int = 61,
    impactEpochMillis: Long = FixedWallClock.FIRST_MILLIS,
): IncidentSnapshot = IncidentSnapshot(
    incidentId = incidentId,
    verdict = confirmedFall(),
    impactEpochMillis = impactEpochMillis,
    location = null,
    vitals = VitalsSnapshot(),
    batteryPercent = batteryPercent,
    deviceProfileId = "test-device",
)

private fun confirmedFall(): FallVerdict = FallVerdict(
    isFall = true,
    features = unmeasurableFeatures(),
    suppressionReason = null,
    impactTimestampNanos = 0L,
    decidedAtNanos = 0L,
    explanation = "test verdict",
)

@Suppress("LongMethod")
private fun unmeasurableFeatures(): FeatureVector = FeatureVector(
    freefallMinG = Float.NaN,
    freefallDurationNanos = -1L,
    freefallDepthRatio = Float.NaN,
    impactPeakG = Float.NaN,
    impactDelayNanos = -1L,
    impactPulseWidthNanos = -1L,
    impactJerk = Float.NaN,
    saturatedSampleCount = -1,
    impactEnergy = Float.NaN,
    reboundPeakCount = -1,
    highFrequencyRatio = Float.NaN,
    peakAngularRateRadS = Float.NaN,
    rotationAxisWanderDeg = Float.NaN,
    totalRotationDeg = Float.NaN,
    postureChangeDeg = Float.NaN,
    pressureDeltaHpa = Float.NaN,
    altitudeDropM = Float.NaN,
    pressureRateHpaPerS = Float.NaN,
    preFallGaitDetected = false,
    preFallStepCount = -1,
    postImpactActivityG = Float.NaN,
    immobilityRatio = Float.NaN,
    respirationBandEnergy = Float.NaN,
    fallConfidence = Float.NaN,
    dropConfidence = Float.NaN,
)
