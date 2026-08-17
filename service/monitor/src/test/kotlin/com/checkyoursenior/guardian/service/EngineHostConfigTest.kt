package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.SensitivityProfile
import com.checkyoursenior.contract.SensorChannel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EngineHostConfigTest {
    private val harness = EngineHostHarness()

    @After
    fun tearDown() = harness.stopHost()

    @Test
    fun `a profile chosen before the service starts is the one the engine is built on`() {
        harness.profile = SensitivityProfile.FRAIL

        val engine = harness.startHost()

        assertEquals(SensitivityProfile.FRAIL, engine.config.sensitivityProfile)
    }

    @Test
    fun `a profile chosen while watching takes effect when monitoring restarts`() {
        harness.startHost()
        harness.profile = SensitivityProfile.FRAIL

        harness.stopHost()
        val engine = harness.startHost()

        assertEquals(SensitivityProfile.FRAIL, engine.config.sensitivityProfile)
    }

    @Test
    fun `the trace header carries the profile the running engine was built on`() {
        harness.profile = SensitivityProfile.LOW
        harness.startHost()

        harness.profile = SensitivityProfile.FRAIL

        assertEquals(SensitivityProfile.LOW, harness.host.capture(0L).sensitivityProfile)
    }

    @Test
    fun `a host that has not started describes the profile it would start on`() {
        harness.profile = SensitivityProfile.HIGH

        assertEquals(SensitivityProfile.HIGH, harness.host.capture(0L).sensitivityProfile)
    }

    @Test
    fun `the default is the one every requirement is written against`() {
        assertEquals(EngineConfig().sensitivityProfile, harness.startHost().config.sensitivityProfile)
    }

    @Test
    fun `a phone with no gyroscope runs a loose profile at the ceiling`() {
        harness.profile = SensitivityProfile.FRAIL

        val engine = startHostOn(profileWithout(SensorChannel.GYROSCOPE))

        assertEquals(SensitivityProfile.BALANCED, engine.config.sensitivityProfile)
    }

    @Test
    fun `a phone with no gyroscope leaves a stricter profile alone`() {
        harness.profile = SensitivityProfile.LOW

        val engine = startHostOn(profileWithout(SensorChannel.GYROSCOPE))

        assertEquals(SensitivityProfile.LOW, engine.config.sensitivityProfile)
    }

    @Test
    fun `a phone with a gyroscope still runs the profile that was chosen`() {
        harness.profile = SensitivityProfile.FRAIL

        val engine = startHostOn(DeviceSensorProfile.CONSERVATIVE_DEFAULT)

        assertEquals(SensitivityProfile.FRAIL, engine.config.sensitivityProfile)
    }

    @Test
    fun `the trace header carries the clamped profile and not the chosen one`() {
        harness.profile = SensitivityProfile.FRAIL

        startHostOn(profileWithout(SensorChannel.GYROSCOPE))

        assertEquals(SensitivityProfile.BALANCED, harness.host.capture(0L).sensitivityProfile)
    }

    @Test
    fun `the clamped engine is built on BALANCED's thresholds`() {
        harness.profile = SensitivityProfile.FRAIL

        val engine = startHostOn(profileWithout(SensorChannel.GYROSCOPE))

        assertEquals(EngineConfig.forProfile(SensitivityProfile.BALANCED), engine.config)
    }

    @Test
    fun `dormancy runs on the config this run's detector was built from`() {
        val wideBand = EngineConfig(immobilityAccelBandG = 0.5f)
        harness.host = harness.newHost(configSource = { wideBand })
        harness.startHost()

        harness.onEngineThread { harness.source.push(accelSample(timestampNanos = 0L, svmG = 1.3f)) }

        assertEquals(
            "dormancy is judging stillness on a band this run never used",
            DormancyAction.ENTER_DORMANT,
            harness.dormancy.assess(TEN_MINUTES_NANOS),
        )
    }

    @Test
    fun `the same movement is not stillness under the default band`() {
        harness.startHost()

        harness.onEngineThread { harness.source.push(accelSample(timestampNanos = 0L, svmG = 1.3f)) }

        assertEquals(DormancyAction.STAY, harness.dormancy.assess(TEN_MINUTES_NANOS))
    }

    @Test
    fun `dormancy runs the clamped config, not the one that was chosen`() {
        val looseFrail = EngineConfig.forProfile(SensitivityProfile.FRAIL).copy(immobilityAccelBandG = 0.5f)
        val gyroless = FakeSensorSource(profileWithout(SensorChannel.GYROSCOPE))
        harness.host = harness.newHost(FakeSensorSourceFactory(gyroless), configSource = { looseFrail })
        harness.startHost()

        harness.onEngineThread { gyroless.push(accelSample(timestampNanos = 0L, svmG = 1.3f)) }

        assertEquals(
            "dormancy took the chosen config's band; the clamp rebuilds it to BALANCED's",
            DormancyAction.STAY,
            harness.dormancy.assess(TEN_MINUTES_NANOS),
        )
    }

    private fun startHostOn(profile: DeviceSensorProfile): FakeEngine {
        harness.host = harness.newHost(FakeSensorSourceFactory(FakeSensorSource(profile)))
        return harness.startHost()
    }

    private fun profileWithout(channel: SensorChannel): DeviceSensorProfile =
        DeviceSensorProfile.CONSERVATIVE_DEFAULT.let { full ->
            full.copy(sensors = full.sensors.filterNot { it.channel == channel })
        }

    private companion object {
        const val TEN_MINUTES_NANOS = 600_000_000_000L
    }
}
