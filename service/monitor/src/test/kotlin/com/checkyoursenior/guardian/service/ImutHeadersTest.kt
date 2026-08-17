package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.FallVerdict
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SensorSpec
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.model.incident.IncidentOutcome
import com.checkyoursenior.guardian.model.trace.FalseAlarmAnswer
import com.checkyoursenior.guardian.model.trace.Imut
import com.checkyoursenior.guardian.model.trace.ImutClass
import com.checkyoursenior.guardian.model.trace.ImutEventType
import com.checkyoursenior.guardian.model.trace.ImutOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ImutHeadersTest {
    @Test
    fun `a dispatched fall is a FALL the corpus expects an alarm for`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(ImutClass.FALL, header.traceClass)
        assertEquals(ImutOutcome.ALARM, header.expect.outcome)
        assertNull("an expected alarm has nothing to suppress", header.expect.reason)
        assertEquals("DISPATCHED", header.label)
    }

    @Test
    fun `a refused fall is still a fall the corpus expects an alarm for`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.REFUSED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(ImutClass.FALL, header.traceClass)
        assertEquals(ImutOutcome.ALARM, header.expect.outcome)
    }

    @Test
    fun `a retraction is the answer, because the button it comes from names it`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.RETRACTED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(ImutClass.FALSE_POSITIVE, header.traceClass)
        assertEquals(ImutOutcome.NO_ALARM, header.expect.outcome)
        assertNull(
            "the user is not one of the tabulated negatives, and inventing one would put a " +
                "reason in the corpus that no engine could produce",
            header.expect.reason,
        )
        assertEquals(IncidentOutcome.RETRACTED.name, header.label)
    }

    @Test
    fun `a cancel nobody asked about is unknown, not a false positive`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.CANCELLED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(ImutClass.UNKNOWN, header.traceClass)
        assertEquals(ImutOutcome.ALARM, header.expect.outcome)
        assertEquals(IncidentOutcome.CANCELLED.name, header.label)
    }

    @Test
    fun `a cancel the person called a false alarm is the negative fixture`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.CANCELLED, capture(), GENERATOR, FalseAlarmAnswer.FALSE_ALARM,
        )

        assertEquals(ImutClass.FALSE_POSITIVE, header.traceClass)
        assertEquals(ImutOutcome.NO_ALARM, header.expect.outcome)
        assertNull(header.expect.reason)
    }

    @Test
    fun `a cancel the person called a real fall stays a fall the corpus expects an alarm for`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.CANCELLED, capture(), GENERATOR, FalseAlarmAnswer.REAL_FALL,
        )

        assertEquals(ImutClass.FALL, header.traceClass)
        assertEquals(ImutOutcome.ALARM, header.expect.outcome)
    }

    @Test
    fun `an answer that arrives for a dispatched incident does not relabel it`() {
        FalseAlarmAnswer.entries.forEach { answer ->
            val header = ImutHeaders.forIncident(
                ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, answer,
            )

            assertEquals("$answer", ImutClass.FALL, header.traceClass)
            assertEquals("$answer", ImutOutcome.ALARM, header.expect.outcome)
        }
    }

    @Test
    fun `a suppressed drop carries the reason it was suppressed for`() {
        val verdict = drop()

        val header = ImutHeaders.forSuppressedDrop(ID, verdict, capture(), GENERATOR)

        assertEquals(ImutClass.DROP, header.traceClass)
        assertEquals(ImutOutcome.NO_ALARM, header.expect.outcome)
        assertEquals(SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, header.expect.reason)
        assertEquals("CLASSIFIED_AS_DEVICE_DROP", header.label)
    }

    @Test
    fun `the app block records what this build decided, even when expect says otherwise`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.RETRACTED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(ImutOutcome.NO_ALARM, header.expect.outcome)
        assertEquals("FALL", header.app?.verdict)
        assertEquals(0.71f, header.app?.fallConfidence)
        assertEquals(0.22f, header.app?.dropConfidence)
        assertEquals("FALL conf=0.71", header.app?.explanation)
        assertEquals("FRAIL", header.app?.profile)
        assertEquals(205f, header.app?.achievedRateHz)
    }

    @Test
    fun `the dump is centred on the impact and the pre-roll is negative`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(IMPACT_NANOS, header.t0Nanos)
        assertTrue(
            "a sample fifteen seconds before the impact rebases below zero, which is what the " +
                "trace format means by 'negative is allowed and expected'",
            SAMPLES.first().timestampNanos - header.t0Nanos < 0,
        )
    }

    @Test
    fun `a slump has no impact peak, so the trace is centred on the verdict instead`() {
        val slump = fall().copy(impactTimestampNanos = -1, decidedAtNanos = DECIDED_NANOS)

        assertEquals(DECIDED_NANOS, ImutHeaders.centreOf(slump))
        assertEquals(
            DECIDED_NANOS,
            ImutHeaders.forIncident(
                ID, slump, IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
            ).t0Nanos,
        )
    }

    @Test
    fun `duration is what was captured and not what was asked for`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(SAMPLES.last().timestampNanos - SAMPLES.first().timestampNanos, header.durationNanos)
    }

    @Test
    fun `an empty capture is a legible header rather than a crash`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, TraceCapture.EMPTY, GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(0L, header.durationNanos)
        assertEquals(TraceCapture.UNMEASURED_RATE_HZ, header.app?.achievedRateHz)
    }

    @Test
    fun `a NaN never reaches the header, because one would destroy the whole trace`() {
        val unmeasurable = fall().let {
            it.copy(features = it.features.copy(fallConfidence = Float.NaN, dropConfidence = Float.NaN))
        }
        val infinite = capture().copy(achievedRateHz = Float.POSITIVE_INFINITY)

        val header = ImutHeaders.forIncident(
            ID, unmeasurable, IncidentOutcome.DISPATCHED, infinite, GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(-1f, header.app?.fallConfidence)
        assertEquals(-1f, header.app?.dropConfidence)
        assertEquals(-1f, header.app?.achievedRateHz)
        assertTrue(Imut.encodeHeader(header).startsWith("{"))
    }

    @Test
    fun `a sensor spec the platform reported as NaN is sanitised too`() {
        val broken = capture().copy(
            profile = DeviceSensorProfile(
                id = "broken",
                sensors = listOf(SensorSpec(SensorChannel.ACCELEROMETER, Float.NaN, Float.NaN, Float.NaN)),
            ),
        )

        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, broken, GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(-1f, header.device.sensors.single().maxRange)
        assertTrue(Imut.encodeHeader(header).startsWith("{"))
    }

    @Test
    fun `the half-window is half the ring buffer, which is why the whole window exists`() {
        val config = EngineConfig()
        val half = IncidentTraceSource.HALF_WINDOW_NANOS

        assertEquals("the ±15 s window", 15_000_000_000L, half)
        assertEquals(config.immobilityWindowNanos, half)
        assertTrue(
            "the ring buffer must hold the whole window at the moment the fall is confirmed",
            2 * half <= config.ringBufferSeconds * NANOS_PER_SECOND,
        )
    }

    @Test
    fun `channels are declared from the profile, not derived from the samples`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(
            listOf(SensorChannel.ACCELEROMETER, SensorChannel.GYROSCOPE, SensorChannel.PRESSURE),
            header.channels,
        )
        assertEquals(PROFILE.id, header.device.id)
        assertEquals(3, header.device.sensors.size)
    }

    @Test
    fun `a sensor spec is carried across whole, under the names the format uses`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )
        val accelerometer = header.device.sensors.first { it.channel == SensorChannel.ACCELEROMETER }
        val spec = PROFILE.spec(SensorChannel.ACCELEROMETER)!!

        assertEquals(spec.maxRange, accelerometer.maxRange)
        assertEquals(spec.resolution, accelerometer.resolution)
        assertEquals(spec.maxRateHz, accelerometer.maxRateHz)
        assertEquals(spec.fifoMaxEventCount, accelerometer.fifoMaxEventCount)
        assertEquals(spec.noiseSigma, accelerometer.noiseSigma)
        assertEquals(spec.isWakeUpSensor, accelerometer.isWakeUpSensor)
        assertTrue(Imut.encodeHeader(header).contains("\"ch\":\"acc\""))
        assertTrue(Imut.encodeHeader(header).contains("\"fifo\":300"))
    }

    @Test
    fun `the tri-phase marks are derived from the verdict's own durations`() {
        val header = ImutHeaders.forIncident(
            ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(
            listOf(ImutEventType.FREEFALL_START, ImutEventType.FREEFALL_END, ImutEventType.IMPACT),
            header.events.map { it.type },
        )
        val freefallEnd = IMPACT_NANOS - IMPACT_DELAY_NANOS
        assertEquals(freefallEnd - FREEFALL_DURATION_NANOS, header.events[0].timestampNanos)
        assertEquals(freefallEnd, header.events[1].timestampNanos)
        assertEquals(IMPACT_NANOS, header.events[2].timestampNanos)
        assertEquals("peak 4.2g", header.events[2].note)
    }

    @Test
    fun `a mark with no measurement behind it is absent rather than guessed`() {
        val unmeasured = fall().let {
            it.copy(
                features = it.features.copy(
                    impactDelayNanos = -1,
                    freefallDurationNanos = -1,
                    impactPeakG = Float.NaN,
                ),
            )
        }

        val header = ImutHeaders.forIncident(
            ID, unmeasured, IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(listOf(ImutEventType.IMPACT), header.events.map { it.type })
        assertNull("no peak was measured, so there is nothing to note", header.events.single().note)
    }

    @Test
    fun `free-fall start needs free-fall end, which needs an impact delay`() {
        val slumpy = fall().let { it.copy(features = it.features.copy(freefallDurationNanos = -1)) }

        val header = ImutHeaders.forIncident(
            ID, slumpy, IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
        )

        assertEquals(listOf(ImutEventType.FREEFALL_END, ImutEventType.IMPACT), header.events.map { it.type })
    }

    @Test
    fun `a verdict with no impact has no marks at all`() {
        val slump = fall().copy(impactTimestampNanos = -1)

        assertEquals(
            emptyList<ImutEventType>(),
            ImutHeaders.forIncident(
                ID, slump, IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
            ).events
        )
    }

    @Test
    fun `the impact note is formatted under Locale ROOT`() {
        val original = Locale.getDefault()
        @Suppress("DEPRECATION")
        Locale.setDefault(Locale("pl", "PL"))
        try {
            val header = ImutHeaders.forIncident(
                ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
            )

            assertEquals("peak 4.2g", header.events.last().note)
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `the rendered header carries none of the field names a leak would arrive under`() {
        val rendered = Imut.encodeHeader(
            ImutHeaders.forIncident(
                ID, fall(), IncidentOutcome.DISPATCHED, capture(), GENERATOR, FalseAlarmAnswer.NOT_ASKED,
            ),
        )

        listOf("lat", "lon", "serial", "imei", "phone", "name").forEach { forbidden ->
            assertTrue("`$forbidden` in $rendered", !rendered.contains(forbidden))
        }
        assertEquals(GENERATOR, Imut.decodeHeader(rendered).generator)
        assertEquals("1.0.0", Imut.decodeHeader(rendered).contract)
    }

    private fun capture() = TraceCapture(
        samples = SAMPLES,
        profile = PROFILE,
        sensitivityProfile = SensitivityProfile.FRAIL,
        achievedRateHz = 205f,
    )

    private fun fall(): FallVerdict = verdict(isFall = true, impactAtNanos = IMPACT_NANOS).let {
        it.copy(
            explanation = "FALL conf=0.71",
            features = it.features.copy(
                impactDelayNanos = IMPACT_DELAY_NANOS,
                freefallDurationNanos = FREEFALL_DURATION_NANOS,
                impactPeakG = 4.24f,
                fallConfidence = 0.71f,
                dropConfidence = 0.22f,
            ),
        )
    }

    private fun drop(): FallVerdict =
        verdict(isFall = false, reason = SuppressionReason.CLASSIFIED_AS_DEVICE_DROP, impactAtNanos = IMPACT_NANOS)

    private companion object {
        const val ID = "incident-42"
        const val GENERATOR = "guardian-app/0.1.0"
        const val NANOS_PER_SECOND = 1_000_000_000L
        const val IMPACT_NANOS = 60_000_000_000L
        const val DECIDED_NANOS = 75_000_000_000L
        const val IMPACT_DELAY_NANOS = 300_000_000L
        const val FREEFALL_DURATION_NANOS = 420_000_000L

        val SAMPLES = listOf(
            ImuSample(IMPACT_NANOS - 15_000_000_000L, SensorChannel.ACCELEROMETER, 0f, 0f, 9.8f),
            ImuSample(IMPACT_NANOS + 15_000_000_000L, SensorChannel.ACCELEROMETER, 0f, 0f, 9.8f),
        )

        val PROFILE = DeviceSensorProfile(
            id = "sm-a546b-accel16g",
            sensors = listOf(
                SensorSpec(SensorChannel.ACCELEROMETER, 156.9f, 0.0048f, 204f, 300, 0.031f),
                SensorSpec(SensorChannel.GYROSCOPE, 34.9f, 0.001f, 200f, 300, 0.008f),
                SensorSpec(SensorChannel.PRESSURE, 1100f, 0.01f, 10f, 0, 0.02f),
            ),
        )
    }
}
