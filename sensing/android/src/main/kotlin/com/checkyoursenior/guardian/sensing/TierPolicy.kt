package com.checkyoursenior.guardian.sensing

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import kotlin.math.roundToInt

data class ChannelRegistration(
    val channel: SensorChannel,
    val samplingPeriodUs: Int,
    val maxReportLatencyUs: Int,
)

object TierPolicy {
    const val DORMANT_PRESSURE_RATE_HZ: Float = 0.2f

    const val NO_FIFO_VIGILANT_RATE_HZ: Int = 50

    private const val MICROS_PER_SECOND = 1_000_000f
    private const val NANOS_PER_MICRO = 1_000L

    fun batchingAvailable(profile: DeviceSensorProfile): Boolean =
        (profile.spec(SensorChannel.ACCELEROMETER)?.fifoMaxEventCount ?: 0) > 0

    fun registrationsFor(
        tier: SamplingTier,
        request: SensorRequest,
        profile: DeviceSensorProfile,
    ): List<ChannelRegistration> = when (tier) {
        SamplingTier.DORMANT -> dormant(profile)
        SamplingTier.VIGILANT -> vigilant(request, profile)
        SamplingTier.ARMED -> armed(request, profile)
    }

    private fun dormant(profile: DeviceSensorProfile): List<ChannelRegistration> =
        listOfNotNull(
            registration(SensorChannel.PRESSURE, DORMANT_PRESSURE_RATE_HZ, latencyUs = 0, profile),
        )

    private fun vigilant(
        request: SensorRequest,
        profile: DeviceSensorProfile,
    ): List<ChannelRegistration> {
        val batched = batchingAvailable(profile)
        val accelRateHz =
            if (batched) request.vigilantRateHz.toFloat() else NO_FIFO_VIGILANT_RATE_HZ.toFloat()
        val latencyUs =
            if (batched) (request.vigilantMaxReportLatencyNanos / NANOS_PER_MICRO).toInt() else 0
        return listOfNotNull(
            registration(SensorChannel.ACCELEROMETER, accelRateHz, latencyUs, profile),
            registration(SensorChannel.PRESSURE, request.vigilantPressureRateHz.toFloat(), latencyUs, profile),
            registration(SensorChannel.STEP_DETECTOR, FASTEST, latencyUs, profile),
        )
    }

    private fun armed(
        request: SensorRequest,
        profile: DeviceSensorProfile,
    ): List<ChannelRegistration> {
        val rateHz = request.armedRateHz.toFloat()
        return listOfNotNull(
            registration(SensorChannel.ACCELEROMETER, rateHz, latencyUs = 0, profile),
            registration(SensorChannel.GYROSCOPE, rateHz, latencyUs = 0, profile),
            registration(SensorChannel.PRESSURE, request.armedPressureRateHz.toFloat(), latencyUs = 0, profile),
            registration(SensorChannel.STEP_DETECTOR, FASTEST, latencyUs = 0, profile),
        )
    }

    private fun registration(
        channel: SensorChannel,
        rateHz: Float,
        latencyUs: Int,
        profile: DeviceSensorProfile,
    ): ChannelRegistration? =
        if (!profile.has(channel)) {
            null
        } else {
            ChannelRegistration(channel, periodUs(rateHz), latencyUs)
        }

    private const val FASTEST = 0f

    private fun periodUs(rateHz: Float): Int =
        if (rateHz <= 0f) 0 else (MICROS_PER_SECOND / rateHz).roundToInt()
}
