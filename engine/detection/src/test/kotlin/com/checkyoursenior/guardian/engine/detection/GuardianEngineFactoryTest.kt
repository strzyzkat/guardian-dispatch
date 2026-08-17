package com.checkyoursenior.guardian.engine.detection

import com.checkyoursenior.contract.DeviceSensorProfile
import com.checkyoursenior.contract.EngineConfig
import com.checkyoursenior.contract.EngineState
import com.checkyoursenior.contract.FallDetectionEngineFactory
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import java.util.ServiceLoader
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GuardianEngineFactoryTest : EngineTestSupport() {
    @Test
    fun the_factory_is_discoverable_through_the_service_loader() {
        val factories = ServiceLoader.load(FallDetectionEngineFactory::class.java).toList()

        assertEquals(1, factories.size, "expected exactly one registered factory, got ${factories.map { it.id }}")
    }

    @Test
    fun the_factory_has_the_stable_identifier_the_reports_are_keyed_on() {
        val factory = ServiceLoader.load(FallDetectionEngineFactory::class.java).single()

        assertEquals("guardian-rules-v1", factory.id)
    }

    @Test
    fun the_loaded_factory_builds_a_working_engine_from_the_three_contract_arguments() {
        val factory = ServiceLoader.load(FallDetectionEngineFactory::class.java).single()

        val engine = factory.create(EngineConfig(), clock, scheduler)

        assertNotNull(engine)
        assertEquals(EngineState.IDLE, engine.state)
        assertEquals(EngineConfig(), engine.config)
    }

    @Test
    fun the_engine_keeps_the_config_it_was_handed_rather_than_a_default() {
        val swept = EngineConfig(fallConfidenceThreshold = 0.31f, dropVetoThreshold = 0.99f)
        val factory = ServiceLoader.load(FallDetectionEngineFactory::class.java).single()

        val engine = factory.create(swept, clock, scheduler)

        assertEquals(0.31f, engine.config.fallConfidenceThreshold)
        assertEquals(0.99f, engine.config.dropVetoThreshold)
    }

    @Test
    fun each_call_builds_a_fresh_engine() {
        val factory = ServiceLoader.load(FallDetectionEngineFactory::class.java).single()

        val first = factory.create(EngineConfig(), clock, scheduler)
        val second = factory.create(EngineConfig(), clock, scheduler)

        assertTrue(first !== second)
    }

    @Test
    fun `the loaded engine runs a whole trace and reports the fall`() {
        val factory = ServiceLoader.load(FallDetectionEngineFactory::class.java).single()
        val engine = factory.create(EngineConfig(), clock, scheduler)

        engine.start(DeviceSensorProfile.CONSERVATIVE_DEFAULT, sink)
        engine.play(humanFall())

        val verdict = falls.single().verdict
        assertTrue(verdict.isFall, verdict.explanation)
        assertEquals(null, verdict.suppressionReason)
        assertEquals(EngineState.FALL_CONFIRMED, engine.state)
        assertTrue(verdict.features.impactPeakG > EngineConfig().impactMinPeakG, "impact peak")
        assertTrue(verdict.features.postureChangeDeg > 45f, "posture change")
        assertTrue(verdict.impactTimestampNanos > 0L, "impact timestamp")
    }

    @Test
    fun `the loaded engine refuses the same trace when it is a dropped phone`() {
        val factory = ServiceLoader.load(FallDetectionEngineFactory::class.java).single()
        val engine = factory.create(EngineConfig(), clock, scheduler)

        engine.start(fastDevice, sink)
        engine.play(deviceDrop())

        assertTrue(falls.isEmpty(), "a dropped phone must not alarm: ${falls.map { it.verdict.explanation }}")
        assertTrue(
            soleReason in setOf(SuppressionReason.LOW_CONFIDENCE, SuppressionReason.CLASSIFIED_AS_DEVICE_DROP),
            "suppression reason was $soleReason",
        )
    }
}
