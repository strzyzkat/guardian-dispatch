package com.checkyoursenior.guardian.emergency.vibration

import android.content.Context
import android.media.AudioAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import com.checkyoursenior.guardian.common.DiagnosedComponent

class AndroidVibrationPlayer(context: Context) : VibrationPlayer, DiagnosedComponent {
    private val vibrator: Vibrator? = context.getSystemService(Vibrator::class.java)

    private var running: Vibrator? = null

    var lastFailure: RuntimeException? = null
        private set

    override val diagnosticName: String = "the vibration"

    override val diagnosticFailure: String?
        get() = lastFailure?.toString()

    override fun start(pattern: VibrationPattern) {
        if (running != null) return
        val motor = vibrator
        if (motor == null || !motor.hasVibrator()) {
            lastFailure = IllegalStateException("this device has no vibrator")
            return
        }
        @Suppress("DEPRECATION")
        motor.vibrate(effectFor(motor, pattern), ALARM_ATTRIBUTES)
        running = motor
    }

    override fun stop() {
        val motor = running ?: return
        running = null
        motor.cancel()
    }

    private fun effectFor(motor: Vibrator, pattern: VibrationPattern): VibrationEffect =
        if (motor.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(
                pattern.timingsMillis.toLongArray(),
                pattern.amplitudes.toIntArray(),
                pattern.repeatIndex,
            )
        } else {
            VibrationEffect.createWaveform(
                pattern.onOffTimingsMillis.toLongArray(),
                pattern.onOffRepeatIndex,
            )
        }

    internal companion object {
        val ALARM_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .build()
    }
}
