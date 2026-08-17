package com.checkyoursenior.guardian.emergency.countdown

data class CountdownUiState(
    val phase: CountdownPhase,
    val incidentId: String?,
    val remainingSeconds: Int,
    val totalSeconds: Int,
) {
    val isCounting: Boolean get() = phase == CountdownPhase.COUNTING

    val isOpen: Boolean get() = phase == CountdownPhase.OPEN

    val isLive: Boolean get() = phase != CountdownPhase.IDLE

    companion object {
        fun idle(config: CountdownConfig = CountdownConfig()): CountdownUiState = CountdownUiState(
            phase = CountdownPhase.IDLE,
            incidentId = null,
            remainingSeconds = 0,
            totalSeconds = secondsCeiling(config.durationNanos),
        )

        fun secondsCeiling(nanos: Long): Int {
            if (nanos <= 0L) return 0
            return ((nanos + CountdownConfig.NANOS_PER_SECOND - 1L) / CountdownConfig.NANOS_PER_SECOND).toInt()
        }
    }
}

interface CountdownPresentation {
    fun raise(incidentId: String)

    fun dismiss(incidentId: String)

    object None : CountdownPresentation {
        override fun raise(incidentId: String) = Unit

        override fun dismiss(incidentId: String) = Unit
    }
}
