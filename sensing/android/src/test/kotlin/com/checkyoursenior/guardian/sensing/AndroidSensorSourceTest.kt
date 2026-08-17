package com.checkyoursenior.guardian.sensing

import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener2
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorAccuracy
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorRequest
import com.checkyoursenior.contract.SensorSourceError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import java.time.Duration

private const val MS = 1_000_000L
private const val S = 1_000_000_000L

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RecordingShadowSensorManager::class])
class AndroidSensorSourceTest {
    private lateinit var context: Context
    private lateinit var sensorManager: SensorManager
    private lateinit var handler: Handler
    private val clock = TestClock()
    private val listener = RecordingListener()

    @Before
    fun setUp() {
        RecordingShadowSensorManager.reset()
        context = RuntimeEnvironment.getApplication()
        sensorManager = context.getSystemService(SensorManager::class.java)
        handler = Handler(Looper.getMainLooper())
    }

    private fun installSensors(
        accelerometer: Sensor? = accelerometer(),
        gyroscope: Sensor? = gyroscope(),
        barometer: Sensor? = barometer(),
        stepDetector: Sensor? = null,
    ) {
        val shadow = sensorManager.shadow()
        listOfNotNull(accelerometer, gyroscope, barometer, stepDetector).forEach(shadow::addSensor)
    }

    private fun installed(type: Int): Sensor = checkNotNull(sensorManager.getDefaultSensor(type)) {
        "sensor type $type was not installed by this test"
    }

    private fun source(): AndroidSensorSource {
        val inventory = SensorInventoryReader.read(context, sensorManager)
        return AndroidSensorSource(sensorManager, handler, clock, inventory)
    }

    private fun started(request: SensorRequest = SensorRequest()): AndroidSensorSource =
        source().also { it.start(request, listener) }

    private fun registeredListener(): SensorEventListener2 =
        sensorManager.shadow().listeners.first() as SensorEventListener2

    private fun deliver(
        channel: SensorChannel,
        timestampNanos: Long,
        vararg values: Float,
        accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    ) {
        registeredListener().onSensorChanged(
            sensorEvent(channel, timestampNanos, values, accuracy),
        )
    }

    private fun sensorEvent(
        channel: SensorChannel,
        timestampNanos: Long,
        values: FloatArray,
        accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    ): SensorEvent = SensorEventBuilder.newBuilder()
        .setSensor(installed(androidTypeOf(channel)))
        .setTimestamp(timestampNanos)
        .setAccuracy(accuracy)
        .setValues(values)
        .build()

    private fun lastAccelRegistration() =
        RecordingShadowSensorManager.lastRegistrationFor(Sensor.TYPE_ACCELEROMETER)

    @Test
    fun starting_registers_vigilant_with_the_documented_arguments() {
        installSensors(stepDetector = stepDetector())
        shadowOf(context as android.app.Application)
            .grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        started()

        assertEquals(
            RecordingShadowSensorManager.Registration(Sensor.TYPE_ACCELEROMETER, 10_000, 1_000_000, true),
            lastAccelRegistration(),
        )
        assertEquals(
            RecordingShadowSensorManager.Registration(Sensor.TYPE_PRESSURE, 1_000_000, 1_000_000, true),
            RecordingShadowSensorManager.lastRegistrationFor(Sensor.TYPE_PRESSURE),
        )
        assertTrue(RecordingShadowSensorManager.registrations.all { it.onHandler })
    }

    @Test
    fun the_gyroscope_is_registered_only_once_armed_and_dropped_again_after() {
        installSensors()
        val source = started()

        assertTrue(RecordingShadowSensorManager.registrationsFor(Sensor.TYPE_GYROSCOPE).isEmpty())

        source.requestTier(SamplingTier.ARMED)
        registeredListener().onFlushCompleted(installed(Sensor.TYPE_ACCELEROMETER))

        assertEquals(
            RecordingShadowSensorManager.Registration(Sensor.TYPE_GYROSCOPE, 0, 0, true),
            RecordingShadowSensorManager.lastRegistrationFor(Sensor.TYPE_GYROSCOPE),
        )

        source.requestTier(SamplingTier.VIGILANT)

        assertTrue(RecordingShadowSensorManager.unregistrations.contains(Sensor.TYPE_GYROSCOPE))
    }

    @Test
    fun dormant_unregisters_the_accelerometer_and_leaves_the_barometer_slow() {
        installSensors()
        val source = started()

        source.requestTier(SamplingTier.DORMANT)

        assertTrue(RecordingShadowSensorManager.unregistrations.contains(Sensor.TYPE_ACCELEROMETER))
        assertEquals(
            5_000_000,
            RecordingShadowSensorManager.lastRegistrationFor(Sensor.TYPE_PRESSURE)?.samplingPeriodUs,
        )
    }

    @Test
    fun requesting_the_tier_we_are_already_in_touches_nothing() {
        installSensors()
        val source = started()
        val before = RecordingShadowSensorManager.registrations.size

        source.requestTier(SamplingTier.VIGILANT)

        assertEquals(before, RecordingShadowSensorManager.registrations.size)
        assertEquals(0, RecordingShadowSensorManager.flushCount)
    }

    @Test
    fun a_rate_change_unregisters_before_it_registers() {
        installSensors()
        val source = started()

        source.requestTier(SamplingTier.ARMED)
        registeredListener().onFlushCompleted(installed(Sensor.TYPE_ACCELEROMETER))

        assertTrue(RecordingShadowSensorManager.unregistrations.contains(Sensor.TYPE_ACCELEROMETER))
        assertEquals(0, lastAccelRegistration()?.samplingPeriodUs)
        assertEquals(0, lastAccelRegistration()?.maxReportLatencyUs)
    }

    @Test
    fun escalating_flushes_the_fifo_before_it_re_registers() {
        installSensors()
        val source = started()
        val registrationsBefore = RecordingShadowSensorManager.registrations.size

        source.requestTier(SamplingTier.ARMED)

        assertEquals(1, RecordingShadowSensorManager.flushCount)
        assertEquals(registrationsBefore, RecordingShadowSensorManager.registrations.size)
        assertEquals(SamplingTier.ARMED, source.currentTier)

        registeredListener().onFlushCompleted(installed(Sensor.TYPE_ACCELEROMETER))

        assertEquals(0, lastAccelRegistration()?.samplingPeriodUs)
    }

    @Test
    fun a_device_that_refuses_to_flush_escalates_immediately_instead_of_stalling() {
        installSensors()
        RecordingShadowSensorManager.flushSupported = false
        val source = started()

        source.requestTier(SamplingTier.ARMED)

        assertEquals(0, lastAccelRegistration()?.samplingPeriodUs)
    }

    @Test
    fun an_unbatched_device_escalates_without_flushing_at_all() {
        installSensors(accelerometer = accelerometer(fifoMaxEventCount = 0))
        val source = started()
        assertEquals(20_000, lastAccelRegistration()?.samplingPeriodUs)

        source.requestTier(SamplingTier.ARMED)

        assertEquals(0, RecordingShadowSensorManager.flushCount)
        assertEquals(0, lastAccelRegistration()?.samplingPeriodUs)
    }

    @Test
    fun a_flush_that_never_completes_still_escalates_inside_the_sixty_millisecond_budget() {
        installSensors()
        val source = started()

        source.requestTier(SamplingTier.ARMED)
        assertEquals(10_000, lastAccelRegistration()?.samplingPeriodUs)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(30))

        assertEquals(0, lastAccelRegistration()?.samplingPeriodUs)
    }

    @Test
    fun de_escalating_does_not_flush() {
        installSensors()
        val source = started()
        source.requestTier(SamplingTier.ARMED)
        registeredListener().onFlushCompleted(installed(Sensor.TYPE_ACCELEROMETER))
        val flushesAfterEscalation = RecordingShadowSensorManager.flushCount

        source.requestTier(SamplingTier.VIGILANT)

        assertEquals(flushesAfterEscalation, RecordingShadowSensorManager.flushCount)
        assertEquals(10_000, lastAccelRegistration()?.samplingPeriodUs)
    }

    @Test
    fun a_second_escalation_after_a_completed_one_does_not_leave_a_stale_guard_armed() {
        installSensors()
        val source = started()

        source.requestTier(SamplingTier.ARMED)
        registeredListener().onFlushCompleted(installed(Sensor.TYPE_ACCELEROMETER))
        source.requestTier(SamplingTier.VIGILANT)
        val registrations = RecordingShadowSensorManager.registrations.size

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))

        assertEquals(registrations, RecordingShadowSensorManager.registrations.size)
        assertEquals(SamplingTier.VIGILANT, source.currentTier)
    }

    private fun escalate(
        source: AndroidSensorSource,
        registrationDelayNanos: Long,
        armedPeriodNanos: Long,
        armedSamples: Int = 4,
    ) {
        var timestampNanos = 0L
        repeat(4) {
            deliver(SensorChannel.ACCELEROMETER, timestampNanos, 0f, 0f, 9.80665f)
            timestampNanos += 10 * MS
            clock.advanceNanos(10 * MS)
        }

        source.requestTier(SamplingTier.ARMED)
        registeredListener().onFlushCompleted(installed(Sensor.TYPE_ACCELEROMETER))

        clock.advanceNanos(registrationDelayNanos)
        timestampNanos += registrationDelayNanos
        repeat(armedSamples) {
            deliver(SensorChannel.ACCELEROMETER, timestampNanos, 0f, 0f, 9.80665f)
            timestampNanos += armedPeriodNanos
            clock.advanceNanos(armedPeriodNanos)
        }
    }

    @Test
    fun the_escalation_clock_runs_from_the_request_to_the_first_genuinely_faster_sample() {
        installSensors()
        val source = started()

        escalate(source, registrationDelayNanos = 18 * MS, armedPeriodNanos = 5 * MS)

        val diagnostics = source.diagnostics()
        assertEquals(23 * MS, diagnostics.lastEscalationLatencyNanos)
        assertEquals(23 * MS, diagnostics.p95EscalationLatencyNanos)
        assertEquals(1L, diagnostics.escalationsObserved)
        assertEquals(0L, diagnostics.escalationsNotObserved)
    }

    @Test
    fun a_device_that_never_speeds_up_is_counted_as_such_rather_than_timed() {
        installSensors()
        val source = started()

        escalate(source, registrationDelayNanos = 18 * MS, armedPeriodNanos = 10 * MS)
        source.requestTier(SamplingTier.VIGILANT)

        val diagnostics = source.diagnostics()
        assertEquals(EscalationLatencyLog.UNMEASURED, diagnostics.lastEscalationLatencyNanos)
        assertEquals(0L, diagnostics.escalationsObserved)
        assertEquals(1L, diagnostics.escalationsNotObserved)
    }

    @Test
    fun a_device_already_running_fast_in_vigilant_is_not_watched_at_all() {
        installSensors()
        val source = started(SensorRequest(vigilantRateHz = 200))

        escalate(source, registrationDelayNanos = 18 * MS, armedPeriodNanos = 5 * MS)
        source.requestTier(SamplingTier.VIGILANT)

        val diagnostics = source.diagnostics()
        assertEquals(0L, diagnostics.escalationsObserved)
        assertEquals(0L, diagnostics.escalationsNotObserved)
    }

    @Test
    fun a_slow_escalation_is_visible_against_the_sixty_millisecond_budget() {
        installSensors()
        val source = started()

        escalate(source, registrationDelayNanos = 120 * MS, armedPeriodNanos = 5 * MS)

        assertTrue(
            source.diagnostics().p95EscalationLatencyNanos >
                AndroidSensorSource.ESCALATION_BUDGET_NANOS,
        )
    }

    @Test
    fun stopping_mid_escalation_is_not_recorded_as_a_hardware_fault() {
        installSensors()
        val source = started()
        repeat(4) {
            deliver(SensorChannel.ACCELEROMETER, it * 10L * MS, 0f, 0f, 9.80665f)
            clock.advanceNanos(10 * MS)
        }
        source.requestTier(SamplingTier.ARMED)

        source.stop()

        assertEquals(0L, source.diagnostics().escalationsNotObserved)
    }

    @Test
    fun a_missing_accelerometer_is_reported_because_there_is_no_detector_without_one() {
        installSensors(accelerometer = null)

        started()

        assertEquals(listOf(SensorSourceError.SENSOR_UNAVAILABLE), listener.errors)
    }

    @Test
    fun a_missing_barometer_is_silent_because_the_engine_renormalises_around_it() {
        installSensors(barometer = null)

        val source = started()

        assertTrue(listener.errors.isEmpty())
        assertTrue(RecordingShadowSensorManager.registrationsFor(Sensor.TYPE_PRESSURE).isEmpty())
        assertNull(source.profile.spec(SensorChannel.PRESSURE))
        assertTrue(source.profile.has(SensorChannel.ACCELEROMETER))
    }

    @Test
    fun a_permission_revoked_under_a_running_service_is_reported_not_thrown() {
        installSensors()
        RecordingShadowSensorManager.registrationDenial = SecurityException("revoked")

        started()

        assertTrue(listener.errors.contains(SensorSourceError.PERMISSION_DENIED))
    }

    @Test
    fun samples_are_normalised_onto_the_reference_clock_and_carry_their_accuracy() {
        installSensors()
        clock.setNanos(3_600 * S)
        started()

        deliver(SensorChannel.ACCELEROMETER, timestampNanos = 0L, 0f, 0f, 9.80665f)
        clock.advanceNanos(10 * MS)
        deliver(
            SensorChannel.ACCELEROMETER,
            timestampNanos = 10 * MS,
            0f,
            0f,
            9.80665f,
            accuracy = SensorManager.SENSOR_STATUS_ACCURACY_LOW,
        )

        val accel = listener.samplesOn(SensorChannel.ACCELEROMETER)
        assertEquals(3_600 * S, accel[0].timestampNanos)
        assertEquals(3_600 * S + 10 * MS, accel[1].timestampNanos)
        assertEquals(SensorAccuracy.HIGH, accel[0].accuracy)
        assertEquals(SensorAccuracy.LOW, accel[1].accuracy)
        assertEquals(1f, accel[0].magnitudeG, 0.001f)
    }

    @Test
    fun a_pressure_sample_carries_only_v0_and_does_not_read_past_its_values_array() {
        installSensors()
        started()

        deliver(SensorChannel.PRESSURE, timestampNanos = 1 * S, 1013.25f)

        val pressure = listener.samplesOn(SensorChannel.PRESSURE).single()
        assertEquals(1013.25f, pressure.v0, 0.001f)
        assertEquals(0f, pressure.v1, 0f)
        assertEquals(0f, pressure.v2, 0f)
    }

    @Test
    fun accuracy_changes_are_forwarded_with_their_channel() {
        installSensors()
        started()

        registeredListener()
            .onAccuracyChanged(installed(Sensor.TYPE_GYROSCOPE), SensorManager.SENSOR_STATUS_UNRELIABLE)

        assertEquals(
            listOf(SensorChannel.GYROSCOPE to SensorAccuracy.UNRELIABLE),
            listener.accuracies,
        )
    }

    @Test
    fun stop_unregisters_everything_and_nothing_arrives_afterwards() {
        installSensors()
        val source = started()
        val eventListener = registeredListener()
        deliver(SensorChannel.ACCELEROMETER, 0L, 0f, 0f, 9.8f)

        source.stop()

        assertEquals(1, RecordingShadowSensorManager.unregisteredAll)
        clock.advanceNanos(10 * MS)
        eventListener.onSensorChanged(
            sensorEvent(SensorChannel.ACCELEROMETER, 10 * MS, floatArrayOf(0f, 0f, 9.8f)),
        )
        assertEquals(1, listener.samples.size)
    }

    @Test
    fun starting_twice_reconfigures_rather_than_stacking_registrations() {
        installSensors()
        val source = started()

        source.start(SensorRequest(vigilantRateHz = 50), listener)

        assertEquals(SamplingTier.VIGILANT, source.currentTier)
        assertEquals(20_000, lastAccelRegistration()?.samplingPeriodUs)
        assertTrue(RecordingShadowSensorManager.unregistrations.contains(Sensor.TYPE_ACCELEROMETER))
    }

    @Test
    fun the_factory_reads_the_inventory_from_the_context_it_is_given() {
        installSensors()

        val source = AndroidSensorSource.create(context, handler, clock)
        source.start(SensorRequest(), listener)

        assertTrue(source.profile.has(SensorChannel.ACCELEROMETER))
        assertEquals(10_000, lastAccelRegistration()?.samplingPeriodUs)
    }

    @Test
    fun diagnostics_report_the_measured_rate_and_the_wakeup_count() {
        installSensors()
        val source = started()

        clock.setNanos(2 * S)
        repeat(100) {
            clock.advanceNanos(1_000L)
            deliver(SensorChannel.ACCELEROMETER, it * 10 * MS, 0f, 0f, 9.80665f)
        }

        val diagnostics = source.diagnostics()
        assertEquals(1L, diagnostics.batchDeliveries)
        assertEquals(100L, diagnostics.samplesDelivered)
        assertTrue(diagnostics.batchingEnabled)
        assertEquals(100f, diagnostics.achievedRateHz.getValue(SensorChannel.ACCELEROMETER), 1f)
    }

    @Test
    fun a_platform_that_caps_the_rate_says_so_once_rather_than_every_window() {
        installSensors()
        val source = started(SensorRequest(vigilantRateHz = 200))

        repeat(200) {
            clock.advanceNanos(20 * MS)
            deliver(SensorChannel.ACCELEROMETER, it * 20 * MS, 0f, 0f, 9.80665f)
        }

        assertEquals(listOf(SensorSourceError.RATE_NOT_ACHIEVABLE), listener.errors)
        assertEquals(50f, source.diagnostics().achievedRateHz.getValue(SensorChannel.ACCELEROMETER), 1f)
    }

    @Test
    fun a_rate_that_is_met_raises_nothing() {
        installSensors()
        started(SensorRequest(vigilantRateHz = 100))

        repeat(200) {
            clock.advanceNanos(10 * MS)
            deliver(SensorChannel.ACCELEROMETER, it * 10 * MS, 0f, 0f, 9.80665f)
        }

        assertTrue(listener.errors.isEmpty())
    }
}
