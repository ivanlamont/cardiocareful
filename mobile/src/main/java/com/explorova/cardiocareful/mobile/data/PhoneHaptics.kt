package com.explorova.cardiocareful.mobile.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.explorova.cardiocareful.engine.AlertPattern

/**
 * Plays a watch haptic pattern on the phone, as a rough preview. Phone motors feel different
 * from the watch's, so "Test on watch" is the real check.
 */
class PhoneHaptics(context: Context) {
    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    val available: Boolean get() = vibrator.hasVibrator()

    fun preview(pattern: AlertPattern) {
        if (!available) return
        val once = pattern.withoutRepeat()
        // Without amplitude control, play every non-silent step at the motor's default strength.
        val amplitudes =
            if (vibrator.hasAmplitudeControl()) {
                once.amplitudes
            } else {
                once.amplitudes.map { if (it == 0) 0 else VibrationEffect.DEFAULT_AMPLITUDE }.toIntArray()
            }
        vibrator.cancel()
        vibrator.vibrate(VibrationEffect.createWaveform(once.timings, amplitudes, -1))
    }
}
