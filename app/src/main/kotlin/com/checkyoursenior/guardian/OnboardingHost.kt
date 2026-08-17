package com.checkyoursenior.guardian

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.data.health.HealthPermissions
import com.checkyoursenior.guardian.feature.onboarding.AndroidPermissionInspector
import com.checkyoursenior.guardian.feature.onboarding.ContactStepNotice
import com.checkyoursenior.guardian.feature.onboarding.OnboardingActions
import com.checkyoursenior.guardian.feature.onboarding.OnboardingFlow
import com.checkyoursenior.guardian.feature.onboarding.OnboardingState
import com.checkyoursenior.guardian.feature.onboarding.PermissionFlowState
import com.checkyoursenior.guardian.feature.onboarding.PermissionInspector
import com.checkyoursenior.guardian.feature.onboarding.newContact
import com.checkyoursenior.guardian.feature.onboarding.rememberPermissionAsk
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.onboarding.PermissionOutcome
import com.checkyoursenior.guardian.model.onboarding.PermissionStep
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.model.selftest.SelfTest
import com.checkyoursenior.guardian.service.SensitivitySettings
import com.checkyoursenior.guardian.service.SetupStore
import kotlinx.coroutines.launch

@Composable
@Suppress("LongParameterList")
fun OnboardingHost(
    selfTest: SelfTest,
    contacts: ContactStore,
    setup: SetupStore,
    sensitivity: SensitivitySettings,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    inspector: PermissionInspector? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val permissions = remember {
        PermissionFlowState(inspector ?: AndroidPermissionInspector(context))
    }

    var saved by remember { mutableStateOf(emptyList<DispatchTarget>()) }

    var contactWriteFailed by remember { mutableStateOf(false) }

    var contactReadFailed by remember { mutableStateOf(false) }

    suspend fun rereadContacts() {
        val read = contacts.readSaved()
        saved = read.contacts.map { it.target }
        contactReadFailed = read.readFailed
    }

    LaunchedEffect(Unit) { rereadContacts() }

    suspend fun writingContact(what: String, write: suspend () -> Unit) {
        contactWriteFailed = !wrote(what) { write() }
        rereadContacts()
    }

    val state = remember(permissions) { OnboardingState(permissions) { saved.size } }

    var profile by remember { mutableStateOf(sensitivity.profile) }

    var earlierWritesSaved by remember { mutableStateOf(true) }

    val healthLauncher = rememberLauncherForActivityResult(HealthPermissions.requestContract()) { granted ->
        permissions.record(
            if (HealthPermissions.HEART_RATE in granted) PermissionOutcome.GRANTED else PermissionOutcome.DENIED,
        )
    }

    val reader = remember(context) { PhoneContactReader(context.contentResolver) }
    val pickLauncher = rememberLauncherForActivityResult(PickPhoneNumber()) { uri ->
        val target = pickedContact(uri, reader, saved.size) ?: return@rememberLauncherForActivityResult
        scope.launch { writingContact("add the picked ${target.id}") { contacts.add(target) } }
    }

    val ask = rememberPermissionAsk(permissions) { step ->
        require(step == PermissionStep.HEALTH_CONNECT) { "no external ask for $step" }
        healthLauncher.launch(HealthPermissions.REQUESTED)
    }

    val actions = remember(state, ask, contacts, sensitivity) {
        OnboardingActions(
            onAskPermission = ask,
            onAddContact = { target ->
                scope.launch { writingContact("add ${target.id}") { contacts.add(target) } }
            },
            onRemoveContact = { target ->
                scope.launch { writingContact("remove ${target.id}") { contacts.remove(target.id) } }
            },
            onPickContactFromPhone = { pickLauncher.launch(Unit) },
            onSensitivityChosen = { chosen ->
                profile = chosen
                if (!sensitivity.setProfile(chosen)) {
                    earlierWritesSaved = false
                }
            },
            onFinished = { gaps -> finish(setup, gaps, earlierWritesSaved, onFinished) },
        )
    }

    OnboardingFlow(
        state = state,
        permissions = permissions,
        contacts = saved,
        contactNotice = when {
            contactReadFailed -> ContactStepNotice.READ_FAILED
            contactWriteFailed -> ContactStepNotice.WRITE_FAILED
            else -> ContactStepNotice.NONE
        },
        sensitivity = profile,
        selfTest = selfTest,
        actions = actions,
        modifier = modifier,
    )
}

internal fun pickedContact(uri: Uri?, reader: PhoneContactReader, existing: Int): DispatchTarget? {
    val picked = uri?.let(reader::read) ?: return null
    return newContact(name = picked.displayName, number = picked.number, existing = existing)
}

internal fun finish(
    setup: SetupStore,
    gaps: List<SetupGap>,
    earlierWritesSaved: Boolean,
    onFinished: () -> Unit,
) {
    val gapsSaved = setup.setGaps(gaps)
    if (gapsSaved && earlierWritesSaved) {
        setup.setOnboarded(true)
    }
    onFinished()
}
