package com.example.capture

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile haptic feedback controller using Android VibrationEffect APIs (minSdk 26+).
 * Gives distinct physical confirmation for Scan / Key Shot, Wave Clear, Level Clear Victory,
 * and Emergency Stop / Shake-to-Stop without distracting audio.
 */
class HapticFeedbackHelper(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun pulseToggle(enabled: Boolean) {
        if (!enabled) return
        vibrateOneShot(durationMs = 18L, amplitude = 95)
    }

    fun pulseAction(enabled: Boolean) {
        if (!enabled) return
        vibrateOneShot(durationMs = 28L, amplitude = 150)
    }

    fun pulseVictory(enabled: Boolean) {
        if (!enabled) return
        vibrateWaveform(
            timings = longArrayOf(0L, 45L, 55L, 75L),
            amplitudes = intArrayOf(0, 165, 0, 235)
        )
    }

    fun pulseEmergencyStop(enabled: Boolean) {
        if (!enabled) return
        vibrateWaveform(
            timings = longArrayOf(0L, 65L, 45L, 65L),
            amplitudes = intArrayOf(0, 240, 0, 240)
        )
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            val amp = if (vib.hasAmplitudeControl()) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
            vib.vibrate(VibrationEffect.createOneShot(durationMs, amp))
        }
    }

    private fun vibrateWaveform(timings: LongArray, amplitudes: IntArray) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            val effect = if (vib.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            vib.vibrate(effect)
        }
    }
}
