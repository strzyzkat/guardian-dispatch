package com.checkyoursenior.guardian.data.health

import java.time.Instant

data class VitalsWindow(val start: Instant, val end: Instant) {
    init {
        require(!end.isBefore(start)) { "a window cannot end before it starts ($start → $end)" }
    }
}

data class VitalsConfig(
    val heartRateWindowMillis: Long = DEFAULT_HEART_RATE_WINDOW_MILLIS,
    val stepsWindowMillis: Long = DEFAULT_STEPS_WINDOW_MILLIS,
    val readTimeoutMillis: Long = DEFAULT_READ_TIMEOUT_MILLIS,
) {
    init {
        require(heartRateWindowMillis > 0) {
            "the heart-rate window needs a positive width, got $heartRateWindowMillis ms"
        }
        require(stepsWindowMillis > 0) {
            "the step window needs a positive width, got $stepsWindowMillis ms"
        }
        require(readTimeoutMillis > 0) {
            "a non-positive timeout would refuse every read, got $readTimeoutMillis ms"
        }
    }

    fun heartRateWindow(impactEpochMillis: Long): VitalsWindow = VitalsWindow(
        start = Instant.ofEpochMilli(impactEpochMillis - heartRateWindowMillis),
        end = Instant.ofEpochMilli(impactEpochMillis + heartRateWindowMillis),
    )

    fun stepsWindow(impactEpochMillis: Long): VitalsWindow = VitalsWindow(
        start = Instant.ofEpochMilli(impactEpochMillis - stepsWindowMillis),
        end = Instant.ofEpochMilli(impactEpochMillis),
    )

    @Suppress("MagicNumber")
    companion object {
        private const val MILLIS_PER_SECOND = 1_000L
        private const val MILLIS_PER_MINUTE = 60L * MILLIS_PER_SECOND

        const val DEFAULT_HEART_RATE_WINDOW_MILLIS: Long = 5L * MILLIS_PER_MINUTE

        const val DEFAULT_STEPS_WINDOW_MILLIS: Long = 60L * MILLIS_PER_MINUTE

        const val DEFAULT_READ_TIMEOUT_MILLIS: Long = 3L * MILLIS_PER_SECOND
    }
}
