package com.checkyoursenior.guardian.emergency.vibration

data class VibrationPattern(
    val timingsMillis: List<Long>,
    val amplitudes: List<Int>,
    val repeatIndex: Int,
) {
    init {
        require(timingsMillis.isNotEmpty()) { "a vibration pattern needs at least one segment" }
        require(timingsMillis.size == amplitudes.size) {
            "each segment needs a duration and an amplitude, got ${timingsMillis.size} and ${amplitudes.size}"
        }
        require(timingsMillis.all { it >= 0L }) { "a segment cannot last a negative time: $timingsMillis" }
        require(amplitudes.all { it in 0..MAX_AMPLITUDE }) {
            "an amplitude is 0..$MAX_AMPLITUDE, got $amplitudes"
        }
        require(amplitudes.withIndex().all { (i, a) -> (a > 0) == (i % 2 == 0) }) {
            "the pattern must alternate buzz and silence, starting with a buzz — see the class KDoc: $amplitudes"
        }
        require(timingsMillis.filterIndexed { i, _ -> amplitudes[i] > 0 }.any { it > 0L }) {
            "a pattern that never buzzes is not an alarm"
        }
        require(repeatIndex in timingsMillis.indices) {
            "the repeat index has to name a segment, got $repeatIndex of ${timingsMillis.size}"
        }
        require(cycleMillis > 0L) {
            "a repeat cycle of zero length would spin the vibrator service for ever"
        }
    }

    val cycleMillis: Long get() = timingsMillis.drop(repeatIndex).sum()

    val onOffTimingsMillis: List<Long> get() = listOf(0L) + timingsMillis

    val onOffRepeatIndex: Int get() = repeatIndex + 1

    companion object {
        const val MAX_AMPLITUDE: Int = 255

        @Suppress("MagicNumber")
        val ALARM: VibrationPattern = VibrationPattern(
            timingsMillis = listOf(600L, 200L, 600L, 800L),
            amplitudes = listOf(MAX_AMPLITUDE, 0, MAX_AMPLITUDE, 0),
            repeatIndex = 0,
        )
    }
}
