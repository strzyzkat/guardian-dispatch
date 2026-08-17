package com.checkyoursenior.guardian.model.power

import com.checkyoursenior.contract.SamplingTier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PowerModelTest {
    private val model = PowerModel(
        batteryCapacityMah = 1000.0,
        steadyStateBudgetPercentPerHour = 2.0,
        armedBurstBudgetPercentPerDay = 0.05,
        tierCurrentMa = mapOf("DORMANT" to 1.0, "VIGILANT" to 10.0, "ARMED" to 100.0),
        vigilantUnbatchedCurrentMa = 200.0,
    )

    private val hour = 3_600_000_000_000L

    @Test
    fun a_single_tier_estimate_is_that_tier_s_current() {
        val histogram = TierHistogram().apply { record(DAY, SamplingTier.VIGILANT, hour) }

        val estimate = model.estimate(histogram)

        assertEquals(10.0, estimate.meanCurrentMa, 1e-9)
        assertEquals(1.0, estimate.percentPerHour, 1e-9)
        assertTrue(estimate.withinBudget)
    }

    @Test
    fun the_estimate_is_the_time_weighted_mean_and_not_the_worst_tier() {
        val histogram = TierHistogram().apply {
            record(DAY, SamplingTier.VIGILANT, 3 * hour)
            record(DAY, SamplingTier.DORMANT, hour)
        }

        assertEquals(7.75, model.estimate(histogram).meanCurrentMa, 1e-9)
    }

    @Test
    fun percent_per_hour_is_the_mean_current_against_the_modelled_battery() {
        val histogram = TierHistogram().apply { record(DAY, SamplingTier.ARMED, hour) }

        val estimate = model.estimate(histogram)

        assertEquals(10.0, estimate.percentPerHour, 1e-9)
        assertFalse(estimate.withinBudget, "100 mA of a 1000 mAh battery is 10 %/h")
    }

    @Test
    fun the_budget_travels_with_the_estimate_so_a_caller_cannot_compare_it_to_the_wrong_one() {
        assertEquals(
            model.steadyStateBudgetPercentPerHour,
            model.estimate(TierHistogram().apply { record(DAY, SamplingTier.DORMANT, hour) })
                .budgetPercentPerHour,
        )
    }

    @Test
    fun an_empty_histogram_is_refused_rather_than_estimated_at_zero() {
        assertFailsWith<IllegalArgumentException> { model.estimate(TierHistogram()) }
    }

    @Test
    fun a_histogram_holding_a_tier_the_model_cannot_price_is_refused() {
        val partial = model.copy(tierCurrentMa = mapOf("VIGILANT" to 10.0))
        val histogram = TierHistogram().apply { record(DAY, SamplingTier.ARMED, hour) }

        assertFailsWith<IllegalArgumentException> { partial.estimate(histogram) }
    }

    @Test
    fun a_histogram_holding_time_in_a_tier_this_build_cannot_name_is_refused() {
        val restored = TierHistogram.from(
            TierHistogramRecord(listOf(TierHistogramRecord.Day(DAY, mapOf("HYPERVIGILANT" to hour)))),
        )

        assertFailsWith<IllegalArgumentException> { model.estimate(restored) }
    }

    @Test
    fun withoutBatching_reprices_VIGILANT_and_leaves_every_other_tier_alone() {
        val unbatched = model.withoutBatching()

        assertEquals(200.0, unbatched.currentMaFor(SamplingTier.VIGILANT), 1e-9)
        assertEquals(1.0, unbatched.currentMaFor(SamplingTier.DORMANT), 1e-9)
        assertEquals(100.0, unbatched.currentMaFor(SamplingTier.ARMED), 1e-9)
        assertEquals(200.0, unbatched.vigilantUnbatchedCurrentMa, 1e-9, "idempotent")
    }

    @Test
    fun the_armed_burst_estimate_is_the_draw_above_VIGILANT_and_not_the_whole_of_it() {
        val day = 86_400_000_000_000L
        val armedNanos = 60_000_000_000L
        val histogram = TierHistogram().apply {
            record(DAY, SamplingTier.ARMED, armedNanos)
            record(DAY, SamplingTier.VIGILANT, day - armedNanos)
        }

        assertEquals(0.15, model.armedBurstPercentPerDay(histogram), 1e-6)
    }

    @Test
    fun a_histogram_with_no_ARMED_time_costs_nothing_in_bursts() {
        val histogram = TierHistogram().apply { record(DAY, SamplingTier.VIGILANT, hour) }

        assertEquals(0.0, model.armedBurstPercentPerDay(histogram), 1e-12)
    }

    @Test
    fun the_model_parses_from_json_and_ignores_the_comment_block() {
        val json = """
            {
              "_comment": ["notes for whoever edits this"],
              "batteryCapacityMah": 4000.0,
              "steadyStateBudgetPercentPerHour": 2.0,
              "armedBurstBudgetPercentPerDay": 0.05,
              "tierCurrentMa": { "DORMANT": 0.8, "VIGILANT": 55.0, "ARMED": 140.0 },
              "vigilantUnbatchedCurrentMa": 240.0
            }
        """.trimIndent()

        val parsed = PowerModel.fromJson(json)

        assertEquals(4000.0, parsed.batteryCapacityMah, 1e-9)
        assertEquals(55.0, parsed.currentMaFor(SamplingTier.VIGILANT), 1e-9)
    }

    @Test
    fun a_model_naming_no_tier_at_all_fails_at_construction_rather_than_at_the_gate() {
        assertFailsWith<IllegalArgumentException> { model.copy(tierCurrentMa = emptyMap()) }
    }

    @Test
    fun a_model_with_a_zero_battery_fails_at_construction() {
        assertFailsWith<IllegalArgumentException> { model.copy(batteryCapacityMah = 0.0) }
    }

    @Test
    fun a_model_with_a_negative_current_fails_at_construction() {
        assertFailsWith<IllegalArgumentException> {
            model.copy(tierCurrentMa = model.tierCurrentMa + ("ARMED" to -1.0))
        }
    }

    private companion object {
        const val DAY = 20_000L
    }
}
