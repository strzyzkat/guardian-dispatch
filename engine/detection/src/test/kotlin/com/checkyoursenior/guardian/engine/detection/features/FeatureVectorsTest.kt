package com.checkyoursenior.guardian.engine.detection.features

import com.checkyoursenior.contract.FeatureVector
import org.junit.jupiter.api.Test
import kotlin.reflect.full.memberProperties
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeatureVectorsTest {
    @Test
    fun every_float_field_of_an_unmeasured_vector_is_NaN() {
        val vector = FeatureVectors.unmeasurable()
        val floats = FeatureVector::class.memberProperties
            .filter { it.returnType.classifier == Float::class }

        assertTrue(floats.isNotEmpty())
        floats.forEach { property ->
            val value = property.get(vector) as Float
            assertTrue(value.isNaN(), "${property.name} was $value, expected NaN")
        }
    }

    @Test
    fun every_long_and_int_field_of_an_unmeasured_vector_is_minus_one() {
        val vector = FeatureVectors.unmeasurable()
        val integrals = FeatureVector::class.memberProperties
            .filter { it.returnType.classifier == Long::class || it.returnType.classifier == Int::class }

        assertTrue(integrals.isNotEmpty())
        integrals.forEach { property ->
            val value = property.get(vector)
            val asLong = (value as? Long) ?: (value as Int).toLong()
            assertEquals(-1L, asLong, "${property.name} was $value, expected the -1 sentinel")
        }
    }

    @Test
    fun boolean_fields_default_to_false_with_their_term_dropped() {
        assertFalse(FeatureVectors.unmeasurable().preFallGaitDetected)
    }

    @Test
    fun the_sentinel_predicates_agree_with_the_sentinels_they_test() {
        assertTrue(FeatureVectors.isUnmeasurable(Float.NaN))
        assertFalse(FeatureVectors.isUnmeasurable(0f))
        assertFalse(FeatureVectors.isUnmeasurable(-1f), "-1 is a real float, not a sentinel")

        assertTrue(FeatureVectors.isUnmeasurable(-1L))
        assertFalse(FeatureVectors.isUnmeasurable(0L))

        assertTrue(FeatureVectors.isUnmeasurable(-1))
        assertFalse(FeatureVectors.isUnmeasurable(0))
    }

    @Test
    fun zero_is_never_mistaken_for_unmeasurable() {
        val measuredZero = FeatureVectors.unmeasurable().copy(
            postureChangeDeg = 0f,
            reboundPeakCount = 0,
            impactPulseWidthNanos = 0L,
        )

        assertFalse(FeatureVectors.isUnmeasurable(measuredZero.postureChangeDeg))
        assertFalse(FeatureVectors.isUnmeasurable(measuredZero.reboundPeakCount))
        assertFalse(FeatureVectors.isUnmeasurable(measuredZero.impactPulseWidthNanos))
    }
}
