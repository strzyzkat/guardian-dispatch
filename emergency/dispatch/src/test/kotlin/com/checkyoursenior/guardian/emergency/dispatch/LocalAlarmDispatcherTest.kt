package com.checkyoursenior.guardian.emergency.dispatch

import com.checkyoursenior.contract.DispatchChannel
import com.checkyoursenior.guardian.common.VirtualClock
import com.checkyoursenior.guardian.common.VirtualScheduler
import com.checkyoursenior.guardian.emergency.siren.RecordingSirenPlayer
import com.checkyoursenior.guardian.emergency.siren.Siren
import com.checkyoursenior.guardian.emergency.vibration.RecordingVibrationPlayer
import com.checkyoursenior.guardian.emergency.vibration.VibrationPattern
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LocalAlarmDispatcherTest {
    private val clock = VirtualClock()
    private val scheduler = VirtualScheduler(clock)
    private val sirenPlayer = RecordingSirenPlayer()
    private val siren = Siren(sirenPlayer, scheduler, clock)
    private val vibration = RecordingVibrationPlayer()

    private val subject = LocalAlarmDispatcher(siren, vibration, scheduler)

    private val phone = target("phone", channel = DispatchChannel.LOCAL_ALARM)

    private fun TestScope.sound(): DispatchOutcome {
        var outcome: DispatchOutcome? = null
        launch { outcome = subject.send(incident(), phone, AlertKind.ALERT) }
        runCurrent()
        clock.runDueTasks()
        runCurrent()
        return requireNotNull(outcome) { "the dispatch never produced an outcome" }
    }

    @Test
    fun `dispatchNow starts the alarm here and the result says so`() = runTest {
        val outcome = sound()

        assertEquals(DispatchOutcome.Delivered(LocalAlarmDispatcher.STARTED_NOW, DispatchReason.ALARM_STARTED), outcome)
        assertTrue(siren.isSounding)
        assertTrue(vibration.isVibrating)
    }

    @Test
    fun `the work is posted to the countdown's scheduler, not run on the caller's thread`() = runTest {
        var outcome: DispatchOutcome? = null
        launch { outcome = subject.send(incident(), phone, AlertKind.ALERT) }
        runCurrent()

        assertTrue("nothing may touch the siren before the hop", sirenPlayer.log.isEmpty())
        assertNull(outcome)

        clock.runDueTasks()
        runCurrent()

        assertEquals(listOf("start"), sirenPlayer.log)
    }

    @Test
    fun `an alarm already sounding since the countdown began is left alone`() = runTest {
        siren.start()
        clock.advanceBySeconds(3.0)
        val volumeBefore = siren.volume
        vibration.start(VibrationPattern.ALARM)

        val outcome = sound()

        val expected = DispatchOutcome.Delivered(
            LocalAlarmDispatcher.SOUNDING,
            DispatchReason.ALARM_ALREADY_SOUNDING,
        )
        assertEquals(expected, outcome)
        assertEquals("the ramp must not restart at its 5 % floor", volumeBefore, siren.volume, 0f)
        assertEquals(listOf("start"), sirenPlayer.log)
        assertEquals(listOf("start", "start"), vibration.log)
    }

    @Test
    fun `the vibration is started with the alarm pattern`() = runTest {
        sound()

        assertEquals(listOf(VibrationPattern.ALARM), vibration.patterns)
    }

    @Test
    fun `a dispatch abandoned mid-hop still lets the alarm sound`() = runTest {
        val job = launch { subject.send(incident(), phone, AlertKind.ALERT) }
        runCurrent()
        assertEquals(1, scheduler.pendingCount)

        job.cancel()
        runCurrent()

        assertEquals(1, scheduler.pendingCount)
        clock.runDueTasks()
        assertEquals(
            "the local alarm is the channel that must not be lost to a busy looper",
            listOf("start"),
            sirenPlayer.log,
        )
    }

    @Test
    fun `the dispatch never stops the alarm, the open window owns its ten minutes`() = runTest {
        sound()
        clock.advanceBySeconds(600.0)

        assertTrue("nothing here may silence the room", siren.isSounding)
        assertEquals(listOf("start"), vibration.log)
    }
}
