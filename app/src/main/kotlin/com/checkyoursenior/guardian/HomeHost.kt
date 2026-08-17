package com.checkyoursenior.guardian

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.checkyoursenior.guardian.feature.home.ContactsKnowledge
import com.checkyoursenior.guardian.feature.home.HomeScreen
import com.checkyoursenior.guardian.feature.home.HomeState
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.model.selftest.SelfTestOutcome
import com.checkyoursenior.guardian.service.BatteryDrainSource
import com.checkyoursenior.guardian.service.MonitorController
import com.checkyoursenior.guardian.service.SetupStore
import kotlinx.coroutines.launch

@Composable
@Suppress("LongParameterList")
fun HomeHost(
    monitor: MonitorController,
    contacts: ContactStore,
    setup: SetupStore,
    battery: BatteryDrainSource,
    selfTest: suspend () -> SelfTestOutcome,
    onResume: () -> Unit,
    onFinishSetup: () -> Unit,
    onManageContacts: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var resumeRevision by remember { mutableStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeRevision++ }

    var selfTestBlocker by remember { mutableStateOf<SelfTestBlocker?>(null) }

    val monitorState by monitor.state.collectAsStateWithLifecycle()

    var contactsKnown by remember { mutableStateOf(ContactsKnowledge.SOME) }
    LaunchedEffect(resumeRevision) {
        val read = contacts.readSaved()
        contactsKnown = when {
            read.readFailed -> ContactsKnowledge.UNREADABLE
            read.contacts.isEmpty() -> ContactsKnowledge.NONE
            else -> ContactsKnowledge.SOME
        }
    }

    val state = remember(monitorState, resumeRevision, contactsKnown) {
        HomeState.from(
            monitor = monitorState,
            gaps = setup.gaps,
            lastSelfTestAtEpochMillis = setup.lastSelfTestAtEpochMillis,
            batteryDrainPercentPerHour = battery.batteryDrainPercentPerHour,
            contacts = contactsKnown,
        )
    }

    HomeScreen(
        state = state,
        selfTestBlocker = selfTestBlocker,
        onTestAlarm = {
            scope.launch {
                selfTestBlocker = null
                selfTestBlocker = (selfTest() as? SelfTestOutcome.Unavailable)?.reason
            }
        },
        onResume = onResume,
        onFinishSetup = onFinishSetup,
        onManageContacts = onManageContacts,
        onHistory = onHistory,
        onSettings = onSettings,
        modifier = modifier,
    )
}
