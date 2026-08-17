package com.checkyoursenior.guardian.feature.onboarding

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep

interface PermissionInspector {
    fun outcomeOf(step: PermissionStep): PermissionOutcome?

    object NeedsAsking : PermissionInspector {
        override fun outcomeOf(step: PermissionStep): PermissionOutcome? = null
    }
}

class AndroidPermissionInspector(
    private val context: Context,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : PermissionInspector {
    override fun outcomeOf(step: PermissionStep): PermissionOutcome? = when {
        !step.existsOnThisPlatform() -> PermissionOutcome.UNNECESSARY
        step == PermissionStep.BATTERY_OPTIMISATION -> batteryOptimisationOutcome()
        step == PermissionStep.HEALTH_CONNECT -> null
        else -> granted(step)
    }

    private fun PermissionStep.existsOnThisPlatform(): Boolean = when (this) {
        PermissionStep.NOTIFICATIONS -> sdkInt >= Build.VERSION_CODES.TIRAMISU
        PermissionStep.ACTIVITY_RECOGNITION -> sdkInt >= Build.VERSION_CODES.Q
        PermissionStep.BACKGROUND_LOCATION -> sdkInt >= Build.VERSION_CODES.Q
        PermissionStep.FINE_LOCATION,
        PermissionStep.HEALTH_CONNECT,
        PermissionStep.BATTERY_OPTIMISATION,
        PermissionStep.SEND_SMS,
        -> true
    }

    private fun granted(step: PermissionStep): PermissionOutcome? {
        val held = permissionSatisfied(step) {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        return if (held) PermissionOutcome.GRANTED else null
    }

    private fun batteryOptimisationOutcome(): PermissionOutcome? {
        val power = context.getSystemService(PowerManager::class.java) ?: return PermissionOutcome.UNNECESSARY
        return if (power.isIgnoringBatteryOptimizations(context.packageName)) {
            PermissionOutcome.GRANTED
        } else {
            null
        }
    }
}
