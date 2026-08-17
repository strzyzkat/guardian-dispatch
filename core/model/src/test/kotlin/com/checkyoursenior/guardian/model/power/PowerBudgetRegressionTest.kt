package com.checkyoursenior.guardian.model.power

import com.checkyoursenior.contract.SamplingTier
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PowerBudgetRegressionTest {
    private val model = loadEditableModel()

    private val steadyStateDay: TierHistogram = TierHistogram().apply {
        val armedNanos = ARMED_BURSTS_PER_DAY * ARMED_BURST_NANOS
        record(DAY, SamplingTier.ARMED, armedNanos)
        record(DAY, SamplingTier.VIGILANT, NANOS_PER_DAY - armedNanos)
    }

    @Test
    fun the_modelled_steady_state_is_within_two_percent_per_hour() {
        val estimate = model.estimate(steadyStateDay)

        println(
            "steady state (no DORMANT): %.2f mA -> %.3f %%/h against a %.1f %%/h budget"
                .format(estimate.meanCurrentMa, estimate.percentPerHour, estimate.budgetPercentPerHour),
        )
        assertTrue(
            estimate.withinBudget,
            (
                "modelled steady state is %.3f %%/h, over %.1f %%/h budget. " +
                    "Either the duty cycle in this test no longer matches what the app does, or " +
                    "config/power-model.json now describes a build that costs more than the " +
                    "requirement allows."
                ).format(estimate.percentPerHour, estimate.budgetPercentPerHour),
        )
    }

    @Test
    fun the_gate_has_teeth_because_the_same_day_without_batching_fails_it() {
        val estimate = model.withoutBatching().estimate(steadyStateDay)

        println(
            "the same day, unbatched: %.2f mA -> %.3f %%/h"
                .format(estimate.meanCurrentMa, estimate.percentPerHour),
        )
        assertTrue(
            !estimate.withinBudget,
            (
                "removing batching left the modelled steady state at %.3f %%/h, still inside " +
                    "the %.1f %%/h budget. unbatched 100 Hz is 8-15 %%/hour, so " +
                    "a model that shrugs this off cannot catch the one regression §7 exists for."
                ).format(estimate.percentPerHour, estimate.budgetPercentPerHour),
        )
    }

    @Test
    fun the_armed_bursts_stay_negligible_against_the_vigilant_baseline() {
        val percentPerDay = model.armedBurstPercentPerDay(steadyStateDay)

        println("ARMED bursts: %.4f %%/day above the VIGILANT baseline".format(percentPerDay))
        assertTrue(
            percentPerDay < model.armedBurstBudgetPercentPerDay,
            "20 bursts/day cost %.4f %%/day above baseline, over %.2f %%/day"
                .format(percentPerDay, model.armedBurstBudgetPercentPerDay),
        )
    }

    @Test
    fun a_night_on_the_nightstand_is_cheaper_than_a_day_that_never_gets_one() {
        val armedNanos = ARMED_BURSTS_PER_DAY * ARMED_BURST_NANOS
        val withNightstand = TierHistogram().apply {
            record(DAY, SamplingTier.ARMED, armedNanos)
            record(DAY, SamplingTier.DORMANT, EIGHT_HOURS_NANOS)
            record(DAY, SamplingTier.VIGILANT, NANOS_PER_DAY - armedNanos - EIGHT_HOURS_NANOS)
        }

        val dormant = model.estimate(withNightstand)
        val always = model.estimate(steadyStateDay)

        println(
            "8 h of DORMANT: %.2f mA -> %.3f %%/h (vs %.3f %%/h without)"
                .format(dormant.meanCurrentMa, dormant.percentPerHour, always.percentPerHour),
        )
        assertTrue(
            dormant.percentPerHour < always.percentPerHour,
            "DORMANT saves nothing in this model",
        )
    }

    @Test
    fun the_budgets_in_the_editable_file_are_the_documented_ones() {
        assertEquals(4_000.0, model.batteryCapacityMah, 1e-9, "'for a 4 000 mAh battery'")
        assertEquals(2.0, model.steadyStateBudgetPercentPerHour, 1e-9, "'≤ 2 %/hour'")
        assertEquals(
            0.05,
            model.armedBurstBudgetPercentPerDay,
            1e-9,
            "ARMED bursts 'negligible (< 0.05 %/day)'",
        )
    }

    @Test
    fun the_editable_file_prices_every_tier_the_contract_defines() {
        for (tier in SamplingTier.entries) {
            assertTrue(
                model.tierCurrentMa.containsKey(tier.name),
                "config/power-model.json prices no current for $tier",
            )
        }
    }

    private fun loadEditableModel(): PowerModel {
        val path = requireNotNull(System.getProperty(MODEL_PATH_PROPERTY)) {
            "$MODEL_PATH_PROPERTY is unset; core/model/build.gradle.kts sets it to config/power-model.json"
        }
        val file = File(path)
        require(file.isFile) { "editable current model is missing at $path" }
        return PowerModel.fromJson(file.readText())
    }

    private companion object {
        const val MODEL_PATH_PROPERTY = "guardian.powerModelPath"

        const val NANOS_PER_DAY = 86_400_000_000_000L
        const val EIGHT_HOURS_NANOS = 28_800_000_000_000L
        const val ARMED_BURST_NANOS = 3_000_000_000L
        const val ARMED_BURSTS_PER_DAY = 20L

        const val DAY = 20_000L
    }
}
