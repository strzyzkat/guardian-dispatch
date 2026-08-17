package com.checkyoursenior.guardian.feature.diagnostics

import androidx.annotation.StringRes
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.guardian.service.PowerSnapshot
import java.util.Locale

internal const val NOT_MEASURED: String = "—"

internal fun hz(value: Float): String =
    if (!value.isFinite()) NOT_MEASURED else String.format(Locale.getDefault(), "%.0f Hz", value)

internal fun ratio(value: Float): String =
    if (!value.isFinite()) NOT_MEASURED else String.format(Locale.getDefault(), "%.2f", value)

internal fun percent(value: Double): String =
    if (!value.isFinite()) NOT_MEASURED else String.format(Locale.getDefault(), "%.2f %%/h", value)

internal fun count(value: Long?): String =
    if (value == null) NOT_MEASURED else String.format(Locale.getDefault(), "%,d", value)

internal fun hours(nanos: Long): String =
    String.format(Locale.getDefault(), "%.1f h", nanos / NANOS_PER_HOUR)

internal fun batchSizes(power: PowerSnapshot): String {
    val min = power.minBatchSize ?: return NOT_MEASURED
    val mean = power.meanBatchSize ?: return NOT_MEASURED
    val max = power.maxBatchSize ?: return NOT_MEASURED
    return String.format(Locale.getDefault(), "%d / %.1f / %d", min, mean, max)
}

internal fun millis(nanos: Long): String =
    if (nanos < 0) NOT_MEASURED else String.format(Locale.getDefault(), "%,d ms", nanos / NANOS_PER_MILLI)

internal fun signedMillis(nanos: Long?): String {
    if (nanos == null) return NOT_MEASURED
    val sign = if (nanos < 0) "-" else "+"
    val magnitude = kotlin.math.abs(nanos / NANOS_PER_MILLI)
    return String.format(Locale.getDefault(), "$sign%,d ms", magnitude)
}

@StringRes
internal fun labelFor(channel: SensorChannel): Int = when (channel) {
    SensorChannel.ACCELEROMETER -> R.string.diagnostics_channel_accelerometer
    SensorChannel.GYROSCOPE -> R.string.diagnostics_channel_gyroscope
    SensorChannel.PRESSURE -> R.string.diagnostics_channel_pressure
    SensorChannel.LINEAR_ACCELERATION -> R.string.diagnostics_channel_linear_acceleration
    SensorChannel.GRAVITY_VECTOR -> R.string.diagnostics_channel_gravity
    SensorChannel.STEP_DETECTOR -> R.string.diagnostics_channel_step_detector
    SensorChannel.SIGNIFICANT_MOTION -> R.string.diagnostics_channel_significant_motion
}

@StringRes
internal fun labelFor(tier: SamplingTier): Int = when (tier) {
    SamplingTier.DORMANT -> R.string.diagnostics_tier_dormant
    SamplingTier.VIGILANT -> R.string.diagnostics_tier_vigilant
    SamplingTier.ARMED -> R.string.diagnostics_tier_armed
}

private const val NANOS_PER_HOUR = 3_600_000_000_000.0
private const val NANOS_PER_MILLI = 1_000_000L
