package com.checkyoursenior.guardian.data.persistence.trace

import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.common.WallClock
import com.checkyoursenior.guardian.model.trace.ImutClass
import com.checkyoursenior.guardian.model.trace.ImutDevice
import com.checkyoursenior.guardian.model.trace.ImutExpectation
import com.checkyoursenior.guardian.model.trace.ImutHeader
import com.checkyoursenior.guardian.model.trace.ImutOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TraceFileStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = MutableWallClock(START_MILLIS)

    private lateinit var root: File

    @Before
    fun createRoot() {
        root = folder.root.resolve("traces")
        root.mkdirs()
    }

    private fun store(limits: TraceStoreLimits = TraceStoreLimits()) =
        TraceFileStore(root, ImutTraceWriter(), clock, limits)

    @Test
    fun `the defaults are 200 files, 100 MB and 90 days`() {
        val limits = TraceStoreLimits()

        assertEquals(200, limits.maxFiles)
        assertEquals(104_857_600L, limits.maxBytes)
        assertEquals(7_776_000_000L, limits.maxAgeMillis)
    }

    @Test
    fun `a bound that would evict the trace just written is refused at construction`() {
        listOf(
            { TraceStoreLimits(maxFiles = 0) },
            { TraceStoreLimits(maxBytes = 0) },
            { TraceStoreLimits(maxAgeMillis = 0) },
        ).forEach { build ->
            assertTrue(runCatching { build() }.exceptionOrNull() is IllegalArgumentException)
        }
    }

    @Test
    fun `a trace is stored under the name the FIFO order is read from`() {
        val written = written(store().write("inc_2026-07-25T14:32:11Z_a91f", SAMPLES, header()))

        assertEquals(
            "the instant first, so a directory listing reads chronologically, and the colons gone",
            "$START_MILLIS-inc_2026_07_25T14_32_11Z_a91f.imut",
            written.name,
        )
        assertEquals(root, written.parentFile)
        assertEquals(rendered(SAMPLES, header()), written.readText())
        assertTrue("no temporary file is left behind", root.list().orEmpty().none { it.endsWith(".tmp") })
    }

    @Test
    fun `an incident id cannot steer the write out of the traces directory`() {
        val written = written(store().write("../../etc/pass.wd", SAMPLES, header()))

        assertEquals("$START_MILLIS-.._.._etc_pass.wd.imut", written.name)
        assertEquals("and it landed in the corpus, not above it", root, written.parentFile)
        assertEquals(listOf(written), store().traces())
    }

    @Test
    fun `a sample the format cannot represent leaves no file and no temporary`() {
        val store = store()

        val result = store.write("inc_bad", listOf(sample(0, Float.NaN)), header())

        assertNull(result)
        assertEquals(emptyList<String>(), root.list().orEmpty().toList())
        assertEquals(emptyList<File>(), store.traces())
    }

    @Test
    fun `a directory that cannot be written to costs a trace and nothing else`() {
        root = folder.newFile("traces-is-a-file")

        assertNull(store().write("inc_a", SAMPLES, header()))
    }

    @Test
    fun `a trace that cannot be published leaves nothing half-valid behind`() {
        val occupied = File(root, "$START_MILLIS-inc_a.imut").also { it.mkdirs() }

        assertNull(store().write("inc_a", SAMPLES, header()))

        assertTrue("the obstruction is untouched", occupied.isDirectory)
        assertEquals(
            "and no orphan .tmp is left to hold space against the 100 MB bound",
            emptyList<String>(),
            root.list().orEmpty().filter { it.endsWith(".tmp") },
        )
    }

    @Test
    fun `a temporary left by a process that died mid-write is swept, not leaked`() {
        val orphan = File(root, "1768000000000-inc_interrupted.imut.tmp")
            .also { it.writeText("half a trace") }

        assertEquals(0, store().prune())

        assertFalse("swept on the next prune", orphan.exists())
    }

    @Test
    fun `a wipe that could not remove everything reports failure`() {
        val store = store()
        store.write("inc_a", SAMPLES, header())
        File(root, "stubborn").mkdirs()
        File(root, "stubborn/inside.txt").writeText("holds the directory open")

        assertFalse(store.deleteAll())

        assertTrue("and what it could delete, it did", store.traces()!!.isEmpty())
    }

    @Test
    fun `an eviction that fails is counted as not done rather than assumed`() {
        val permissive = store()
        permissive.write("inc_a", SAMPLES, header())
        clock.advance(1_000)
        permissive.write("inc_b", SAMPLES, header())
        assertEquals(2, permissive.traces()!!.size)

        assumeTrue(
            "this platform does not refuse unlinking in a read-only directory (running as root?), " +
                "so the premise of this test cannot be established here",
            readOnlyDirectoriesRefuseUnlinking(),
        )

        assertTrue("the platform must let this test set up its own premise", root.setWritable(false))
        try {
            assertEquals(0, store(TraceStoreLimits(maxFiles = 1)).prune())
            assertEquals("both files are still there", 2, permissive.traces()!!.size)
        } finally {
            root.setWritable(true)
        }
    }

    private fun readOnlyDirectoriesRefuseUnlinking(): Boolean {
        val probe = folder.newFolder("unlink-probe")
        val victim = File(probe, "victim.txt").apply { writeText("x") }
        if (!probe.setWritable(false)) return false
        return try {
            victim.delete()
            victim.exists()
        } finally {
            probe.setWritable(true)
        }
    }

    @Test
    fun `a corrected trace replaces the one it supersedes`() {
        val store = store()
        val first = written(store.write("inc_a", SAMPLES, header()))
        clock.advance(1_000)

        val corrected = written(store.write("inc_a", SAMPLES, header(), supersedes = first))

        assertFalse("the superseded trace is gone", first.exists())
        assertEquals(listOf(corrected), store.traces())
    }

    @Test
    fun `a superseded trace is removed only after its replacement is published`() {
        val store = store()
        val first = written(store.write("inc_a", SAMPLES, header()))
        clock.advance(1_000)
        File(root, "${START_MILLIS + 1_000}-inc_a.imut").mkdirs()

        assertNull(store.write("inc_a", SAMPLES, header(), supersedes = first))

        assertTrue("the trace the corpus already had is untouched", first.exists())
    }

    @Test
    fun `a correction written in the same millisecond does not delete itself`() {
        val store = store()
        val first = written(store.write("inc_a", SAMPLES, header()))

        val corrected = written(store.write("inc_a", SAMPLES, header(), supersedes = first))

        assertEquals("the clock has not moved, so this is one file", first, corrected)
        assertTrue(corrected.exists())
        assertEquals(listOf(corrected), store.traces())
    }

    @Test
    fun `superseding a trace that is already gone is not a failure`() {
        val store = store()
        val evicted = File(root, "1-inc_a.imut")

        val corrected = written(store.write("inc_a", SAMPLES, header(), supersedes = evicted))

        assertEquals(listOf(corrected), store.traces())
    }

    @Test
    fun `the two-hundred-and-first trace evicts the first`() {
        val store = store()
        val first = written(store.write("inc_0000", SAMPLES, header()))
        repeat(199) { i ->
            clock.advance(1_000)
            store.write("inc_%04d".format(i + 1), SAMPLES, header())
        }

        assertEquals("the store is full and nothing has been evicted yet", 200, store.traces()!!.size)
        assertTrue(first.exists())

        clock.advance(1_000)
        val newest = written(store.write("inc_0200", SAMPLES, header()))

        assertEquals(200, store.traces()!!.size)
        assertFalse("the oldest went", first.exists())
        assertTrue("and the one that caused it stayed", newest.exists())
        assertEquals(newest, store.traces()!!.first())
    }

    @Test
    fun `traces are evicted oldest first until the byte budget is met`() {
        val one = rendered(SAMPLES, header()).length.toLong()
        val store = store(TraceStoreLimits(maxBytes = one * 2 + 1))

        val oldest = written(store.write("inc_a", SAMPLES, header()))
        clock.advance(1_000)
        val middle = written(store.write("inc_b", SAMPLES, header()))
        clock.advance(1_000)
        val newest = written(store.write("inc_c", SAMPLES, header()))

        assertEquals(listOf(newest, middle), store.traces())
        assertFalse(oldest.exists())

        clock.advance(1_000)
        val fourth = written(store.write("inc_d", SAMPLES, header()))

        assertEquals(listOf(fourth, newest), store.traces())
        assertTrue("the directory is inside its budget", root.listFiles()!!.sumOf { it.length() } <= one * 2 + 1)
    }

    @Test
    fun `a trace past ninety days goes even when the count and the size are fine`() {
        val store = store()
        val old = written(store.write("inc_old", SAMPLES, header()))

        clock.advance(TraceStoreLimits().maxAgeMillis + 1)
        val fresh = written(store.write("inc_fresh", SAMPLES, header()))

        assertFalse(old.exists())
        assertEquals(listOf(fresh), store.traces())
    }

    @Test
    fun `a trace exactly ninety days old is kept - the bound is a maximum, not a window`() {
        val store = store()
        val boundary = written(store.write("inc_boundary", SAMPLES, header()))

        clock.advance(TraceStoreLimits().maxAgeMillis)
        store.prune()

        assertTrue("90 days is retained; 90 days and one millisecond is not", boundary.exists())
    }

    @Test
    fun `prune counts what it removed, including a trace inside the count bound but past its age`() {
        val store = store(TraceStoreLimits(maxFiles = 2))
        val expired = written(store.write("inc_expired", SAMPLES, header()))
        clock.advance(1_000)
        val kept = written(store.write("inc_kept", SAMPLES, header()))

        clock.advance(TraceStoreLimits().maxAgeMillis)

        assertEquals(1, store.prune())
        assertFalse(expired.exists())
        assertTrue(kept.exists())
    }

    @Test
    fun `a file this store did not write is the first thing evicted`() {
        val store = store(TraceStoreLimits(maxFiles = 1))
        val foreign = root.resolve("not-a-guardian-name.imut").also { it.writeText("junk") }
        val mine = written(store.write("inc_mine", SAMPLES, header()))

        assertFalse(foreign.exists())
        assertEquals(listOf(mine), store.traces())
    }

    @Test
    fun `a file that is not a trace at all is left alone by the bounds it is not part of`() {
        val store = store()
        val stranger = root.resolve("README.txt").also { it.writeText("not a trace") }

        store.write("inc_a", SAMPLES, header())
        store.prune()

        assertTrue("only .imut files are the corpus", stranger.exists())
        assertEquals(1, store.traces()!!.size)
    }

    @Test
    fun `the wipe removes every file and says so`() {
        val store = store()
        store.write("inc_a", SAMPLES, header())
        clock.advance(1_000)
        store.write("inc_b", SAMPLES, header())
        root.resolve("README.txt").writeText("not a trace")

        assertTrue("the whole directory, not only the corpus", store.deleteAll())

        assertEquals(emptyList<String>(), root.list().orEmpty().toList())
        assertEquals(emptyList<File>(), store.traces())
    }

    @Test
    fun `R21 a directory that cannot be read is not reported as a completed wipe`() {
        root = folder.root.resolve("traces-is-a-file")
        root.writeText("something that is not a directory")

        assertFalse(
            "a wipe nobody could perform must not be reported as one",
            TraceFileStore(root, ImutTraceWriter(), clock).deleteAll(),
        )
    }

    @Test
    fun `R21 a directory that cannot be read lists no traces and says so`() {
        root = folder.root.resolve("traces-is-a-file")
        root.writeText("something that is not a directory")

        assertNull(TraceFileStore(root, ImutTraceWriter(), clock).traces())
    }

    @Test
    fun `R21 a directory that cannot be read prunes nothing and says so`() {
        root = folder.root.resolve("traces-is-a-file")
        root.writeText("something that is not a directory")

        assertNull(
            "0 removed and 'I never looked' are different answers",
            TraceFileStore(root, ImutTraceWriter(), clock).prune(),
        )
    }

    @Test
    fun `a wipe on an empty or absent directory is a wipe, not a failure`() {
        root = folder.root.resolve("never-created")

        assertTrue(
            "a user who has never had an incident still gets 'your data is gone'",
            TraceFileStore(root, ImutTraceWriter(), clock).deleteAll(),
        )
    }

    @Test
    fun `traces are listed newest first`() {
        val store = store()
        val a = written(store.write("inc_a", SAMPLES, header()))
        clock.advance(1_000)
        val b = written(store.write("inc_b", SAMPLES, header()))
        clock.advance(1_000)
        val c = written(store.write("inc_c", SAMPLES, header()))

        assertEquals(listOf(c, b, a), store.traces())
    }

    @Test
    fun `ordering survives a timestamp that outgrows the zero-padding`() {
        clock.set(9_999_999_999_999L)
        val thirteen = written(store().write("inc_old", SAMPLES, header()))
        clock.set(10_000_000_000_000L)
        val fourteen = written(store().write("inc_new", SAMPLES, header()))

        assertEquals(listOf(fourteen, thirteen), store().traces())
    }

    private fun rendered(samples: List<ImuSample>, header: ImutHeader): String =
        java.io.StringWriter().also { ImutTraceWriter().write(it, samples, header) }.toString()

    private fun written(file: File?): File = requireNotNull(file) { "expected a trace file" }

    private class MutableWallClock(private var millis: Long) : WallClock {
        override fun nowMillis(): Long = millis
        fun advance(by: Long) { millis += by }
        fun set(to: Long) { millis = to }
    }

    private companion object {
        const val START_MILLIS = 1_769_000_000_000L

        val SAMPLES = listOf(
            ImuSample(0, SensorChannel.ACCELEROMETER, 0f, 0f, 9.80665f),
            ImuSample(10_000_000, SensorChannel.ACCELEROMETER, 0f, 0f, 9.80665f),
        )

        fun sample(timestampNanos: Long, v0: Float) =
            ImuSample(timestampNanos, SensorChannel.ACCELEROMETER, v0)

        fun header() = ImutHeader(
            id = "test",
            label = "TEST",
            traceClass = ImutClass.UNKNOWN,
            generator = "guardian-app/test",
            contract = "1.0.0",
            t0Nanos = 0,
            durationNanos = 200_000_000,
            channels = listOf(SensorChannel.ACCELEROMETER),
            device = ImutDevice("test-device", emptyList()),
            expect = ImutExpectation(ImutOutcome.NO_ALARM, SuppressionReason.NO_FREEFALL),
        )
    }
}
