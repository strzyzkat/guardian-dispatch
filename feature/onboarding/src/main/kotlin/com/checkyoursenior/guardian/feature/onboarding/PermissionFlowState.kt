package com.checkyoursenior.guardian.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionProgress
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.onboarding.SetupGap

class PermissionFlowState(private val inspector: PermissionInspector) {
    var progress: PermissionProgress by mutableStateOf(seed(inspector))
        private set

    val current: PermissionStep? get() = progress.next()

    val stepNumber: Int get() = askableSteps().indexOf(current).let { if (it < 0) askableSteps().size else it + 1 }

    val stepCount: Int get() = askableSteps().size

    val gaps: List<SetupGap> get() = progress.gaps()

    val isComplete: Boolean get() = progress.isComplete

    fun record(outcome: PermissionOutcome) {
        val step = checkNotNull(current) { "there is no ask on screen to record $outcome against" }
        progress = progress.record(step, outcome)
    }

    fun skip() {
        val step = checkNotNull(current) { "there is no ask on screen to skip" }
        progress = progress.skip(step)
    }

    fun refresh() {
        val step = current ?: return
        inspector.outcomeOf(step)?.let { progress = progress.record(step, it) }
    }

    private fun askableSteps(): List<PermissionStep> = PermissionStep.entries.filterNot { step ->
        progress.outcomes[step] == PermissionOutcome.UNNECESSARY
    }

    private companion object {
        fun seed(inspector: PermissionInspector): PermissionProgress =
            PermissionStep.entries.fold(PermissionProgress()) { progress, step ->
                inspector.outcomeOf(step)?.let { progress.record(step, it) } ?: progress
            }
    }
}
