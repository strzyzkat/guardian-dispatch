package com.checkyoursenior.guardian.feature.settings

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.guardian.designsystem.GuardianTheme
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
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val sensitivities = mutableListOf<SensitivityProfile>()
    private val lengths = mutableListOf<Int>()
    private val volumes = mutableListOf<VolumeStep>()
    private val languages = mutableListOf<AppLanguage>()
    private val dormancies = mutableListOf<Boolean>()
    private var deletions = 0
    private var diagnosticsOpened = 0
    private var done = 0

    private fun show(state: SettingsState = aState()) {
        compose.setContent {
            GuardianTheme {
                SettingsScreen(
                    state = state,
                    onSensitivity = { sensitivities += it },
                    onCountdownSeconds = { lengths += it },
                    onVolume = { volumes += it },
                    onLanguage = { languages += it },
                    onDormancy = { dormancies += it },
                    onDeleteEverything = { deletions++ },
                    onDiagnostics = { diagnosticsOpened++ },
                    onDone = { done++ },
                )
            }
        }
    }

    @Test
    fun `the settings as they stand are the ones shown as chosen`() {
        show(aState(sensitivity = SensitivityProfile.FRAIL, seconds = 60, volume = VolumeStep.QUIET))

        compose.onNodeWithTag(sensitivityTag(SensitivityProfile.FRAIL)).assertIsSelected()
        compose.onNodeWithTag(countdownTag(60)).assertIsSelected()
        compose.onNodeWithTag(volumeTag(VolumeStep.QUIET)).assertIsSelected()
    }

    @Test
    fun `choosing a sensitivity reports it`() {
        show()

        tap(sensitivityTag(SensitivityProfile.HIGH))

        assertEquals(listOf(SensitivityProfile.HIGH), sensitivities)
    }

    @Test
    fun `the lengths offered are the ones the store accepts`() {
        show()

        AlarmSettings.COUNTDOWN_SECONDS.forEach { seconds ->
            tap(countdownTag(seconds))
        }

        assertEquals(AlarmSettings.COUNTDOWN_SECONDS, lengths)
    }

    @Test
    fun `choosing a volume reports the step`() {
        show()

        tap(volumeTag(VolumeStep.MEDIUM))

        assertEquals(listOf(VolumeStep.MEDIUM), volumes)
    }

    @Test
    fun `choosing a language reports it`() {
        show()

        tap(languageTag(AppLanguage.POLISH))

        assertEquals(listOf(AppLanguage.POLISH), languages)
    }

    @Test
    fun `the languages offered are the ones the app is written in`() {
        show()

        AppLanguage.entries.forEach { tap(languageTag(it)) }

        assertEquals(AppLanguage.entries, languages)
    }

    @Test
    fun `each language is named in itself`() {
        show()

        compose.onNodeWithText("English").assertExists()
        compose.onNodeWithText("Polski").assertExists()
    }

    @Test
    fun `a phone that cannot offer the choice explains itself instead`() {
        show(aState(languageChoosable = false))

        compose.onNodeWithTag(TAG_LANGUAGE_FOLLOWS_PHONE).performScrollTo().assertExists()
        AppLanguage.entries.forEach { compose.onNodeWithTag(languageTag(it)).assertDoesNotExist() }
        compose.onNodeWithTag(TAG_LANGUAGE_BODY).assertDoesNotExist()
    }

    @Test
    fun `the language row is drawn either way`() {
        show(aState(languageChoosable = true))
        compose.onNodeWithText("Language").assertExists()
    }

    @Test
    fun `the language row does not claim to apply later`() {
        show()

        compose.onNodeWithTag(TAG_LANGUAGE_BODY).performScrollTo().assertExists()
        compose.onNodeWithText("This changes Guardian only. The rest of the phone stays as it is.")
            .assertExists()
    }

    @Test
    fun `the language in force is the one shown as chosen`() {
        show(aState(language = AppLanguage.POLISH))

        compose.onNodeWithTag(languageTag(AppLanguage.POLISH)).assertIsSelected()
    }

    @Test
    fun `the battery switch reports the other way`() {
        show(aState(dormancy = true))

        tap(TAG_DORMANCY)

        assertEquals(listOf(false), dormancies)
    }

    @Test
    fun `deleting everything takes exactly two taps`() {
        show()

        tap(TAG_DELETE)
        assertEquals("the first tap must not delete anything", 0, deletions)

        tap(TAG_DELETE_CONFIRM)
        assertEquals(1, deletions)
    }

    @Test
    fun `the confirming tap is offered only after the warning`() {
        show()

        compose.onNodeWithTag(TAG_DELETE_CONFIRM).assertDoesNotExist()
        compose.onNodeWithTag(TAG_DELETE_EXPLAIN).assertDoesNotExist()

        tap(TAG_DELETE)

        compose.onNodeWithTag(TAG_DELETE_EXPLAIN).assertExists()
        compose.onNodeWithTag(TAG_DELETE_CONFIRM).assertExists()
    }

    @Test
    fun `changing your mind deletes nothing and closes the warning`() {
        show()

        tap(TAG_DELETE)
        tap(TAG_DELETE_CANCEL)

        assertEquals(0, deletions)
        compose.onNodeWithTag(TAG_DELETE_CONFIRM).assertDoesNotExist()
    }

    @Test
    fun `a wipe that could not finish says so, in different words`() {
        show(aState(wipe = WipeReport(database = true, traces = false, preferences = true)))

        compose.onNodeWithTag(TAG_WIPE_RESULT).assertExists()
        compose.onNodeWithText("Some of it could not be deleted. Please try again.").assertExists()
    }

    @Test
    fun `a wipe that finished says that instead`() {
        show(aState(wipe = WipeReport(database = true, traces = true, preferences = true)))

        compose.onNodeWithText("Everything has been deleted. Guardian has stopped watching.").assertExists()
    }

    @Test
    fun `a wipe is not reported before one has been asked for`() {
        show()

        compose.onNodeWithTag(TAG_WIPE_RESULT).assertDoesNotExist()
    }

    @Test
    fun `a setting the disk refused is drawn as chosen, and said to be temporary`() {
        show(aState(sensitivity = SensitivityProfile.FRAIL, lastWriteRefused = true))

        compose.onNodeWithTag(sensitivityTag(SensitivityProfile.FRAIL)).performScrollTo().assertIsSelected()
        compose.onNodeWithTag(TAG_NOT_SAVED).assertExists()
        compose.onNodeWithText(
            "Guardian could not save that setting on this phone. It works now, but it will go back " +
                "to what it was when the phone is switched off.",
        ).assertExists()
    }

    @Test
    fun `a screen whose writes reached disk says nothing about them`() {
        show()

        compose.onNodeWithTag(TAG_NOT_SAVED).assertDoesNotExist()
    }

    @Test
    fun `the setting that is not immediate says when it applies, and the one that is says nothing`() {
        show()

        compose.onNodeWithTag(TAG_SENSITIVITY_EFFECT).assertExists()
        compose.onNodeWithTag("settings-countdown-effect").assertDoesNotExist()
    }

    @Test
    fun `the done button reports once`() {
        show()

        tap(TAG_DONE)

        assertEquals(1, done)
    }

    @Test
    fun `settings is the way to the diagnostics screen`() {
        show()

        tap(TAG_DIAGNOSTICS)

        assertEquals(1, diagnosticsOpened)
    }

    private fun tap(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    private fun aState(
        sensitivity: SensitivityProfile = SensitivityProfile.BALANCED,
        seconds: Int = AlarmSettings.DEFAULT_COUNTDOWN_SECONDS,
        volume: VolumeStep = VolumeStep.LOUD,
        language: AppLanguage = AppLanguage.SYSTEM,
        languageChoosable: Boolean = true,
        dormancy: Boolean = true,
        wipe: WipeReport? = null,
        lastWriteRefused: Boolean = false,
    ) = SettingsState(
        sensitivity,
        seconds,
        volume,
        language,
        languageChoosable,
        dormancy,
        wipe,
        lastWriteRefused,
    )
}
