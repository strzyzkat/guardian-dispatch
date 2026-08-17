package com.checkyoursenior.guardian.contract

import com.checkyoursenior.contract.CONTRACT_VERSION
import com.checkyoursenior.contract.FeatureVector
import com.checkyoursenior.contract.GRAVITY
import com.checkyoursenior.contract.HPA_PER_METRE
import com.checkyoursenior.contract.SensorChannel
import com.checkyoursenior.contract.SuppressionReason
import org.junit.jupiter.api.Test
import kotlin.reflect.full.primaryConstructor
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FrozenContractTest {
    @Test
    fun contract_version_is_pinned() {
        assertEquals("1.0.0", CONTRACT_VERSION)
    }

    @Test
    fun feature_vector_has_exactly_25_fields() {
        val actual = FeatureVector::class.primaryConstructor!!.parameters.size
        assertEquals(FeatureVector.FIELD_COUNT, actual, "FeatureVector.FIELD_COUNT is out of date")
        assertEquals(25, actual, "all 25 fields are required for every candidate")
    }

    @Test
    fun every_suppression_reason_is_still_present() {
        assertEquals(12, SuppressionReason.entries.size)
    }

    @Test
    fun units_are_the_ones_the_engine_assumes() {
        assertEquals(9.80665f, GRAVITY)
        assertEquals(0.1199f, HPA_PER_METRE)
        assertEquals("acc", SensorChannel.ACCELEROMETER.code)
        assertEquals("bar", SensorChannel.PRESSURE.code)
        assertTrue(SensorChannel.PRESSURE.dimensions == 1)
    }
}
