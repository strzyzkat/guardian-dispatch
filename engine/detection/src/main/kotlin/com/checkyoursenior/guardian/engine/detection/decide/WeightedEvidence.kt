package com.checkyoursenior.guardian.engine.detection.decide

internal class WeightedEvidence {
    private var weighted = 0.0
    private var measured = 0.0
    private var nominal = 0.0

    fun term(weight: Float, indicator: Float, weightScale: Float = 1f) {
        nominal += weight
        if (indicator.isNaN()) return
        val effective = weight.toDouble() * weightScale
        measured += effective
        weighted += effective * indicator
    }

    fun score(): EvidenceScore = EvidenceScore(
        value = if (measured == 0.0) Float.NaN else (weighted / measured).toFloat(),
        measuredWeight = measured.toFloat(),
        nominalWeight = nominal.toFloat(),
    )
}
