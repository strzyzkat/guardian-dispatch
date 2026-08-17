package com.checkyoursenior.contract

enum class SamplingTier {

    DORMANT,

    VIGILANT,

    ARMED,
}

data class SensorRequest(
    val tier: SamplingTier = SamplingTier.VIGILANT,

    val vigilantRateHz: Int = 100,

    val armedRateHz: Int = 0,

    val vigilantPressureRateHz: Int = 1,

    val armedPressureRateHz: Int = 5,

    val vigilantMaxReportLatencyNanos: Long = 1_000_000_000L,

    val armedHoldNanos: Long = 3_000_000_000L,
) {
    init {
        require(vigilantMaxReportLatencyNanos in 0..1_000_000_000L) {
            "vigilantMaxReportLatencyNanos must be within [0, 1s]"
        }
    }
}

interface SensorSourceListener {
    fun onSample(sample: ImuSample)

    fun onSampleBatch(
        channel: SensorChannel,
        timestampsNanos: LongArray,
        values: FloatArray,
        count: Int,
    ) {
        for (i in 0 until count) {
            onSample(
                ImuSample(
                    timestampNanos = timestampsNanos[i],
                    channel = channel,
                    v0 = values[i * 3],
                    v1 = values[i * 3 + 1],
                    v2 = values[i * 3 + 2],
                ),
            )
        }
    }

    fun onAccuracyChanged(channel: SensorChannel, accuracy: SensorAccuracy) {}

    fun onSourceError(error: SensorSourceError) {}
}

enum class SensorSourceError {
    SENSOR_UNAVAILABLE,
    PERMISSION_DENIED,
    RATE_NOT_ACHIEVABLE,
    STREAM_ENDED,
    UNKNOWN,
}

interface SensorSource {
    val profile: DeviceSensorProfile
    val currentTier: SamplingTier

    fun start(request: SensorRequest, listener: SensorSourceListener)

    fun requestTier(tier: SamplingTier)

    fun stop()
}
