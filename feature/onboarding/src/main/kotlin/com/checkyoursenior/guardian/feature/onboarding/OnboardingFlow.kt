package com.checkyoursenior.guardian.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.model.selftest.SelfTest

@Composable
fun OnboardingFlow(
    state: OnboardingState,
    permissions: PermissionFlowState,
    contacts: List<DispatchTarget>,
    contactNotice: ContactStepNotice,
    sensitivity: SensitivityProfile,
    selfTest: SelfTest,
    actions: OnboardingActions,
    modifier: Modifier = Modifier,
) {
    val finish by rememberUpdatedState(actions.onFinished)

    BackHandler(enabled = state.stage != OnboardingStage.WELCOME) { state.back() }

    if (state.isFinished) {
        LaunchedEffect(Unit) { finish(permissions.gaps) }
        return
    }

    when (state.stage) {
        OnboardingStage.WELCOME -> WelcomeScreen(
            onNext = { state.advance() },
            modifier = modifier,
        )

        OnboardingStage.HOW_IT_WORKS -> HowItWorksScreen(
            onNext = { state.advance() },
            onBack = { state.back() },
            modifier = modifier,
        )

        OnboardingStage.PERMISSIONS -> PermissionFlow(
            state = permissions,
            onAsk = actions.onAskPermission,
            onFinished = { state.advance() },
            modifier = modifier,
        )

        OnboardingStage.CONTACTS -> OnboardingContactsScreen(
            contacts = contacts,
            notice = contactNotice,
            onAdd = actions.onAddContact,
            onRemove = actions.onRemoveContact,
            onPickFromPhone = actions.onPickContactFromPhone,
            onNext = { state.advance() },
            onBack = { state.back() },
            modifier = modifier,
        )

        OnboardingStage.SENSITIVITY -> SensitivityScreen(
            selected = sensitivity,
            onSelect = actions.onSensitivityChosen,
            onNext = { state.advance() },
            onBack = { state.back() },
            modifier = modifier,
        )

        OnboardingStage.SELF_TEST -> SelfTestScreen(
            selfTest = selfTest,
            onNext = { state.advance() },
            onBack = { state.back() },
            modifier = modifier,
        )
    }
}

@Immutable
data class OnboardingActions(
    val onAskPermission: (PermissionStep) -> Unit,
    val onAddContact: (DispatchTarget) -> Unit,
    val onRemoveContact: (DispatchTarget) -> Unit,
    val onPickContactFromPhone: () -> Unit,
    val onSensitivityChosen: (SensitivityProfile) -> Unit,
    val onFinished: (List<SetupGap>) -> Unit,
)
