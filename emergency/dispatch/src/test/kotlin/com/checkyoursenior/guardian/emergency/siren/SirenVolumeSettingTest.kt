package com.checkyoursenior.guardian.emergency.siren

import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import org.junit.Assert.assertEquals
import org.junit.Test

class SirenVolumeSettingTest {
    private val clock = VirtualClock(startNanos = 7 * 3_600_000_000_000L)
    private val scheduler = VirtualScheduler(clock)
    private val player = RecordingSirenPlayer()

    private var maxVolume = 1.0f
    private val siren = Siren(player, scheduler, clock) { SirenConfig(maxVolume = maxVolume) }

    @Test
    fun `a volume chosen before the alarm sounds is the one it reaches`() {
        maxVolume = 0.4f

        siren.start()
        clock.advanceByMillis(3_000L)

        assertEquals(0.4f, player.volumes.last(), 0.001f)
    }

    @Test
    fun `a volume changed between two alarms applies to the second`() {
        siren.start()
        clock.advanceByMillis(3_000L)
        siren.stop()

        maxVolume = 0.2f
        siren.start()
        clock.advanceByMillis(3_000L)

        assertEquals(0.2f, player.volumes.last(), 0.001f)
    }

    @Test
    fun `a volume changed while the alarm is sounding does not retarget the ramp`() {
        siren.start()
        maxVolume = 0.1f

        clock.advanceByMillis(3_000L)

        assertEquals(1.0f, player.volumes.last(), 0.001f)
    }
}
