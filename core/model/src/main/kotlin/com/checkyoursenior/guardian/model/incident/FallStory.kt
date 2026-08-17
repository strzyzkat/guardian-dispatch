package com.checkyoursenior.guardian.model.incident

fun FeatureRecord.fallStory(): List<FallFact> = buildList {
    if (preFallGaitDetected) add(FallFact(FallFactKind.WALKING_BEFORE))

    if (freefallDurationNanos >= 0) {
        add(FallFact(FallFactKind.FELL_FREELY, freefallDurationNanos / NANOS_PER_SECOND))
    }
    if (altitudeDropM.isFinite()) add(FallFact(FallFactKind.FELL_A_DISTANCE, altitudeDropM))
    if (impactPeakG.isFinite()) add(FallFact(FallFactKind.LANDED_HARD, impactPeakG))
    if (postureChangeDeg.isFinite()) add(FallFact(FallFactKind.POSITION_CHANGED, postureChangeDeg))
    if (immobilityRatio.isFinite()) {
        add(FallFact(FallFactKind.STAYED_STILL, immobilityRatio * PERCENT))
    }

    if (dropConfidence.isFinite()) add(FallFact(FallFactKind.NOT_A_DROPPED_PHONE))
}

data class FallFact(val kind: FallFactKind, val value: Float? = null)

enum class FallFactKind(val decimals: Int?) {
    WALKING_BEFORE(null),
    FELL_FREELY(HUNDREDTHS),
    FELL_A_DISTANCE(HUNDREDTHS),
    LANDED_HARD(TENTHS),
    POSITION_CHANGED(WHOLE),
    STAYED_STILL(WHOLE),
    NOT_A_DROPPED_PHONE(null),
}

private const val WHOLE = 0
private const val TENTHS = 1
private const val HUNDREDTHS = 2

private const val NANOS_PER_SECOND = 1_000_000_000f
private const val PERCENT = 100f
