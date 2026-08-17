package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class OnboardingStage {
    WELCOME,

    HOW_IT_WORKS,

    PERMISSIONS,

    CONTACTS,

    SENSITIVITY,

    SELF_TEST,
}

class OnboardingState(
    private val permissions: PermissionFlowState,
    private val contactCount: () -> Int,
) {
    var stage: OnboardingStage by mutableStateOf(OnboardingStage.WELCOME)
        private set

    val canAdvance: Boolean
        get() = when (stage) {
            OnboardingStage.PERMISSIONS -> permissions.isComplete
            OnboardingStage.CONTACTS -> contactCount() > 0
            else -> true
        }

    val isFinished: Boolean get() = stage == OnboardingStage.SELF_TEST && finished

    private var finished: Boolean by mutableStateOf(false)

    fun advance(): Boolean {
        if (!canAdvance) return false
        val next = OnboardingStage.entries.getOrNull(stage.ordinal + 1)
        if (next == null) finished = true else stage = next
        return true
    }

    fun back(): Boolean {
        val previous = OnboardingStage.entries.getOrNull(stage.ordinal - 1) ?: return false
        finished = false
        stage = previous
        return true
    }
}
