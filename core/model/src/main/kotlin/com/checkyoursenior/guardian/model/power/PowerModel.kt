package com.checkyoursenior.guardian.model.power

import com.checkyoursenior.contract.SamplingTier
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PowerModel(
    val batteryCapacityMah: Double,
    val steadyStateBudgetPercentPerHour: Double,
    val armedBurstBudgetPercentPerDay: Double,
    val tierCurrentMa: Map<String, Double>,
    val vigilantUnbatchedCurrentMa: Double,
) {
    init {
        require(batteryCapacityMah > 0) { "batteryCapacityMah must be positive" }
        require(steadyStateBudgetPercentPerHour > 0) { "steadyStateBudgetPercentPerHour must be positive" }
        require(armedBurstBudgetPercentPerDay > 0) { "armedBurstBudgetPercentPerDay must be positive" }
        require(tierCurrentMa.isNotEmpty()) { "a power model that prices no tier can gate nothing" }
        require(tierCurrentMa.values.all { it >= 0 }) { "a tier cannot draw a negative current" }
        require(vigilantUnbatchedCurrentMa >= 0) { "a tier cannot draw a negative current" }
    }

    fun currentMaFor(tier: SamplingTier): Double = requireNotNull(tierCurrentMa[tier.name]) {
        "power model prices no current for $tier; config/power-model.json is incomplete"
    }

    fun estimate(histogram: TierHistogram): PowerEstimate {
        val total = histogram.totalNanos
        require(total > 0) {
            "cannot estimate power from an empty tier histogram; nothing was ever recorded"
        }
        val attributed = SamplingTier.entries.sumOf { histogram.nanosIn(it) }
        require(attributed == total) {
            "the histogram holds ${total - attributed} ns in a tier this build cannot name; " +
                "pricing the rest would under-report the mean"
        }
        val meanCurrentMa = SamplingTier.entries.sumOf { currentMaFor(it) * histogram.fractionIn(it) }
        return PowerEstimate(
            meanCurrentMa = meanCurrentMa,
            percentPerHour = meanCurrentMa.asPercentOfBatteryPerHour(),
            budgetPercentPerHour = steadyStateBudgetPercentPerHour,
        )
    }

    fun armedBurstPercentPerDay(histogram: TierHistogram): Double {
        val marginalMa = currentMaFor(SamplingTier.ARMED) - currentMaFor(SamplingTier.VIGILANT)
        if (marginalMa <= 0) return 0.0
        val meanMarginalMa = marginalMa * histogram.fractionIn(SamplingTier.ARMED)
        return meanMarginalMa.asPercentOfBatteryPerHour() * HOURS_PER_DAY
    }

    fun withoutBatching(): PowerModel =
        copy(tierCurrentMa = tierCurrentMa + (SamplingTier.VIGILANT.name to vigilantUnbatchedCurrentMa))

    private fun Double.asPercentOfBatteryPerHour(): Double = this / batteryCapacityMah * PERCENT

    companion object {
        private const val PERCENT = 100.0
        private const val HOURS_PER_DAY = 24.0

        private val JSON = Json { ignoreUnknownKeys = true }

        fun fromJson(json: String): PowerModel = JSON.decodeFromString(serializer(), json)
    }
}

data class PowerEstimate(
    val meanCurrentMa: Double,
    val percentPerHour: Double,
    val budgetPercentPerHour: Double,
) {
    val withinBudget: Boolean get() = percentPerHour <= budgetPercentPerHour
}
