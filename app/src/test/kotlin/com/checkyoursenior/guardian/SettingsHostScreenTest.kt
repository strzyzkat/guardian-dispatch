package com.checkyoursenior.guardian

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.service.AlarmSettings
import com.checkyoursenior.guardian.service.AppLanguage
import com.checkyoursenior.guardian.service.WipeReport
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class SettingsHostScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val sensitivity = RecordingSensitivitySettingsStore()
    private val alarm = RecordingAlarmSettings()
    private val dormancy = RecordingDormancySettings()
    private var language = RecordingLanguageSettings()

    private var report = WipeReport(database = true, traces = true, preferences = true)
    private var wipes = 0

    private fun show() {
        compose.setContent {
            SettingsHost(
                sensitivity = sensitivity,
                alarm = alarm,
                language = language,
                dormancy = dormancy,
                wipe = {
                    wipes++
                    report
                },
                onDiagnostics = {},
                onDone = {},
            )
        }
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    @Test
    fun `the settings shown are the ones the stores answer`() {
        sensitivity.profile = SensitivityProfile.FRAIL
        alarm.countdownAnswer = 60
        alarm.volumeAnswer = 30

        show()

        compose.onNodeWithTag("settings-sensitivity-FRAIL").assertIsSelected()
        compose.onNodeWithTag("settings-countdown-60").assertIsSelected()
        compose.onNodeWithTag("settings-volume-QUIET").assertIsSelected()
    }

    @Test
    fun `a chosen sensitivity is written to the store`() {
        show()

        tap("settings-sensitivity-HIGH")

        assertEquals(SensitivityProfile.HIGH, sensitivity.profile)
    }

    @Test
    fun `a chosen length is written as the number of seconds`() {
        show()

        tap("settings-countdown-20")

        assertEquals(listOf("countdown" to 20), alarm.writes)
    }

    @Test
    fun `a chosen volume is written as a percentage, not as a position`() {
        show()

        tap("settings-volume-MEDIUM")

        assertEquals(listOf("volume" to 60), alarm.writes)
    }

    @Test
    fun `a chosen language is written to the platform`() {
        show()

        tap("settings-language-POLISH")

        assertEquals(listOf(AppLanguage.POLISH), language.writes)
        compose.onNodeWithTag("settings-language-POLISH").assertIsSelected()
    }

    @Test
    fun `a language the phone cannot keep is not shown as kept`() {
        language = RecordingLanguageSettings().apply { answerAfterWrite = null }

        show()
        tap("settings-language-POLISH")

        assertEquals(listOf(AppLanguage.POLISH), language.writes)
        compose.onNodeWithTag("settings-language-SYSTEM").assertIsSelected()
    }

    @Test
    fun `a phone that cannot choose is told where its language comes from`() {
        language = RecordingLanguageSettings(canChoose = false)

        show()

        compose.onNodeWithTag("settings-language-follows-phone").performScrollTo().assertExists()
        compose.onNodeWithTag("settings-language-POLISH").assertDoesNotExist()
    }

    @Test
    fun `the battery switch is written the other way`() {
        show()

        tap("settings-dormancy")

        assertEquals(false, dormancy.dormantTierEnabled)
    }

    @Test
    fun `a choice the store will not keep is not shown as kept`() {
        alarm.countdownAnswer = 60
        alarm.answerAfterWrite = { AlarmSettings.DEFAULT_COUNTDOWN_SECONDS }

        show()
        compose.onNodeWithTag("settings-countdown-60").assertIsSelected()

        tap("settings-countdown-20")

        compose.onNodeWithTag("settings-countdown-30").assertIsSelected()
    }

    @Test
    fun `deleting everything runs the wipe once, after two taps`() {
        show()

        tap("settings-delete")
        assertEquals(0, wipes)

        tap("settings-delete-confirm")
        compose.waitForIdle()

        assertEquals(1, wipes)
    }

    @Test
    fun `what the wipe could not delete reaches the screen`() {
        report = WipeReport(database = true, traces = false, preferences = true)

        show()
        tap("settings-delete")
        tap("settings-delete-confirm")
        compose.waitForIdle()

        compose.onNodeWithTag("settings-wipe-result").assertExists()
    }

    @Test
    fun `the settings are read again once everything has been deleted`() {
        sensitivity.profile = SensitivityProfile.FRAIL
        alarm.countdownAnswer = 60

        show()
        compose.onNodeWithTag("settings-countdown-60").assertIsSelected()

        sensitivity.profile = SensitivityProfile.BALANCED
        alarm.countdownAnswer = 30
        tap("settings-delete")
        tap("settings-delete-confirm")
        compose.waitForIdle()

        compose.onNodeWithTag("settings-countdown-30").assertIsSelected()
    }

    @Test
    fun `a second wipe reads the settings again as well`() {
        report = WipeReport(database = true, traces = false, preferences = true)

        show()
        tap("settings-delete")
        tap("settings-delete-confirm")
        compose.waitForIdle()

        alarm.countdownAnswer = 20
        tap("settings-delete")
        tap("settings-delete-confirm")
        compose.waitForIdle()

        compose.onNodeWithTag("settings-countdown-20").assertIsSelected()
    }

    @Test
    fun `a sensitivity the disk refused is said to be temporary`() {
        sensitivity.writable = false

        show()
        tap("settings-sensitivity-HIGH")

        compose.onNodeWithTag("settings-not-saved").assertExists()
    }

    @Test
    fun `a countdown length the disk refused is said to be temporary`() {
        alarm.writable = false

        show()
        tap("settings-countdown-20")

        compose.onNodeWithTag("settings-not-saved").assertExists()
    }

    @Test
    fun `a volume the disk refused is said to be temporary`() {
        alarm.writable = false

        show()
        tap("settings-volume-QUIET")

        compose.onNodeWithTag("settings-not-saved").assertExists()
    }

    @Test
    fun `a dormancy switch the disk refused is said to be temporary`() {
        dormancy.writable = false

        show()
        tap("settings-dormancy")

        compose.onNodeWithTag("settings-not-saved").assertExists()
    }

    @Test
    fun `a write that reached disk is not reported`() {
        show()

        tap("settings-sensitivity-HIGH")

        compose.onNodeWithTag("settings-not-saved").assertDoesNotExist()
    }

    @Test
    fun `a later write that reached disk clears the sentence`() {
        sensitivity.writable = false

        show()
        tap("settings-sensitivity-HIGH")
        compose.onNodeWithTag("settings-not-saved").assertExists()

        sensitivity.writable = true
        tap("settings-sensitivity-LOW")

        compose.onNodeWithTag("settings-not-saved").assertDoesNotExist()
    }
}
