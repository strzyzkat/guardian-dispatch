package com.checkyoursenior.guardian.feature.onboarding

import androidx.annotation.StringRes
import com.checkyoursenior.guardian.model.onboarding.PermissionStep

data class PermissionCopy(
    @param:StringRes val headline: Int,
    @param:StringRes val rationale: Int,
    @param:StringRes val why: Int,
)

fun copyFor(step: PermissionStep): PermissionCopy = when (step) {
    PermissionStep.NOTIFICATIONS -> PermissionCopy(
        headline = R.string.onboarding_notifications_headline,
        rationale = R.string.onboarding_notifications_rationale,
        why = R.string.onboarding_notifications_why,
    )

    PermissionStep.ACTIVITY_RECOGNITION -> PermissionCopy(
        headline = R.string.onboarding_activity_headline,
        rationale = R.string.onboarding_activity_rationale,
        why = R.string.onboarding_activity_why,
    )

    PermissionStep.FINE_LOCATION -> PermissionCopy(
        headline = R.string.onboarding_location_headline,
        rationale = R.string.onboarding_location_rationale,
        why = R.string.onboarding_location_why,
    )

    PermissionStep.BACKGROUND_LOCATION -> PermissionCopy(
        headline = R.string.onboarding_background_location_headline,
        rationale = R.string.onboarding_background_location_rationale,
        why = R.string.onboarding_background_location_why,
    )

    PermissionStep.HEALTH_CONNECT -> PermissionCopy(
        headline = R.string.onboarding_health_headline,
        rationale = R.string.onboarding_health_rationale,
        why = R.string.onboarding_health_why,
    )

    PermissionStep.BATTERY_OPTIMISATION -> PermissionCopy(
        headline = R.string.onboarding_battery_headline,
        rationale = R.string.onboarding_battery_rationale,
        why = R.string.onboarding_battery_why,
    )

    PermissionStep.SEND_SMS -> PermissionCopy(
        headline = R.string.onboarding_sms_headline,
        rationale = R.string.onboarding_sms_rationale,
        why = R.string.onboarding_sms_why,
    )
}
