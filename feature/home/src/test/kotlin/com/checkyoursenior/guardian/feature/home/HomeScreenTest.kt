package com.checkyoursenior.guardian.feature.home

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.checkyoursenior.guardian.designsystem.GuardianTheme
import com.checkyoursenior.guardian.model.onboarding.SetupGap
import com.checkyoursenior.guardian.model.selftest.SelfTestBlocker
import com.checkyoursenior.guardian.service.MonitorDetail
import com.checkyoursenior.guardian.service.MonitorStatus
import com.checkyoursenior.guardian.service.MonitorUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var tested = 0
    private var resumed = 0
    private var setupFinished = 0
    private var contactsOpened = 0
    private var settingsOpened = 0
    private var historyOpened = 0

    private fun show(
        monitor: MonitorUiState,
        gaps: List<SetupGap> = emptyList(),
        lastSelfTestAtEpochMillis: Long? = null,
        drain: Double = Double.NaN,
        selfTestBlocker: SelfTestBlocker? = null,
        contacts: ContactsKnowledge = ContactsKnowledge.SOME,
    ) {
        val state = HomeState.from(monitor, gaps, lastSelfTestAtEpochMillis, drain, contacts)
        compose.setContent {
            GuardianTheme {
                HomeScreen(
                    state = state,
                    selfTestBlocker = selfTestBlocker,
                    onTestAlarm = { tested++ },
                    onResume = { resumed++ },
                    onFinishSetup = { setupFinished++ },
                    onManageContacts = { contactsOpened++ },
                    onHistory = { historyOpened++ },
                    onSettings = { settingsOpened++ },
                )
            }
        }
    }

    @Test
    fun `the green row says it in words and in an icon, not only in a colour`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        compose.onNodeWithText("Guardian is watching").assertIsDisplayed()
        compose.onNodeWithContentDescription("Watching").assertIsDisplayed()
    }

    @Test
    fun `a broken phone is red, and says what a person can do about it`() {
        show(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.PERMISSION_REVOKED))

        compose.onNodeWithText("Guardian is NOT watching").assertIsDisplayed()
        compose.onNodeWithText("Guardian lost a permission it needs. Please grant it again.").assertIsDisplayed()
    }

    @Test
    fun `a flag that did not reach disk is amber, and says what to do after a restart`() {
        show(MonitorUiState(MonitorStatus.DEGRADED, MonitorDetail.ENABLED_FLAG_NOT_SAVED))

        compose.onNodeWithText("Watching, but not at full strength").assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian is watching now, but could not save that setting. " +
                "If you switch this phone off, open Guardian again afterwards.",
        ).assertIsDisplayed()
    }

    @Test
    fun `R26 an unreadable table and an empty one do not say the same thing`() {
        show(MonitorUiState(MonitorStatus.MONITORING), contacts = ContactsKnowledge.UNREADABLE)

        compose.onNodeWithText(
            "Guardian cannot read your emergency contacts, so it has nobody to tell. Open Who to tell.",
        ).assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian has nobody to tell. Add someone so it can call for help.",
        ).assertDoesNotExist()
    }

    @Test
    fun `R26 a contact list somebody emptied is still told how to fix it`() {
        show(MonitorUiState(MonitorStatus.MONITORING), contacts = ContactsKnowledge.NONE)

        compose.onNodeWithText(
            "Guardian has nobody to tell. Add someone so it can call for help.",
        ).assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian cannot read your emergency contacts, so it has nobody to tell. Open Who to tell.",
        ).assertDoesNotExist()
    }

    @Test
    fun `a skipped permission shows amber, and says what the alert will be missing`() {
        show(MonitorUiState(MonitorStatus.MONITORING), gaps = listOf(SetupGap.NO_LOCATION_IN_ALERT))

        compose.onNodeWithText("Watching, but not at full strength").assertIsDisplayed()
        compose.onNodeWithText("Your alert will not say where you are.").assertIsDisplayed()
    }

    @Test
    fun `the green row carries the last check and the battery estimate`() {
        show(MonitorUiState(MonitorStatus.MONITORING), lastSelfTestAtEpochMillis = WHEN_TESTED, drain = 1.4)

        compose.onNodeWithText("About 1.4% of the battery an hour").assertIsDisplayed()
    }

    @Test
    fun `a phone that has never been tested says so`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        compose.onNodeWithText("The alarm has not been tested yet").assertIsDisplayed()
        compose.onNodeWithText("Battery use not measured yet").assertIsDisplayed()
    }

    @Test
    fun `the test button is there and works`() {
        show(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER))

        compose.onNodeWithTag(TAG_TEST_ALARM).performClick()

        assertEquals(1, tested)
    }

    @Test
    fun `the grey row offers the one thing it is for`() {
        show(MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER))

        compose.onNodeWithText("Paused by you").assertIsDisplayed()
        compose.onNodeWithText("Tap to resume").assertIsDisplayed()
        compose.onNodeWithTag(TAG_RESUME).performClick()

        assertEquals(1, resumed)
    }

    @Test
    fun `a watching phone is not offered a way to resume`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        compose.onNodeWithTag(TAG_RESUME).assertDoesNotExist()
    }

    @Test
    fun `a phone with nothing skipped is not nagged to finish setting up`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        compose.onNodeWithTag(TAG_FINISH_SETUP).assertDoesNotExist()
    }

    @Test
    fun `a broken phone is still offered the way back into setup`() {
        show(
            MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER),
            gaps = listOf(SetupGap.MAY_BE_KILLED),
        )

        compose.onNodeWithTag(TAG_FINISH_SETUP).performClick()

        assertEquals(1, setupFinished)
    }

    @Test
    fun `home is the way to the people Guardian tells`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        compose.onNodeWithTag(TAG_CONTACTS).performClick()

        assertEquals(1, contactsOpened)
    }

    @Test
    fun `a phone that is not watching can still be told who to tell`() {
        show(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER))

        compose.onNodeWithTag(TAG_CONTACTS).assertIsDisplayed()
    }

    @Test
    fun `home is the way to settings, on every row`() {
        show(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER))

        compose.onNodeWithTag(TAG_SETTINGS).performClick()

        assertEquals(1, settingsOpened)
    }

    @Test
    fun `home is the way to what has happened, on every row`() {
        show(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER))

        compose.onNodeWithTag(TAG_HISTORY).performScrollTo().performClick()

        assertEquals(1, historyOpened)
    }

    @Test
    fun `the status card announces itself when it changes, politely`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        assertEquals(
            LiveRegionMode.Polite,
            compose.onNodeWithTag(TAG_STATUS_CARD).fetchSemanticsNode()
                .config[SemanticsProperties.LiveRegion],
        )
    }

    @Test
    fun `the announcement carries the reason, not only the headline`() {
        show(MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.PERMISSION_REVOKED))

        val announced = compose.onNodeWithTag(TAG_STATUS_CARD).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString(" ") { it.text }

        assertTrue("expected the reason in \"$announced\"", announced.contains("Please grant it again"))
    }

    @Test
    fun `the history button says what it opens`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        compose.onNodeWithTag(TAG_HISTORY).assert(hasText("What has happened"))
    }

    @Test
    fun `a drill that cannot run says why, on the screen it was asked from`() {
        show(
            MonitorUiState(MonitorStatus.PAUSED, MonitorDetail.PAUSED_BY_USER),
            selfTestBlocker = SelfTestBlocker.NOT_MONITORING,
        )

        compose.onNodeWithText("Guardian is not watching at the moment, so there is nothing to test.")
            .assertIsDisplayed()
    }

    @Test
    fun `a phone with no sensor to test says that instead`() {
        show(
            MonitorUiState(MonitorStatus.PROBLEM, MonitorDetail.NO_ACCELEROMETER),
            selfTestBlocker = SelfTestBlocker.NO_SENSORS,
        )

        compose.onNodeWithText("This phone has no movement sensor, so there is nothing to test.")
            .assertIsDisplayed()
    }

    @Test
    fun `a real alarm in progress is not competed with`() {
        show(MonitorUiState(MonitorStatus.MONITORING), selfTestBlocker = SelfTestBlocker.INCIDENT_IN_PROGRESS)

        compose.onNodeWithText("Guardian is dealing with a real alarm right now. Try again in a moment.")
            .assertIsDisplayed()
    }

    @Test
    fun `R27 a drill refused by an unreadable table does not tell the person to add a contact`() {
        show(MonitorUiState(MonitorStatus.MONITORING), selfTestBlocker = SelfTestBlocker.CONTACTS_UNREADABLE)

        compose.onNodeWithText(
            "Guardian cannot read your emergency contacts, so it has nobody to send a test message to.",
        ).assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian has nobody to send a test message to. Add an emergency contact, then try again.",
        ).assertDoesNotExist()
    }

    @Test
    fun `R27 a drill refused by an empty contact list is still told how to fix it`() {
        show(MonitorUiState(MonitorStatus.MONITORING), selfTestBlocker = SelfTestBlocker.NO_CONTACTS)

        compose.onNodeWithText(
            "Guardian has nobody to send a test message to. Add an emergency contact, then try again.",
        ).assertIsDisplayed()
        compose.onNodeWithText(
            "Guardian cannot read your emergency contacts, so it has nobody to send a test message to.",
        ).assertDoesNotExist()
    }

    @Test
    fun `a phone that has not been refused a drill shows no notice`() {
        show(MonitorUiState(MonitorStatus.MONITORING))

        compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).assertDoesNotExist()
    }

    @Test
    fun `the notice announces itself politely`() {
        show(MonitorUiState(MonitorStatus.MONITORING), selfTestBlocker = SelfTestBlocker.INCIDENT_IN_PROGRESS)

        assertEquals(
            LiveRegionMode.Polite,
            compose.onNodeWithTag(TAG_SELF_TEST_NOTICE).fetchSemanticsNode()
                .config[SemanticsProperties.LiveRegion],
        )
    }

    private companion object {
        const val WHEN_TESTED = 1_753_705_920_000L
    }
}
