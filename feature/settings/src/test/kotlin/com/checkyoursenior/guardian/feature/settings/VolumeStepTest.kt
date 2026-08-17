package com.checkyoursenior.guardian.feature.settings

import com.checkyoursenior.guardian.service.AlarmSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeStepTest {
    @Test
    fun `every step the screen offers is one the store will keep`() {
        VolumeStep.entries.forEach { step ->
            assertTrue(
                "$step is ${step.percent}%, below the ${AlarmSettings.MIN_SIREN_VOLUME_PERCENT}% floor",
                step.percent >= AlarmSettings.MIN_SIREN_VOLUME_PERCENT,
            )
            assertTrue("$step exceeds full scale", step.percent <= AlarmSettings.DEFAULT_SIREN_VOLUME_PERCENT)
        }
    }

    @Test
    fun `the loudest step is full scale, and the default is the loudest`() {
        assertEquals(AlarmSettings.DEFAULT_SIREN_VOLUME_PERCENT, VolumeStep.LOUD.percent)
        assertEquals(VolumeStep.LOUD, VolumeStep.nearest(AlarmSettings.DEFAULT_SIREN_VOLUME_PERCENT))
    }

    @Test
    fun `each step reads back as itself`() {
        VolumeStep.entries.forEach { assertEquals(it, VolumeStep.nearest(it.percent)) }
    }

    @Test
    fun `a volume between two steps shows as the nearer step`() {
        assertEquals(VolumeStep.QUIET, VolumeStep.nearest(VolumeStep.QUIET.percent + 1))
        assertEquals(VolumeStep.LOUD, VolumeStep.nearest(VolumeStep.LOUD.percent - 1))
    }

    @Test
    fun `a volume below every step is the quietest step`() {
        assertEquals(VolumeStep.QUIET, VolumeStep.nearest(0))
    }

    @Test
    fun `a volume above full scale is the loudest step`() {
        assertEquals(VolumeStep.LOUD, VolumeStep.nearest(500))
    }

    @Test
    fun `the steps are offered from quietest to loudest`() {
        assertEquals(VolumeStep.entries.sortedBy { it.percent }, VolumeStep.entries.toList())
    }
}
