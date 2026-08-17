package com.checkyoursenior.guardian.engine.detection.phase

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.SuppressionReason

class FreefallDetector(private var config: EngineConfig) {
    private var inEpisode = false
    private var startNanos = 0L
    private var lastNanos = 0L
    private var minG = Float.MAX_VALUE
    private var sampleCount = 0
    private var deepSampleCount = 0

    private var suppressedUntilRecovered = false

    val isInEpisode: Boolean get() = inEpisode

    val episodeStartNanos: Long get() = if (inEpisode) startNanos else NOT_IN_EPISODE

    fun reconfigure(config: EngineConfig) {
        this.config = config
        reset()
        suppressedUntilRecovered = false
    }

    fun reset() {
        inEpisode = false
        startNanos = 0L
        lastNanos = 0L
        minG = Float.MAX_VALUE
        sampleCount = 0
        deepSampleCount = 0
    }

    fun onSample(timestampNanos: Long, svmG: Float): FreefallEpisode? {
        if (svmG.isNaN()) return null

        if (!inEpisode) {
            if (suppressedUntilRecovered) {
                if (svmG > config.freefallExitG) suppressedUntilRecovered = false
                return null
            }
            if (svmG < config.freefallEnterG) {
                inEpisode = true
                startNanos = timestampNanos
                lastNanos = timestampNanos
                minG = svmG
                sampleCount = 1
                deepSampleCount = if (svmG < config.deepFreefallG) 1 else 0
            }
            return null
        }

        val duration = timestampNanos - startNanos

        if (duration > config.freefallMaxDurationNanos) {
            suppressedUntilRecovered = true
            return close(duration, SuppressionReason.FREEFALL_TOO_LONG)
        }

        if (svmG > config.freefallExitG) {
            val reason = if (duration < config.freefallMinDurationNanos) {
                SuppressionReason.FREEFALL_TOO_SHORT
            } else {
                null
            }
            return close(duration, reason)
        }

        lastNanos = timestampNanos
        if (svmG < minG) minG = svmG
        sampleCount++
        if (svmG < config.deepFreefallG) deepSampleCount++

        return null
    }

    private fun close(durationNanos: Long, rejection: SuppressionReason?): FreefallEpisode {
        val episode = FreefallEpisode(
            startNanos = startNanos,
            endNanos = lastNanos,
            durationNanos = durationNanos,
            minG = minG,
            depthRatio = if (sampleCount == 0) 0f else deepSampleCount.toFloat() / sampleCount,
            rejection = rejection,
        )
        reset()
        return episode
    }

    private companion object {
        const val NOT_IN_EPISODE = -1L
    }
}

data class FreefallEpisode(
    val startNanos: Long,
    val endNanos: Long,
    val durationNanos: Long,
    val minG: Float,
    val depthRatio: Float,
    val rejection: SuppressionReason?,
) {
    val isAccepted: Boolean get() = rejection == null
}
