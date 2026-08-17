package com.checkyoursenior.guardian.service

import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.ImuSample
import com.checkyoursenior.contract.SamplingTier
import com.checkyoursenior.contract.SensorChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DormancyControllerTest {
    private val settings = FakeDormancySettings()
    private val platform = FakeDormancyPlatform()
    private val config = EngineConfig()
    private val tiers = mutableListOf<SamplingTier>()

    private val controller = DormancyController(settings, platform, config)

    private val stillnessRequiredNanos = 600_000_000_000L

    private fun start(config: EngineConfig = this.config) = controller.start(config, tiers::add)

    private fun settleAt(sinceNanos: Long = 0L) {
        controller.onSample(accelSample(sinceNanos, svmG = 1.0f))
    }

    @Test
    fun `ten still minutes on a charger with the screen off enters DORMANT`() {
        start()
        settleAt()

        controller.onTick(stillnessRequiredNanos)

        assertEquals(listOf(SamplingTier.DORMANT), tiers)
        assertTrue("the controller should know it put the stack to sleep", controller.dormant)
    }

    @Test
    fun `a phone whose screen is on is a phone in someone's hand`() {
        platform.isScreenOn = true
        start()
        settleAt()

        controller.onTick(stillnessRequiredNanos)

        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos))
        assertEquals(emptyList<SamplingTier>(), tiers)
    }

    @Test
    fun `unplugged and with no stationary detection, ten still minutes are not enough`() {
        platform.isCharging = false
        start()
        settleAt()

        controller.onTick(stillnessRequiredNanos)

        assertEquals(emptyList<SamplingTier>(), tiers)
    }

    @Test
    fun `an unplugged phone may still go dormant once TYPE_STATIONARY_DETECT fires`() {
        platform.isCharging = false
        start()
        settleAt()
        platform.fireStationary()

        controller.onTick(stillnessRequiredNanos)

        assertEquals(listOf(SamplingTier.DORMANT), tiers)
    }

    @Test
    fun `the stillness requirement is ten minutes, asserted from both sides`() {
        start()
        settleAt()

        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos - 1))
        assertEquals(DormancyAction.ENTER_DORMANT, controller.assess(stillnessRequiredNanos))
    }

    @Test
    fun `a device that has never been still cannot age into DORMANT`() {
        start()
        controller.onTick(stillnessRequiredNanos * 100)

        assertEquals(emptyList<SamplingTier>(), tiers)
    }

    @Test
    fun `movement restarts the ten minutes`() {
        start()
        settleAt(sinceNanos = 0L)
        controller.onSample(accelSample(timestampNanos = 300_000_000_000L, svmG = 1.4f))
        controller.onSample(accelSample(timestampNanos = 300_100_000_000L, svmG = 1.0f))

        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos))
        assertEquals(
            DormancyAction.ENTER_DORMANT,
            controller.assess(300_100_000_000L + stillnessRequiredNanos),
        )
    }

    @Test
    fun `a sample inside the immobility band does not count as movement`() {
        start()
        val stillEnough = 1f + config.immobilityAccelBandG - 0.001f
        settleAt()
        controller.onSample(accelSample(timestampNanos = 1_000_000L, svmG = stillEnough))

        assertEquals(DormancyAction.ENTER_DORMANT, controller.assess(stillnessRequiredNanos))
    }

    @Test
    fun `the stillness clock reads the accelerometer and nothing else`() {
        start()
        settleAt()
        controller.onSample(
            ImuSample(timestampNanos = 1_000_000L, channel = SensorChannel.PRESSURE, v0 = 1013.25f),
        )

        assertEquals(DormancyAction.ENTER_DORMANT, controller.assess(stillnessRequiredNanos))
    }

    @Test
    fun `an escalation to ARMED resets the stillness clock`() {
        start()
        settleAt()
        controller.noteTier(SamplingTier.ARMED)

        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos))
    }

    @Test
    fun `a return to VIGILANT is not itself movement`() {
        start()
        settleAt()
        controller.noteTier(SamplingTier.VIGILANT)

        assertEquals(DormancyAction.ENTER_DORMANT, controller.assess(stillnessRequiredNanos))
    }

    @Test
    fun `nothing is decided before start`() {
        settleAt()

        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos))
    }

    @Test
    fun `the opt-out is on by default so the tier is available without a settings write`() {
        assertTrue(FakeDormancySettings().dormantTierEnabled)
    }

    @Test
    fun `a user who opted out keeps the accelerometer running forever`() {
        settings.dormantTierEnabled = false
        start()
        settleAt()

        controller.onTick(stillnessRequiredNanos * 10)

        assertEquals(emptyList<SamplingTier>(), tiers)
        assertFalse(controller.dormant)
    }

    @Test
    fun `opting out while the phone is already dormant wakes it back up`() {
        start()
        settleAt()
        controller.onTick(stillnessRequiredNanos)
        assertTrue(controller.dormant)

        settings.dormantTierEnabled = false
        controller.onTick(stillnessRequiredNanos + 1)

        assertEquals(listOf(SamplingTier.DORMANT, SamplingTier.VIGILANT), tiers)
        assertFalse(controller.dormant)
        assertFalse("the way out is spent; leaving it armed would fire into a VIGILANT host", platform.motionArmed)
    }

    @Test
    fun `significant motion is what brings the stack back to VIGILANT`() {
        start()
        settleAt()
        controller.onTick(stillnessRequiredNanos)

        platform.fireMotion()

        assertEquals(listOf(SamplingTier.DORMANT, SamplingTier.VIGILANT), tiers)
        assertFalse(controller.dormant)
    }

    @Test
    fun `a device with no significant-motion sensor never enters DORMANT`() {
        platform.hasMotionSensor = false
        start()
        settleAt()

        controller.onTick(stillnessRequiredNanos)

        assertEquals("the tier would be a one-way door", emptyList<SamplingTier>(), tiers)
        assertFalse(controller.dormant)
    }

    @Test
    fun `waking up starts the ten minutes again rather than resuming them`() {
        start()
        settleAt()
        controller.onTick(stillnessRequiredNanos)
        platform.fireMotion()

        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos * 2))
    }

    @Test
    fun `a woken phone can go dormant again`() {
        start()
        settleAt()
        controller.onTick(stillnessRequiredNanos)
        platform.fireMotion()

        settleAt(sinceNanos = 700_000_000_000L)
        controller.onTick(700_000_000_000L + stillnessRequiredNanos)

        assertEquals(
            listOf(SamplingTier.DORMANT, SamplingTier.VIGILANT, SamplingTier.DORMANT),
            tiers,
        )
        assertTrue(platform.motionArmed)
    }

    @Test
    fun `the way out is armed before the accelerometer goes, never after`() {
        start()
        settleAt()

        controller.onTick(stillnessRequiredNanos)

        assertEquals("armMotion", platform.calls.last())
        assertTrue(platform.motionArmed)
        assertEquals(listOf(SamplingTier.DORMANT), tiers)
    }

    @Test
    fun `stationary detection is re-armed after the movement that invalidated it`() {
        platform.isCharging = false
        start()
        settleAt()
        platform.fireStationary()
        assertFalse("a one-shot sensor is spent once it fires", platform.stationaryArmed)

        controller.onSample(accelSample(timestampNanos = 1_000_000_000L, svmG = 1.5f))

        assertTrue("without a re-arm the unplugged route dies after one use", platform.stationaryArmed)
        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos * 10))
    }

    @Test
    fun `a device with no stationary sensor still reaches DORMANT on the charger`() {
        platform.hasStationarySensor = false
        start()
        settleAt()

        controller.onTick(stillnessRequiredNanos)

        assertEquals(listOf(SamplingTier.DORMANT), tiers)
    }

    @Test
    fun `an already dormant stack is not asked to go dormant again on every tick`() {
        start()
        settleAt()
        controller.onTick(stillnessRequiredNanos)
        controller.onTick(stillnessRequiredNanos * 2)
        controller.onTick(stillnessRequiredNanos * 3)

        assertEquals(listOf(SamplingTier.DORMANT), tiers)
    }

    @Test
    fun `stop disarms both triggers so a restarted host inherits neither`() {
        start()
        settleAt()
        controller.onTick(stillnessRequiredNanos)

        controller.stop()

        assertFalse(platform.motionArmed)
        assertFalse(platform.stationaryArmed)
        assertFalse(controller.dormant)
    }

    @Test
    fun `a stopped controller decides nothing`() {
        start()
        settleAt()
        controller.stop()

        assertEquals(DormancyAction.STAY, controller.assess(stillnessRequiredNanos))
    }

    @Test
    fun `a NaN sample is not evidence that the phone is lying still`() {
        start()

        controller.onSample(accelSample(timestampNanos = 0L, svmG = Float.NaN))

        assertEquals(
            "a NaN accelerometer must not start a stillness window",
            DormancyAction.STAY,
            controller.assess(stillnessRequiredNanos),
        )
    }

    @Test
    fun `an infinite sample is not evidence either`() {
        start()

        controller.onSample(accelSample(timestampNanos = 0L, svmG = Float.POSITIVE_INFINITY))

        assertEquals(
            DormancyAction.STAY,
            controller.assess(stillnessRequiredNanos),
        )
    }

    @Test
    fun `a NaN sample does not cancel a stillness window already earned`() {
        start()
        settleAt()

        controller.onSample(accelSample(timestampNanos = 1_000_000L, svmG = Float.NaN))

        assertEquals(
            DormancyAction.ENTER_DORMANT,
            controller.assess(stillnessRequiredNanos),
        )
    }
}
