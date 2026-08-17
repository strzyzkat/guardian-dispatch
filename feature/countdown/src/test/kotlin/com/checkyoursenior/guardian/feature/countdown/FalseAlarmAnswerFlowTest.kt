package com.checkyoursenior.guardian.feature.countdown

import android.app.Application
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporter
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporterOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = AnsweringApplication::class, qualifiers = "w411dp-h891dp")
class FalseAlarmAnswerFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<CountdownActivity>()

    private val app: AnsweringApplication
        get() = RuntimeEnvironment.getApplication() as AnsweringApplication

    private fun cancelACountdown() {
        app.session.start(INCIDENT)
        app.clock.runDueTasks()
        compose.waitForIdle()
        app.session.cancel()
        app.clock.runDueTasks()
        compose.waitForIdle()
    }

    @Test
    fun `yes reaches the reporter as a false alarm, for the incident that was cancelled`() {
        cancelACountdown()

        compose.onNodeWithTag(TAG_ANSWER_FALSE_ALARM).performClick()

        assertEquals(listOf(INCIDENT to "FALSE_ALARM"), app.answers)
    }

    @Test
    fun `no reaches the reporter as a real fall`() {
        cancelACountdown()

        compose.onNodeWithTag(TAG_ANSWER_REAL_FALL).performClick()

        assertEquals(listOf(INCIDENT to "REAL_FALL"), app.answers)
    }

    @Test
    fun `answering closes the window`() {
        cancelACountdown()

        compose.onNodeWithTag(TAG_ANSWER_FALSE_ALARM).performClick()
        compose.waitForIdle()

        assertTrue("the screen stayed up after it had been answered", compose.activity.isFinishing)
    }

    private companion object {
        const val INCIDENT = "incident-1"
    }
}

class AnsweringApplication : Application(), CountdownSessionOwner, FalseAlarmReporterOwner {
    val clock = VirtualClock()

    override val countdownSession = CountdownSession(VirtualScheduler(clock), clock)

    val session: CountdownSession get() = countdownSession

    val answers: MutableList<Pair<String, String>> = mutableListOf()

    override val falseAlarmReporter: FalseAlarmReporter = object : FalseAlarmReporter {
        override fun onFalseAlarm(incidentId: String) {
            answers += incidentId to "FALSE_ALARM"
        }

        override fun onRealFall(incidentId: String) {
            answers += incidentId to "REAL_FALL"
        }
    }
}
