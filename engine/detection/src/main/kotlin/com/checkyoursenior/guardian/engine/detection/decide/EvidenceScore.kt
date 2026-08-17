package com.checkyoursenior.guardian.engine.detection.decide

data class EvidenceScore(
    val value: Float,
    val measuredWeight: Float,
    val nominalWeight: Float,
) {
    val coverage: Float get() = if (nominalWeight == 0f) Float.NaN else measuredWeight / nominalWeight

    val isMeasurable: Boolean get() = !value.isNaN()
}
