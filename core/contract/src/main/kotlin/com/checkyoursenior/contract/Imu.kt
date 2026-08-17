package com.checkyoursenior.contract

const val CONTRACT_VERSION: String = "1.0.0"

const val GRAVITY: Float = 9.80665f

const val HPA_PER_METRE: Float = 0.1199f

enum class SensorChannel(val code: String, val dimensions: Int, val unit: String) {
    ACCELEROMETER("acc", 3, "m/s^2"),

    GYROSCOPE("gyr", 3, "rad/s"),

    PRESSURE("bar", 1, "hPa"),

    LINEAR_ACCELERATION("lin", 3, "m/s^2"),

    GRAVITY_VECTOR("grv", 3, "m/s^2"),

    STEP_DETECTOR("stp", 1, "count"),

    SIGNIFICANT_MOTION("sig", 1, "trigger");

    companion object {
        fun fromCode(code: String): SensorChannel =
            entries.firstOrNull { it.code == code }
                ?: throw IllegalArgumentException("Unknown sensor channel code: '$code'")
    }
}

enum class SensorAccuracy(val androidValue: Int) {
    NO_CONTACT(-1),
    UNRELIABLE(0),
    LOW(1),
    MEDIUM(2),
    HIGH(3);

    companion object {
        fun fromAndroid(value: Int): SensorAccuracy =
            entries.firstOrNull { it.androidValue == value } ?: UNRELIABLE
    }
}

data class ImuSample(
    val timestampNanos: Long,
    val channel: SensorChannel,
    val v0: Float,
    val v1: Float = 0f,
    val v2: Float = 0f,
    val accuracy: SensorAccuracy = SensorAccuracy.HIGH,
) {
    val magnitude: Float
        get() = kotlin.math.sqrt(v0 * v0 + v1 * v1 + v2 * v2)

    val magnitudeG: Float
        get() = magnitude / GRAVITY
}

data class SensorSpec(
    val channel: SensorChannel,
    val maxRange: Float,
    val resolution: Float,
    val maxRateHz: Float,
    val fifoMaxEventCount: Int = 0,
    val noiseSigma: Float = 0f,
    val isWakeUpSensor: Boolean = false,
)

data class DeviceSensorProfile(
    val id: String,
    val sensors: List<SensorSpec>,
) {
    fun spec(channel: SensorChannel): SensorSpec? = sensors.firstOrNull { it.channel == channel }
    fun has(channel: SensorChannel): Boolean = spec(channel) != null

    companion object {
        val CONSERVATIVE_DEFAULT = DeviceSensorProfile(
            id = "conservative-default",
            sensors = listOf(
                SensorSpec(SensorChannel.ACCELEROMETER, 156.9f, 0.0048f, 200f, 300, 0.03f),
                SensorSpec(SensorChannel.GYROSCOPE, 34.9f, 0.001f, 200f, 300, 0.008f),
                SensorSpec(SensorChannel.PRESSURE, 1100f, 0.01f, 10f, 0, 0.02f),
            ),
        )
    }
}
