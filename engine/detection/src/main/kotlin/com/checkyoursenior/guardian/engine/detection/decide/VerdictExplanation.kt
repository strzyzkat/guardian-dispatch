package com.checkyoursenior.guardian.engine.detection.decide

import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.guardian.engine.detection.features.FeatureVectors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.round

internal object VerdictExplanation {
    fun render(tag: String, features: FeatureVector, achievedRateHz: Float): String {
        val out = StringBuilder(ESTIMATED_LENGTH)
        out.append(tag.padEnd(TAG_WIDTH)).append(' ')
        out.append("conf=").append(fixed(features.fallConfidence, HUNDREDTHS))
        out.append(" drop=").append(fixed(features.dropConfidence, HUNDREDTHS))

        out.append(" | ff ").append(fixed(features.freefallMinG, HUNDREDTHS, "g"))
        out.append('/').append(millis(features.freefallDurationNanos))

        out.append(" | imp ").append(fixed(features.impactPeakG, TENTHS, "g"))
        out.append(" w=").append(millis(features.impactPulseWidthNanos))
        out.append(" j=").append(scientific(features.impactJerk))
        out.append(" sat=").append(count(features.saturatedSampleCount))
        if (features.reboundPeakCount != 0) {
            out.append(" reb=").append(count(features.reboundPeakCount))
        }

        out.append(" | rot ").append(fixed(features.totalRotationDeg, WHOLE, DEGREES))
        out.append("/aw ").append(fixed(features.rotationAxisWanderDeg, WHOLE, DEGREES))
        out.append(" | post ").append(fixed(features.postureChangeDeg, WHOLE, DEGREES))
        out.append(" | drop ").append(fixed(features.altitudeDropM, HUNDREDTHS, "m"))
        out.append(" | imm ").append(fixed(features.immobilityRatio, HUNDREDTHS))
        out.append(" resp ").append(fixed(features.respirationBandEnergy, HUNDREDTHS))
        out.append(" | rate ").append(fixed(achievedRateHz, WHOLE, "Hz"))

        return out.toString()
    }

    private fun fixed(value: Float, decimals: Int, unit: String = ""): String =
        if (!value.isFinite()) NOT_MEASURED else String.format(Locale.ROOT, "%.${decimals}f", value) + unit

    private fun millis(nanos: Long): String =
        if (FeatureVectors.isUnmeasurable(nanos)) NOT_MEASURED else "${nanos / NANOS_PER_MILLI}ms"

    private fun count(value: Int): String =
        if (FeatureVectors.isUnmeasurable(value)) NOT_MEASURED else value.toString()

    private fun scientific(value: Float): String {
        if (!value.isFinite()) return NOT_MEASURED
        if (value == 0f) return "0.0e0"

        val magnitude = value.toDouble()
        var exponent = floor(log10(abs(magnitude))).toInt()
        var mantissa = magnitude / powerOfTen(exponent)
        mantissa = round(mantissa * DECIMAL_BASE) / DECIMAL_BASE
        if (abs(mantissa) >= DECIMAL_BASE) {
            mantissa /= DECIMAL_BASE
            exponent++
        }
        return String.format(Locale.ROOT, "%.1f", mantissa) + "e" + exponent
    }

    private fun powerOfTen(exponent: Int): Double {
        var result = 1.0
        repeat(abs(exponent)) { result *= DECIMAL_BASE }
        return if (exponent < 0) 1.0 / result else result
    }

    private const val NOT_MEASURED = "n/a"

    private const val TAG_WIDTH = 5

    private const val WHOLE = 0
    private const val TENTHS = 1
    private const val HUNDREDTHS = 2

    private const val DEGREES = "°"

    private const val DECIMAL_BASE = 10.0
    private const val NANOS_PER_MILLI = 1_000_000L

    private const val ESTIMATED_LENGTH = 192
}
