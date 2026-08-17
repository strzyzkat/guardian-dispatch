package com.checkyoursenior.guardian.feature.countdown

import android.app.Application
import android.app.KeyguardManager
import android.view.WindowManager
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.emergency.countdown.CountdownPhase
import com.checkyoursenior.guardian.emergency.countdown.CountdownSession
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporter
import com.checkyoursenior.guardian.emergency.countdown.FalseAlarmReporterOwner
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(application = OwningApplication::class)
class CountdownActivityTest {
    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)
    private lateinit var controller: ActivityController<CountdownActivity>

    private val session = CountdownSession(scheduler, clock)

    private val application: OwningApplication
        get() = RuntimeEnvironment.getApplication() as OwningApplication

    @Before
    fun installSession() {
        (RuntimeEnvironment.getApplication() as? OwningApplication)?.install(session)
    }

    private fun launch(): CountdownActivity {
        controller = Robolectric.buildActivity(CountdownActivity::class.java)
        return controller.setup().get()
    }

    @After
    fun tearDown() {
        if (!::controller.isInitialized) return
        controller.close()
        Shadows.shadowOf(RuntimeEnvironment.getApplication().mainLooper).idle()
    }

    @Test
    fun the_activity_shows_over_the_keyguard_and_turns_the_screen_on() {
        session.start(INCIDENT)
        clock.runDueTasks()
        val activity = launch()

        val shadow = Shadows.shadowOf(activity)
        assertTrue("showWhenLocked was never set", shadow.showWhenLocked)
        assertTrue("turnScreenOn was never set", shadow.turnScreenOn)
    }

    @Test
    @Config(sdk = [26])
    @Suppress("DEPRECATION")
    fun on_API_26_the_same_thing_is_said_with_window_flags() {
        session.start(INCIDENT)
        clock.runDueTasks()
        val activity = launch()

        val flags = activity.window.attributes.flags
        assertNotEquals(
            "FLAG_SHOW_WHEN_LOCKED is missing on API 26",
            0,
            flags and WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
        )
        assertNotEquals(
            "FLAG_TURN_SCREEN_ON is missing on API 26",
            0,
            flags and WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
        )
    }

    @Test
    fun the_screen_is_held_on_for_as_long_as_the_countdown_is_up() {
        session.start(INCIDENT)
        clock.runDueTasks()
        val activity = launch()

        val flags = activity.window.attributes.flags
        assertNotEquals(
            "FLAG_KEEP_SCREEN_ON is missing: the countdown would dim under the user",
            0,
            flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        )
    }

    @Test
    fun the_keyguard_is_never_dismissed_because_that_would_put_a_pin_pad_over_the_button() {
        val keyguard = RuntimeEnvironment.getApplication().getSystemService(KeyguardManager::class.java)
        Shadows.shadowOf(keyguard).setKeyguardLocked(true)
        session.start(INCIDENT)
        clock.runDueTasks()

        launch()

        assertTrue("the countdown dismissed the keyguard", keyguard.isKeyguardLocked)
    }

    @Test
    fun back_does_not_dismiss_the_countdown() {
        session.start(INCIDENT)
        clock.runDueTasks()
        val activity = launch()

        activity.onBackPressedDispatcher.onBackPressed()

        assertFalse("back finished the countdown", activity.isFinishing)
        assertEquals(CountdownPhase.COUNTING, session.state.value.phase)
    }

    @Test
    fun the_screen_stays_up_after_the_alert_goes_out_so_it_can_be_retracted() {
        session.start(INCIDENT)
        clock.runDueTasks()
        val activity = launch()

        clock.advanceBySeconds(30.0)
        recompose()

        assertEquals(CountdownPhase.OPEN, session.state.value.phase)
        assertFalse("the retract button went away with the countdown", activity.isFinishing)
    }

    @Test
    fun a_cancelled_countdown_asks_before_it_goes() {
        session.start(INCIDENT)
        clock.runDueTasks()
        val activity = launch()

        session.cancel()
        clock.runDueTasks()
        recompose()

        assertFalse("the question needs a window to be asked in", activity.isFinishing)
    }

    @Test
    fun an_incident_that_reached_the_open_window_is_not_asked_about() {
        session.start(INCIDENT)
        clock.runDueTasks()
        val activity = launch()
        clock.advanceBySeconds(30.0)
        recompose()

        session.cancel()
        clock.runDueTasks()
        recompose()

        assertEquals(CountdownPhase.IDLE, session.state.value.phase)
        assertTrue("a retraction names its own answer, so nothing is asked", activity.isFinishing)
        assertEquals(emptyList<Pair<String, String>>(), application.answers)
    }

    @Test
    @Config(application = Application::class)
    fun an_activity_launched_with_no_session_finishes_instead_of_showing_a_dead_button() {
        controller = Robolectric.buildActivity(CountdownActivity::class.java)
        val activity = controller.setup().get()

        assertTrue(activity.isFinishing)
    }

    private fun recompose() {
        Shadows.shadowOf(RuntimeEnvironment.getApplication().mainLooper)
            .idleFor(Duration.ofMillis(FRAME_BUDGET_MILLIS))
    }

    private companion object {
        const val INCIDENT = "incident-1"

        const val FRAME_BUDGET_MILLIS = 100L
    }
}

class OwningApplication : Application(), CountdownSessionOwner, FalseAlarmReporterOwner {
    private var installed: CountdownSession? = null

    override val countdownSession: CountdownSession
        get() = checkNotNull(installed) { "no session installed" }

    val answers: MutableList<Pair<String, String>> = mutableListOf()

    override val falseAlarmReporter: FalseAlarmReporter = object : FalseAlarmReporter {
        override fun onFalseAlarm(incidentId: String) {
            answers += incidentId to "FALSE_ALARM"
        }

        override fun onRealFall(incidentId: String) {
            answers += incidentId to "REAL_FALL"
        }
    }

    fun install(session: CountdownSession) {
        installed = session
    }

    fun clear() {
        installed = null
    }
}
