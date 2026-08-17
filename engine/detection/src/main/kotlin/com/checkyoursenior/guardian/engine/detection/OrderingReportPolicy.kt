package com.checkyoursenior.guardian.engine.detection

data class OrderingReportPolicy(
    val ratioLimit: Float = 0.10f,

    val minSamples: Long = 500L,
) {
    init {
        require(ratioLimit > 0f && ratioLimit <= 1f) { "ratioLimit must be in (0, 1], was $ratioLimit" }
        require(minSamples > 0L) { "minSamples must be positive, was $minSamples" }
    }
}
