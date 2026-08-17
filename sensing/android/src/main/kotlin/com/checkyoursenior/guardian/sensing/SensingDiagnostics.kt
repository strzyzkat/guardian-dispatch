package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel

data class SensingDiagnostics(
    val tier: SamplingTier,
    val batchingEnabled: Boolean,
    val achievedRateHz: Map<SensorChannel, Float>,
    val samplesDelivered: Long,
    val batchDeliveries: Long,
    val minBatchSize: Int,
    val maxBatchSize: Int,
    val meanBatchSize: Float,
    val outOfOrderCount: Long,
    val clockResyncCount: Long,
    val clockOffsetNanos: Long,
    val clockEstablished: Boolean,
    val lastEscalationLatencyNanos: Long,
    val p95EscalationLatencyNanos: Long,
    val escalationsObserved: Long,
    val escalationsNotObserved: Long,
)
