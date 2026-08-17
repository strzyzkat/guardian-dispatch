package com.checkyoursenior.guardian.data.location

data class LocationConfig(
    val refinementWindowNanos: Long = DEFAULT_REFINEMENT_WINDOW_NANOS,
    val followUpImprovementMetres: Float = DEFAULT_FOLLOW_UP_IMPROVEMENT_METRES,
    val updateIntervalNanos: Long = DEFAULT_UPDATE_INTERVAL_NANOS,
) {
    init {
        require(refinementWindowNanos > 0) {
            "the refinement window needs a positive length, got $refinementWindowNanos ns"
        }
        require(followUpImprovementMetres > 0) {
            "a follow-up threshold of $followUpImprovementMetres m would message contacts " +
                "on every fix that arrived"
        }
        require(updateIntervalNanos > 0) {
            "the update interval needs a positive length, got $updateIntervalNanos ns"
        }
    }

    val updateIntervalMillis: Long get() = updateIntervalNanos / NANOS_PER_MILLI

    @Suppress("MagicNumber")
    companion object {
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val NANOS_PER_SECOND = 1_000_000_000L

        const val DEFAULT_REFINEMENT_WINDOW_NANOS: Long = 60L * NANOS_PER_SECOND

        const val DEFAULT_FOLLOW_UP_IMPROVEMENT_METRES: Float = 100f

        const val DEFAULT_UPDATE_INTERVAL_NANOS: Long = NANOS_PER_SECOND
    }
}
