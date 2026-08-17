package com.checkyoursenior.guardian.feature.onboarding

import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep

internal fun fakePermissionInspector(
    answers: Map<PermissionStep, PermissionOutcome> = emptyMap(),
): PermissionInspector = object : PermissionInspector {
    override fun outcomeOf(step: PermissionStep): PermissionOutcome? = answers[step]
}
