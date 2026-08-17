package com.checkyoursenior.guardian.model.onboarding

enum class PermissionStep(
    val skippable: Boolean,
    val requires: PermissionStep? = null,
    val costOfSkipping: SetupGap?,
) {
    NOTIFICATIONS(
        skippable = false,
        costOfSkipping = null,
    ),

    ACTIVITY_RECOGNITION(
        skippable = true,
        costOfSkipping = SetupGap.NO_GAIT_CONTEXT,
    ),

    FINE_LOCATION(
        skippable = true,
        costOfSkipping = SetupGap.NO_LOCATION_IN_ALERT,
    ),

    BACKGROUND_LOCATION(
        skippable = true,
        requires = FINE_LOCATION,
        costOfSkipping = SetupGap.NO_LOCATION_WHEN_CLOSED,
    ),

    HEALTH_CONNECT(
        skippable = true,
        costOfSkipping = SetupGap.NO_VITALS_IN_ALERT,
    ),

    BATTERY_OPTIMISATION(
        skippable = true,
        costOfSkipping = SetupGap.MAY_BE_KILLED,
    ),

    SEND_SMS(
        skippable = true,
        costOfSkipping = SetupGap.SMS_NEEDS_A_TAP,
    ),
}

enum class PermissionOutcome {
    GRANTED,
    DENIED,
    SKIPPED,

    UNNECESSARY,
    ;

    val isSatisfied: Boolean get() = this == GRANTED || this == UNNECESSARY
}

enum class SetupGap {
    NO_CONTACTS,

    NO_GAIT_CONTEXT,

    NO_LOCATION_IN_ALERT,

    NO_LOCATION_WHEN_CLOSED,

    NO_VITALS_IN_ALERT,

    MAY_BE_KILLED,

    SMS_NEEDS_A_TAP,
}

data class PermissionProgress(
    val outcomes: Map<PermissionStep, PermissionOutcome> = emptyMap(),
) {
    fun next(): PermissionStep? = PermissionStep.entries.firstOrNull { step ->
        step !in outcomes && step.isAskable()
    }

    fun record(step: PermissionStep, outcome: PermissionOutcome): PermissionProgress =
        copy(outcomes = outcomes + (step to outcome))

    fun skip(step: PermissionStep): PermissionProgress {
        require(step.skippable) { "$step has no Skip for now" }
        return record(step, PermissionOutcome.SKIPPED)
    }

    val isComplete: Boolean get() = next() == null

    fun gaps(): List<SetupGap> = PermissionStep.entries.mapNotNull { step ->
        val outcome = outcomes[step] ?: return@mapNotNull null
        if (outcome.isSatisfied) null else step.costOfSkipping
    }

    private fun PermissionStep.isAskable(): Boolean =
        requires == null || outcomes[requires]?.isSatisfied == true
}
