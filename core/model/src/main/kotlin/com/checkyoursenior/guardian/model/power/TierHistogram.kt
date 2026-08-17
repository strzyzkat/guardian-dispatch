package com.checkyoursenior.guardian.model.power

import com.checkyoursenior.contract.SamplingTier
import kotlinx.serialization.Serializable

class TierHistogram(val retainedDays: Int = DEFAULT_RETAINED_DAYS) {
    init {
        require(retainedDays > 0) { "retainedDays must be positive, was $retainedDays" }
    }

    private val byDay = sortedMapOf<Long, MutableMap<String, Long>>()

    val days: List<Long> get() = byDay.keys.toList()

    val totalNanos: Long get() = byDay.values.sumOf { day -> day.values.sum() }

    fun record(dayIndex: Long, tier: SamplingTier, nanos: Long) {
        recordByName(dayIndex, tier.name, nanos)
    }

    fun nanosIn(tier: SamplingTier): Long = byDay.values.sumOf { it[tier.name] ?: 0L }

    fun fractionIn(tier: SamplingTier): Double {
        val total = totalNanos
        return if (total == 0L) 0.0 else nanosIn(tier).toDouble() / total
    }

    fun toRecord(): TierHistogramRecord = TierHistogramRecord(
        days = byDay.map { (dayIndex, tiers) -> TierHistogramRecord.Day(dayIndex, tiers.toMap()) },
    )

    private fun recordByName(dayIndex: Long, tierName: String, nanos: Long) {
        require(nanos >= 0) { "a tier cannot be occupied for $nanos ns; the clock went backwards" }
        val day = byDay.getOrPut(dayIndex) { mutableMapOf() }
        day[tierName] = (day[tierName] ?: 0L) + nanos
        evict()
    }

    private fun evict() {
        val cutoff = byDay.lastKey() - retainedDays + 1
        while (byDay.isNotEmpty() && byDay.firstKey() < cutoff) byDay.remove(byDay.firstKey())
    }

    companion object {
        const val DEFAULT_RETAINED_DAYS = 7

        fun from(
            record: TierHistogramRecord,
            retainedDays: Int = DEFAULT_RETAINED_DAYS,
        ): TierHistogram {
            val histogram = TierHistogram(retainedDays)
            for (day in record.days) {
                for ((name, nanos) in day.nanosByTier) {
                    histogram.recordByName(day.dayIndex, name, nanos.coerceAtLeast(0L))
                }
            }
            return histogram
        }
    }
}

@Serializable
data class TierHistogramRecord(val days: List<Day> = emptyList()) {
    @Serializable
    data class Day(val dayIndex: Long, val nanosByTier: Map<String, Long> = emptyMap())
}
