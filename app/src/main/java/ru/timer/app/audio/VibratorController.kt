package ru.timer.app.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Вибрация на смене фаз и финише. */
class VibratorController(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    fun shortPulse() {
        vibrate(VibrationEffect.createOneShot(120L, DEFAULT_AMPLITUDE))
    }

    fun finishPattern() {
        vibrate(
            VibrationEffect.createWaveform(
                longArrayOf(0L, 250L, 120L, 250L, 120L, 450L),
                -1,
            ),
        )
    }

    fun errorPulse() {
        vibrate(
            VibrationEffect.createWaveform(
                longArrayOf(0L, 90L, 90L, 90L),
                -1,
            ),
        )
    }

    private fun vibrate(effect: VibrationEffect) {
        val device = vibrator ?: return
        if (!device.hasVibrator()) return
        device.vibrate(effect)
    }

    private companion object {
        const val DEFAULT_AMPLITUDE = 180
    }
}
