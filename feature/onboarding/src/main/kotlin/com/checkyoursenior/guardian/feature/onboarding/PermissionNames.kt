package com.checkyoursenior.guardian.feature.onboarding

import android.Manifest
import com.checkyoursenior.guardian.model.onboarding.PermissionStep

fun permissionNamesOf(step: PermissionStep): List<String> = when (step) {
    PermissionStep.NOTIFICATIONS -> listOf(Manifest.permission.POST_NOTIFICATIONS)
    PermissionStep.ACTIVITY_RECOGNITION -> listOf(Manifest.permission.ACTIVITY_RECOGNITION)

    PermissionStep.FINE_LOCATION -> listOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    PermissionStep.BACKGROUND_LOCATION -> listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    PermissionStep.HEALTH_CONNECT -> emptyList()
    PermissionStep.BATTERY_OPTIMISATION -> emptyList()
    PermissionStep.SEND_SMS -> listOf(Manifest.permission.SEND_SMS)
}

fun permissionSatisfied(step: PermissionStep, isGranted: (String) -> Boolean): Boolean =
    permissionNamesOf(step).any(isGranted)
