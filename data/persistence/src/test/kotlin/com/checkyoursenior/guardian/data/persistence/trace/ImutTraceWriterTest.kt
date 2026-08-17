package com.checkyoursenior.guardian.data.persistence.trace

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.model.trace.Imut
import com.checkyoursenior.guardian.model.trace.ImutApp
import com.checkyoursenior.guardian.model.trace.ImutClass
import com.checkyoursenior.guardian.model.trace.ImutDevice
import com.checkyoursenior.guardian.model.trace.ImutEvent
import com.checkyoursenior.guardian.model.trace.ImutEventType
import com.checkyoursenior.guardian.model.trace.ImutExpectation
import com.checkyoursenior.guardian.model.trace.ImutHeader
import com.checkyoursenior.guardian.model.trace.ImutOutcome
import com.checkyoursenior.guardian.model.trace.ImutSensorSpec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StringWriter
import java.util.Locale

class ImutTraceWriterTest {
    private val writer = ImutTraceWriter()

    private val defaultLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `the golden file round-trips byte for byte`() {
        val golden = goldenFile().readText()
        val lines = golden.lines()
        val header = Imut.decodeHeader(lines.first().removePrefix(MAGIC))
        val comments = lines.filter { it.startsWith("# ") }.map { it.removePrefix("# ") }
        val samples = lines.filter { it.isNotEmpty() && !it.startsWith("#") }.map(::parseSample)

        val rendered = StringWriter()
        writer.write(rendered, samples, header, comments)

        assertEquals(22, samples.size)
        assertEquals(1, comments.size)
        assertEquals(
            "the writer's bytes must equal config/golden/minimal.imut exactly",
            golden.toByteArray(Charsets.UTF_8).toList(),
            rendered.toString().toByteArray(Charsets.UTF_8).toList(),
        )
    }

    @Test
    fun `the header JSON re-encodes to the exact bytes it was parsed from`() {
        val goldenHeader = goldenFile().readText().lines().first().removePrefix(MAGIC)

        assertEquals(goldenHeader, Imut.encodeHeader(Imut.decodeHeader(goldenHeader)))
    }

    @Test
    fun `an incident dump this app produces decodes back to the header it was written from`() {
        val header = realisticIncidentHeader()

        val roundTripped = Imut.decodeHeader(Imut.encodeHeader(header))

        assertEquals(header, roundTripped)
        assertEquals(ImutOutcome.ALARM, roundTripped.expect.outcome)
        assertEquals(null, roundTripped.expect.reason)
        assertEquals("peak 4.2g", roundTripped.events.single().note)
        assertEquals(0.71f, roundTripped.app?.fallConfidence)
    }

    @Test
    fun `an expected alarm carries an explicit null reason rather than no reason at all`() {
        val rendered = render(
            samples = emptyList(),
            header = realisticIncidentHeader(),
        )

        assertTrue(
            "the whole expect object, so that the key order inside it is pinned too: $rendered",
            """"expect":{"outcome":"ALARM","reason":null}""" in rendered,
        )
    }

    @Test
    fun `a comma-decimal locale does not change one byte`() {
        val samples = listOf(sample(0, SensorChannel.ACCELEROMETER, 0f, 0f, 9.80665f))
        val underRoot = render(samples)

        Locale.setDefault(Locale("pl", "PL"))
        val underPolish = render(samples)

        assertTrue("sanity: the value is one that a comma separator would break", "9.806650" in underRoot)
        assertEquals(underRoot, underPolish)
    }

    @Test
    fun `unsorted input produces sorted output`() {
        val rendered = render(
            listOf(
                sample(20, SensorChannel.PRESSURE, 1013.25f),
                sample(10, SensorChannel.GYROSCOPE, 0.1f, 0.2f, 0.3f),
                sample(10, SensorChannel.PRESSURE, 1013.20f),
                sample(10, SensorChannel.ACCELEROMETER, 1f, 2f, 3f),
            ),
        )

        assertEquals(
            listOf(
                "10,acc,1.000000,2.000000,3.000000",
                "10,bar,1013.200012,0.000000,0.000000",
                "10,gyr,0.100000,0.200000,0.300000",
                "20,bar,1013.250000,0.000000,0.000000",
            ),
            rendered.sampleLines(),
        )
    }

    @Test
    fun `six digits is finer than a Float, and the true value is what is written`() {
        val rendered = render(listOf(sample(0, SensorChannel.PRESSURE, 1013.2f)))

        assertTrue("1013.200012" in rendered)
        assertEquals(1013.2f, rendered.sampleLines().single().split(',')[2].toFloat(), 0f)
    }

    @Test
    fun `two samples identical in timestamp and channel keep the order they arrived in`() {
        val first = sample(0, SensorChannel.ACCELEROMETER, 1f)
        val second = sample(0, SensorChannel.ACCELEROMETER, 2f)

        assertEquals(
            listOf("0,acc,1.000000,0.000000,0.000000", "0,acc,2.000000,0.000000,0.000000"),
            render(listOf(first, second)).sampleLines(),
        )
    }

    @Test
    fun `pre-roll before t0 is written as negative nanoseconds`() {
        val impact = 900_000_000_000L

        val rendered = render(
            samples = listOf(
                sample(impact - 15_000_000_000L, SensorChannel.ACCELEROMETER, 9.8f),
                sample(impact, SensorChannel.ACCELEROMETER, 42f),
                sample(impact + 15_000_000_000L, SensorChannel.ACCELEROMETER, 9.8f),
            ),
            header = header(t0Nanos = impact, durationNanos = 30_000_000_000L),
        )

        assertEquals(
            listOf(
                "-15000000000,acc,9.800000,0.000000,0.000000",
                "0,acc,42.000000,0.000000,0.000000",
                "15000000000,acc,9.800000,0.000000,0.000000",
            ),
            rendered.sampleLines(),
        )
    }

    @Test
    fun `nothing a person could be identified by reaches the file`() {
        val rendered = render(
            samples = listOf(sample(0, SensorChannel.ACCELEROMETER, 9.8f)),
            header = realisticIncidentHeader(),
        )

        FORBIDDEN.forEach { field ->
            assertFalse("'$field' must not appear anywhere in a trace: $rendered", field in rendered)
        }
        assertTrue("sm-a546b-accel16g" in rendered)
        assertTrue("FALL conf=0.71" in rendered)
    }

    @Test
    fun `a full thirty-second dump stays well inside the FIFO budget`() {
        val samples = buildList {
            repeat(6_000) { i -> add(sample(i * 5_000_000L, SensorChannel.ACCELEROMETER, 9.8f, 0.1f, 0.2f)) }
            repeat(6_000) { i -> add(sample(i * 5_000_000L, SensorChannel.GYROSCOPE, 0.01f, 0.02f, 0.03f)) }
            repeat(150) { i -> add(sample(i * 200_000_000L, SensorChannel.PRESSURE, 1013.25f)) }
        }

        val rendered = StringWriter().also { writer.write(it, samples, header()) }.toString()
        val bytes = rendered.toByteArray(Charsets.UTF_8).size

        assertEquals(12_150, rendered.sampleLines().size)
        assertTrue("30 s at VIGILANT rendered $bytes bytes, budget is 600 KB", bytes < 600 * 1_024)
        assertTrue("200 files must fit 100 MB; 200 x $bytes", 200L * bytes < 100L * 1_024 * 1_024)
    }

    @Test
    fun `a non-finite sample is refused rather than written as the token NaN`() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { bad ->
            val thrown = assertThrows(IllegalArgumentException::class.java) {
                render(listOf(sample(0, SensorChannel.ACCELEROMETER, 1f, bad, 3f)))
            }
            assertTrue("the message names the value: ${thrown.message}", "finite" in thrown.message.orEmpty())
        }
    }

    private fun render(
        samples: List<ImuSample>,
        header: ImutHeader = header(),
        comments: List<String> = emptyList(),
    ): String = StringWriter().also { writer.write(it, samples, header, comments) }.toString()

    private fun String.sampleLines(): List<String> =
        lines().filter { it.isNotEmpty() && !it.startsWith("#") }

    private fun sample(
        timestampNanos: Long,
        channel: SensorChannel,
        v0: Float,
        v1: Float = 0f,
        v2: Float = 0f,
    ) = ImuSample(timestampNanos, channel, v0, v1, v2)

    private fun header(t0Nanos: Long = 0, durationNanos: Long = 200_000_000) = ImutHeader(
        id = "test",
        label = "TEST",
        traceClass = ImutClass.UNKNOWN,
        generator = "guardian-app/test",
        contract = "1.0.0",
        t0Nanos = t0Nanos,
        durationNanos = durationNanos,
        channels = listOf(SensorChannel.ACCELEROMETER),
        device = ImutDevice("test-device", emptyList()),
        expect = ImutExpectation(ImutOutcome.NO_ALARM, SuppressionReason.NO_FREEFALL),
    )

    private fun realisticIncidentHeader() = ImutHeader(
        id = "inc_2026-07-25T14:32:11Z_a91f",
        label = "FALL_CONFIRMED",
        traceClass = ImutClass.FALL,
        generator = "guardian-app/1.0.0",
        contract = "1.0.0",
        t0Nanos = 15_000_000_000L,
        durationNanos = 30_000_000_000L,
        channels = listOf(SensorChannel.ACCELEROMETER, SensorChannel.GYROSCOPE, SensorChannel.PRESSURE),
        device = ImutDevice(
            id = "sm-a546b-accel16g",
            sensors = listOf(
                ImutSensorSpec(SensorChannel.ACCELEROMETER, 156.9f, 0.0048f, 204f, 300, 0.031f),
            ),
        ),
        events = listOf(ImutEvent(0, ImutEventType.IMPACT, "peak 4.2g")),
        expect = ImutExpectation(ImutOutcome.ALARM),
        app = ImutApp(
            verdict = "FALL",
            fallConfidence = 0.71f,
            dropConfidence = 0.22f,
            explanation = "FALL conf=0.71 drop=0.22 | freefall 420 ms, impact 4.2 g, immobile 15 s",
            profile = "BALANCED",
            achievedRateHz = 205f,
        ),
    )

    private fun parseSample(line: String): ImuSample {
        val f = line.split(',')
        require(f.size == 5) { "not a sample line: '$line'" }
        return ImuSample(f[0].toLong(), SensorChannel.fromCode(f[1]), f[2].toFloat(), f[3].toFloat(), f[4].toFloat())
    }

    private fun goldenFile(): File {
        val path = requireNotNull(System.getProperty("guardian.goldenTrace")) {
            "the golden trace path is set by data/persistence/build.gradle.kts"
        }
        return File(path).also {
            assertTrue(
                "config/golden/minimal.imut is missing at $path — the frozen format artefact " +
                    "must be present, and docker/compose.yml mounts the repository root so that it is",
                it.isFile,
            )
        }
    }

    private companion object {
        const val MAGIC = "#!imut/1 "

        val FORBIDDEN = listOf("lat", "lon", "serial", "imei", "phone", "name")
    }
}
