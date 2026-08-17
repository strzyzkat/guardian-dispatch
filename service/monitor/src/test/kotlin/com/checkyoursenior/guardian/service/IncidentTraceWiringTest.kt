package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.SuppressionReason
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.data.health.IncidentVitals
import com.checkyoursenior.guardian.data.location.IncidentLocator
import com.checkyoursenior.guardian.data.persistence.trace.ImutTraceWriter
import com.checkyoursenior.guardian.data.persistence.trace.TraceFileStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class IncidentTraceWiringTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)
    private val scope = TestScope(StandardTestDispatcher())

    @Test
    fun `the generator names this app and the version actually installed`() {
        val generator = TraceModule.traceGenerator(RuntimeEnvironment.getApplication())

        assertTrue("expected `guardian-app/<versionName>`, got $generator", generator.startsWith("guardian-app/"))
        assertTrue("and a version, not an empty tail", generator.removePrefix("guardian-app/").isNotEmpty())
    }

    @Test
    fun `the traces binding writes into the store the graph bound`() {
        val store = store()
        val traces = traces(store)

        traces.onSuppressedDrop(
            incidentId = "incident-1",
            verdict = verdict(isFall = false, reason = SuppressionReason.CLASSIFIED_AS_DEVICE_DROP),
            capture = TraceCapture.EMPTY,
        )

        assertEquals(1, store.traces()!!.size)
    }

    private fun store() = TraceFileStore(
        root = folder.root.resolve(PersistenceModule.TRACE_DIRECTORY),
        writer = ImutTraceWriter(),
        wallClock = { WALL_MILLIS },
    )

    private fun traces(store: TraceFileStore) = TraceModule.incidentTraces(
        store = store,
        history = IncidentHistory.None,
        snapshots = GuardianIncidentSnapshots(
            locator = IncidentLocator(ScriptedLocationProvider(), scheduler),
            vitals = IncidentVitals(ScriptedVitalsRepository(), scope),
            battery = FixedBatteryLevelReader(),
            deviceProfile = FixedDeviceProfile(),
            timeSource = clock,
            wallClock = { WALL_MILLIS },
        ),
        wallClock = { WALL_MILLIS },
        generator = "guardian-app/test",
        scope = CoroutineScope(UnconfinedTestDispatcher()),
    )

    private companion object {
        const val WALL_MILLIS = 1_769_000_000_000L
    }
}
