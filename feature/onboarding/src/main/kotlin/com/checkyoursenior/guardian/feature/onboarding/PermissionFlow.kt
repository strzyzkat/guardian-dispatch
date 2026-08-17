package com.checkyoursenior.guardian.feature.onboarding

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.onboarding.SetupGap

@Composable
fun PermissionFlow(
    state: PermissionFlowState,
    onAsk: (PermissionStep) -> Unit,
    onFinished: (List<SetupGap>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val step = state.current

    if (step == null) {
        val finish by rememberUpdatedState(onFinished)
        val gaps = state.gaps
        LaunchedEffect(Unit) { finish(gaps) }
        return
    }

    PermissionScreen(
        step = step,
        stepNumber = state.stepNumber,
        stepCount = state.stepCount,
        onAllow = { onAsk(step) },
        onSkip = state::skip,
        modifier = modifier,
    )
}

@Composable
fun rememberPermissionAsk(
    state: PermissionFlowState,
    onExternalAsk: (PermissionStep) -> Unit,
): (PermissionStep) -> Unit {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results.values.any { it }
        state.record(if (granted) PermissionOutcome.GRANTED else PermissionOutcome.DENIED)
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        state.refresh()
    }

    DisposableEffect(lifecycleOwner, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) state.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return remember(state, runtimeLauncher, settingsLauncher) {
        fun ask(step: PermissionStep) {
            val permissions = permissionNamesOf(step)
            when {
                permissions.isNotEmpty() -> runtimeLauncher.launch(permissions.toTypedArray())
                step == PermissionStep.BATTERY_OPTIMISATION ->
                    settingsLauncher.launch(batteryOptimisationIntent(context.packageName))

                else -> onExternalAsk(step)
            }
        }
        ::ask
    }
}

private fun batteryOptimisationIntent(packageName: String): Intent =
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", packageName, null))
