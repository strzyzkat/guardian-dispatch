package com.checkyoursenior.guardian

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.contract.DispatchTarget
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.contacts.ContactStore
import com.checkyoursenior.guardian.model.contacts.SavedContact
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.model.selftest.SelfTestOutcome
import com.checkyoursenior.guardian.service.MonitorDetail
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitorUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class HomeHostScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val lifecycleOwner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply {
            currentState = Lifecycle.State.RESUMED
        }
    }

    private val monitor = RecordingMonitorController()
    private val contacts = RecordingContactStore()
    private val setup = RecordingSetupStore(onboarded = true)
    private val battery = RecordingBatteryDrainSource()

    private var tested = 0
    private var resumed = 0
    private var contactsOpened = 0
    private var historyOpened = 0
    private var settingsOpened = 0
    private var setupFinished = 0

    private var whileAway: () -> Unit = {}

    private var drill: SelfTestOutcome = SelfTestOutcome.Completed("Ala, this is a test from Guardian.")

    private var drillGate: CompletableDeferred<Unit>? = null

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                GuardianTheme {
                    HomeHost(
                        monitor = monitor,
                        contacts = contacts,
                        setup = setup,
                        battery = battery,
                        selfTest = {
                            tested++
                            drillGate?.await()
                            drill
                        },
                        onResume = { resumed++ },
                        onFinishSetup = { setupFinished++ },
                        onManageContacts = { contactsOpened++ },
                        onHistory = { historyOpened++ },
                        onSettings = { settingsOpened++ },
                    )
                }
            }
        }
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    private fun leaveAndComeBack(tag: String) {
        tap(tag)
        compose.waitForIdle()
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.CREATED
        compose.waitForIdle()
        whileAway()
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.RESUMED
        compose.waitForIdle()
    }

    @Test
    fun `a phone with nobody to tell says so`() {
        show()

        compose.onNodeWithText(NOBODY_TO_TELL).assertExists()
    }

    @Test
    fun `a phone with somebody to tell does not`() {
        contacts.rows += ALA

        show()

        compose.onNodeWithText(NOBODY_TO_TELL).assertDoesNotExist()
    }

    @Test
    fun `R26 a contact table that will not open is not reported as a list somebody emptied`() {
        contacts.rows += ALA
        contacts.failsToOpen = true

        show()

        compose.onNodeWithText(CANNOT_READ_CONTACTS).assertExists()
        compose.onNodeWithText(NOBODY_TO_TELL).assertDoesNotExist()
    }

    @Test
    fun `R26 an empty contact list still asks the person to add somebody`() {
        show()

        compose.onNodeWithText(NOBODY_TO_TELL).assertExists()
        compose.onNodeWithText(CANNOT_READ_CONTACTS).assertDoesNotExist()
    }

    @Test
    fun `R26 a contact table that starts working again stops saying it cannot be read`() {
        contacts.rows += ALA
        contacts.failsToOpen = true
        whileAway = { contacts.failsToOpen = false }

        show()
        compose.onNodeWithText(CANNOT_READ_CONTACTS).assertExists()

        leaveAndComeBack(TAG_CONTACTS)

        compose.onNodeWithText(CANNOT_READ_CONTACTS).assertDoesNotExist()
        compose.onNodeWithText(NOBODY_TO_TELL).assertDoesNotExist()
    }

    @Test
    fun `a contact list emptied on the other screen changes what Home says`() {
        contacts.rows += ALA
        whileAway = { contacts.rows.clear() }

        show()
        compose.onNodeWithText(NOBODY_TO_TELL).assertDoesNotExist()

        leaveAndComeBack(TAG_CONTACTS)

        compose.onNodeWithText(NOBODY_TO_TELL).assertExists()
    }

    @Test
    fun `the gaps shown are the ones the store holds`() {
        contacts.rows += ALA
        setup.gaps = listOf(SetupGap.NO_LOCATION_IN_ALERT)

        show()

        compose.onNodeWithText("Your alert will not say where you are.").assertExists()
    }

    @Test
    fun `the battery estimate is the source's number`() {
        contacts.rows += ALA
        battery.drain = 2.5

        show()

        compose.onNodeWithText("About 2.5% of the battery an hour").assertExists()
    }

    @Test
    fun `the row is the monitor's state`() {
        contacts.rows += ALA
        monitor.state.value = MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER)

        show()

        compose.onNodeWithText("Paused by you").assertExists()
    }

    @Test
    fun `the contacts door opens the contacts`() {
        contacts.rows += ALA
        show()

        tap(TAG_CONTACTS)
        assertEquals(listOf(1, 0, 0, 0), listOf(contactsOpened, historyOpened, settingsOpened, tested))
    }

    @Test
    fun `the history door opens the history`() {
        contacts.rows += ALA
        show()

        tap(TAG_HISTORY)
        assertEquals(listOf(0, 1, 0, 0), listOf(contactsOpened, historyOpened, settingsOpened, tested))
    }

    @Test
    fun `the settings door opens the settings`() {
        contacts.rows += ALA
        show()

        tap(TAG_SETTINGS)
        assertEquals(listOf(0, 0, 1, 0), listOf(contactsOpened, historyOpened, settingsOpened, tested))
    }

    @Test
    fun `the test button runs the drill`() {
        contacts.rows += ALA
        show()

        tap(TAG_TEST_ALARM)
        assertEquals(listOf(0, 0, 0, 1), listOf(contactsOpened, historyOpened, settingsOpened, tested))
    }

    @Test
    fun `a refused drill says why`() {
        contacts.rows += ALA
        drill = SelfTestOutcome.Unavailable(SelfTestBlocker.INCIDENT_IN_PROGRESS)
        show()

        tap(TAG_TEST_ALARM)

        compose.onNodeWithText(BUSY).assertExists()
    }

    @Test
    fun `a drill that ran leaves no notice behind`() {
        contacts.rows += ALA
        show()

        tap(TAG_TEST_ALARM)

        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertDoesNotExist()
    }

    @Test
    fun `a drill that works clears the notice from the one that did not`() {
        contacts.rows += ALA
        drill = SelfTestOutcome.Unavailable(SelfTestBlocker.NOT_MONITORING)
        show()
        tap(TAG_TEST_ALARM)
        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertExists()

        drill = SelfTestOutcome.Completed("Ala, this is a test from Guardian.")
        tap(TAG_TEST_ALARM)

        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertDoesNotExist()
    }

    @Test
    fun `the notice from the last drill goes when the next one starts`() {
        contacts.rows += ALA
        drill = SelfTestOutcome.Unavailable(SelfTestBlocker.NOT_MONITORING)
        show()
        tap(TAG_TEST_ALARM)
        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertExists()

        val gate = CompletableDeferred<Unit>()
        drillGate = gate
        tap(TAG_TEST_ALARM)

        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertDoesNotExist()

        gate.complete(Unit)
        compose.waitForIdle()
        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertExists()
    }

    @Test
    fun `an untapped button has said nothing`() {
        contacts.rows += ALA
        drill = SelfTestOutcome.Unavailable(SelfTestBlocker.NO_SENSORS)

        show()

        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertDoesNotExist()
    }

    @Test
    fun `the finish-setup door opens the flow, and only when there is a gap`() {
        contacts.rows += ALA
        setup.gaps = listOf(SetupGap.MAY_BE_KILLED)
        show()

        tap(TAG_FINISH_SETUP)

        assertEquals(
            listOf(1, 0, 0, 0, 0),
            listOf(setupFinished, contactsOpened, historyOpened, settingsOpened, tested),
        )
    }

    @Test
    fun `the grey row's resume reaches the controller`() {
        contacts.rows += ALA
        monitor.state.value = MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER)
        show()

        tap(TAG_RESUME)

        assertEquals(1, resumed)
    }

    @Test
    fun `a contact list that has not answered yet is not an accusation`() {
        val neverAnswers = object : ContactStore by contacts {
            override suspend fun contacts(): List<SavedContact> = awaitCancellation()
        }

        compose.setContent {
            GuardianTheme {
                HomeHost(
                    monitor = monitor,
                    contacts = neverAnswers,
                    setup = setup,
                    battery = battery,
                    selfTest = { drill },
                    onResume = {},
                    onFinishSetup = {},
                    onManageContacts = {},
                    onHistory = {},
                    onSettings = {},
                )
            }
        }

        compose.onNodeWithText(NOBODY_TO_TELL).assertDoesNotExist()
        compose.onNodeWithText(CANNOT_READ_CONTACTS).assertDoesNotExist()
    }

    @Test
    fun `returning from the setup flow re-reads the gaps`() {
        contacts.rows += ALA
        setup.gaps = listOf(SetupGap.NO_LOCATION_IN_ALERT)
        show()
        compose.onNodeWithText(NO_LOCATION).assertExists()

        whileAway = { setup.gaps = emptyList() }
        leaveAndComeBack(TAG_FINISH_SETUP)

        compose.onNodeWithText(NO_LOCATION).assertDoesNotExist()
    }

    @Test
    fun `returning from settings re-reads the setup store`() {
        contacts.rows += ALA
        setup.lastSelfTestAtEpochMillis = WHEN_TESTED
        show()
        compose.onNodeWithText(NEVER_TESTED).assertDoesNotExist()

        whileAway = { setup.lastSelfTestAtEpochMillis = null }
        leaveAndComeBack(TAG_SETTINGS)

        compose.onNodeWithText(NEVER_TESTED).assertExists()
    }

    private companion object {
        const val NOBODY_TO_TELL = "Guardian has nobody to tell. Add someone so it can call for help."

        const val CANNOT_READ_CONTACTS =
            "Guardian cannot read your emergency contacts, so it has nobody to tell. Open Who to tell."
        const val NEVER_TESTED = "The alarm has not been tested yet"
        const val BUSY = "Guardian is dealing with a real alarm right now. Try again in a moment."
        const val NO_LOCATION = "Your alert will not say where you are."

        const val WHEN_TESTED = 1_753_705_920_000L

        val ALA = DispatchTarget("contact-ala", "Ala", DispatchChannel.SMS, "+48111222333")

        const val TAG_FINISH_SETUP = "home-finish-setup"
        const val TAG_SELF_TEST_NOTICE = "home-self-test-notice"
        const val TAG_TEST_ALARM = "home-test-alarm"
        const val TAG_RESUME = "home-resume"
        const val TAG_CONTACTS = "home-contacts"
        const val TAG_HISTORY = "home-history"
        const val TAG_SETTINGS = "home-settings"
    }
}
