package com.checkyoursenior.guardian.emergency.siren

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(shadows = [RecordingShadowAudioTrack::class])
class AndroidSirenPlayerTest {
    private val player = AndroidSirenPlayer()

    @After
    fun tearDown() {
        player.stop()
        RecordingShadowAudioTrack.reset()
    }

    @Test
    fun `the siren plays on the alarm usage, which is what carries it through Do Not Disturb`() {
        assertEquals(AudioAttributes.USAGE_ALARM, AndroidSirenPlayer.alarmAttributes().usage)
    }

    @Test
    fun `the content type says signal, not music, so nothing ducks or enhances it`() {
        assertEquals(
            AudioAttributes.CONTENT_TYPE_SONIFICATION,
            AndroidSirenPlayer.alarmAttributes().contentType,
        )
    }

    @Test
    fun `a whole loop of alarm audio reaches the track, as 16-bit PCM`() {
        player.start(1.0f)

        val write = RecordingShadowAudioTrack.writes.single()
        assertEquals(SirenTone.alarmPcm16().size, write.bufferBytes)
        assertEquals("the whole buffer, not a prefix", write.bufferBytes, write.sizeInBytes)
        assertEquals(AudioFormat.ENCODING_PCM_16BIT, write.encoding)
    }

    @Test
    fun `the track is playing after start and released after stop`() {
        player.start(0.05f)
        val track = liveTrack()

        assertEquals(AudioTrack.PLAYSTATE_PLAYING, track.playState)
        assertEquals(SirenTone.SAMPLE_RATE_HZ, track.sampleRate)
        assertEquals(AudioFormat.CHANNEL_OUT_MONO, track.channelConfiguration)

        player.stop()
        assertNull(player.audioTrack)
    }

    @Test
    fun `the alarm loops in hardware rather than being re-fed by this process`() {
        player.start(1.0f)

        assertEquals(1, RecordingShadowAudioTrack.writes.size)

        val loop = RecordingShadowAudioTrack.loops.single()
        assertEquals(0, loop.startInFrames)
        assertEquals(SirenTone.frameCount, loop.endInFrames)
        assertEquals(-1, loop.loopCount)
    }

    @Test
    fun `the gain the siren opens with is the gain the track is given`() {
        player.start(0.05f)

        assertEquals(listOf(0.05f), RecordingShadowAudioTrack.gains)

        player.setVolume(1.0f)
        assertEquals(listOf(0.05f, 1.0f), RecordingShadowAudioTrack.gains)
    }

    @Test
    fun `a second start does not open a second track`() {
        player.start(0.05f)
        val first = player.audioTrack

        player.start(1.0f)

        assertSame("a second AudioTrack would be a second siren", first, player.audioTrack)
        assertEquals(1, RecordingShadowAudioTrack.writes.size)
    }

    @Test
    fun `a second stop does nothing — stopping a released track throws`() {
        player.start(0.05f)
        player.stop()

        player.stop()

        assertNull(player.audioTrack)
        assertNull("the second stop must not even reach the framework", player.lastFailure)
    }

    @Test
    fun `stopping something that never started does nothing`() {
        player.stop()

        assertNull(player.audioTrack)
        assertNull(player.lastFailure)
    }

    @Test
    fun `setting the volume of a silent player is ignored rather than a crash`() {
        player.setVolume(1.0f)

        assertNull(player.audioTrack)
    }

    @Test
    fun `a siren can sound again after being stopped`() {
        player.start(0.05f)
        player.stop()

        player.start(1.0f)

        assertEquals(AudioTrack.PLAYSTATE_PLAYING, liveTrack().playState)
        assertEquals(2, RecordingShadowAudioTrack.writes.size)
    }

    @Test
    @Config(shadows = [RefusingShadowAudioTrack::class])
    fun `a device that refuses to play records the refusal instead of taking the alert down with it`() {
        player.start(1.0f)

        assertNull("a track that never started must not be held", player.audioTrack)
        assertTrue("the refusal is recorded for the diagnostics screen", player.lastFailure is IllegalStateException)
    }

    @Test
    @Config(shadows = [UnstoppableShadowAudioTrack::class])
    fun `a track that refuses to stop is released anyway, so the mixer slot comes back`() {
        UnstoppableShadowAudioTrack.reset()
        player.start(1.0f)

        player.stop()

        assertEquals("a leaked track holds a hardware slot for ever", 1, UnstoppableShadowAudioTrack.releases)
        assertTrue(player.lastFailure is IllegalStateException)
        assertNull("and the player must not still believe it is sounding", player.audioTrack)
    }

    private fun liveTrack(): AudioTrack = checkNotNull(player.audioTrack) { "expected a live AudioTrack" }
}
