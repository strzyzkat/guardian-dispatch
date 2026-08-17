package com.checkyoursenior.guardian.test

import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.guardian.emergency.countdown.CountdownSessionOwner
import com.checkyoursenior.guardian.engine.detection.signal
import com.checkyoursenior.guardian.sensing.injection.SensorInjection
import com.checkyoursenior.guardian.sensing.injection.SensorInjectionSource
import com.checkyoursenior.guardian.service.MonitorControllerOwner
import com.checkyoursenior.guardian.service.MonitoringService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InjectedFallEndToEndTest {
    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        android.Manifest.permission.POST_NOTIFICATIONS,
        android.Manifest.permission.ACTIVITY_RECOGNITION,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val session get() = (context.applicationContext as CountdownSessionOwner).countdownSession
    private val controller get() = (context.applicationContext as MonitorControllerOwner).monitorController

    private val playback = HandlerThread("trace-playback").apply { start() }

    @After
    fun cancelAndStopInjecting() {
        session.cancel()
        SensorInjection.reset()
        controller.restart()
        playback.quitSafely()
    }

    @Test
    fun an_injected_fall_trace_reaches_the_countdown_through_the_whole_app() {
        SensorInjection.enabled = true
        context.startForegroundService(MonitoringService.startIntent(context))
        controller.restart()

        val source = awaitInjectedSource()
        assertNotNull(
            "the engine is not reading from injection, so nothing below plays through the app",
            source,
        )

        play(vector3HumanFall(), requireNotNull(source))

        val counting = runBlocking {
            withTimeoutOrNull(PLAYBACK_TIMEOUT_MILLIS) {
                session.state.first { it.isCounting }
            }
        }

        assertNotNull(
            "a whole human-fall trace went through the real engine and no countdown started. " +
                "The engine saw tiers ${requireNotNull(source).requestedTiers}",
            counting,
        )
        assertNotNull("the countdown is counting for no incident", counting?.incidentId)
        assertTrue(
            "the engine never asked for ARMED, so the tier ladder did not run: " +
                "${requireNotNull(source).requestedTiers}",
            SamplingTier.ARMED in requireNotNull(source).requestedTiers,
        )
    }

    @Test
    fun an_injected_device_drop_reaches_no_countdown_through_the_whole_app() {
        SensorInjection.enabled = true
        context.startForegroundService(MonitoringService.startIntent(context))
        controller.restart()

        val source = awaitInjectedSource()
        assertNotNull("the engine is not reading from injection, so nothing below is exercising the engine", source)

        val trace = deviceDropOnTile()
        play(trace, requireNotNull(source))

        val counting = runBlocking {
            withTimeoutOrNull(dropWatchMillis(trace)) { session.state.first { it.isCounting } }
        }

        assertNull(
            "a dropped phone raised a countdown." +
            counting,
        )
    }

    private fun play(trace: List<ImuSample>, source: SensorInjectionSource) {
        val base = SystemClock.elapsedRealtimeNanos()
        val handler = Handler(playback.looper)
        trace.groupBy { it.timestampNanos / NANOS_PER_MILLI / SLICE_MILLIS }
            .forEach { (slice, samples) ->
                val shifted = samples.map { it.copy(timestampNanos = base + it.timestampNanos) }
                handler.postDelayed({ source.injectAll(shifted) }, slice * SLICE_MILLIS)
            }
    }

    private fun deviceDropOnTile(): List<ImuSample> =
        signal(rateHz = 2_000, accelNoiseG = 0.002f) {
            rest(seconds = 1.0)
            freefall(millis = 450, minG = 0.05f)
            impact(peakG = 200f, pulseMillis = 4, reboundPeaks = 2, reboundDecay = 0.07f, tailMillis = 300)
            tilt(degrees = 90f, overMillis = 150)
            still(seconds = 17.0, respirationG = 0f)
        }

    private fun dropWatchMillis(trace: List<ImuSample>): Long =
        trace.last().timestampNanos / NANOS_PER_MILLI + TAIL_MARGIN_MILLIS

    private fun awaitInjectedSource() = runBlocking {
        withTimeoutOrNull(START_TIMEOUT_MILLIS) {
            var found = SensorInjection.active
            while (found == null) {
                kotlinx.coroutines.delay(POLL_MILLIS)
                found = SensorInjection.active
            }
            found
        }
    }

    private fun vector3HumanFall(): List<ImuSample> =
        signal(rateHz = 100, accelNoiseG = 0.004f) {
            rest(seconds = 2.0)
            gait(seconds = 4.0, cadenceHz = 1.8, amplitudeG = 0.12f)
            freefall(millis = 320, minG = 0.45f)
            impact(peakG = 4.2f, pulseMillis = 58, tailMillis = 100)
            tilt(degrees = 85f, overMillis = 400)
            descend(metres = 1.1f, overMillis = 700)
            still(seconds = 20.0, respirationG = 0.01f)
        }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val START_TIMEOUT_MILLIS = 20_000L
        const val POLL_MILLIS = 50L

        const val PLAYBACK_TIMEOUT_MILLIS = 60_000L

        const val TAIL_MARGIN_MILLIS = 5_000L

        const val SLICE_MILLIS = 100L
    }
}
