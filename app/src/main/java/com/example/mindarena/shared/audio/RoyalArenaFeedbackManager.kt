package com.example.mindarena.shared.audio

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.domain.util.SoundEffectManager
import com.example.domain.util.ToneSpec

/**
 * Shared audio & haptic feedback coordinator for Royal Ludo, Snakes & Ladders, and Card Games.
 * Respects per-module sound & vibration preferences and safely no-ops in headless JVM tests.
 */
object RoyalArenaFeedbackManager {

    fun playDiceRoll(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playCustomTones(
                listOf(
                    ToneSpec(frequencyHz = 440.0, durationMs = 28, amplitude = 0.20, startDelayMs = 0),
                    ToneSpec(frequencyHz = 554.37, durationMs = 28, amplitude = 0.22, startDelayMs = 38),
                    ToneSpec(frequencyHz = 659.25, durationMs = 34, amplitude = 0.25, startDelayMs = 76),
                    ToneSpec(frequencyHz = 880.0, durationMs = 50, amplitude = 0.28, startDelayMs = 116)
                )
            )
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 22L, heavy = false)
    }

    fun playTokenStep(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playCustomTones(
                listOf(
                    ToneSpec(frequencyHz = 783.99, durationMs = 32, amplitude = 0.22, startDelayMs = 0),
                    ToneSpec(frequencyHz = 987.77, durationMs = 42, amplitude = 0.24, startDelayMs = 28)
                )
            )
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 16L, heavy = false)
    }

    fun playCapture(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playCustomTones(
                listOf(
                    ToneSpec(frequencyHz = 587.33, durationMs = 55, amplitude = 0.30, startDelayMs = 0),
                    ToneSpec(frequencyHz = 880.0, durationMs = 70, amplitude = 0.34, startDelayMs = 50),
                    ToneSpec(frequencyHz = 1174.66, durationMs = 110, amplitude = 0.36, startDelayMs = 110)
                )
            )
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 45L, heavy = true)
    }

    fun playLadderClimb(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playCustomTones(
                listOf(
                    ToneSpec(frequencyHz = 523.25, durationMs = 48, amplitude = 0.26, startDelayMs = 0),
                    ToneSpec(frequencyHz = 659.25, durationMs = 48, amplitude = 0.28, startDelayMs = 50),
                    ToneSpec(frequencyHz = 783.99, durationMs = 54, amplitude = 0.30, startDelayMs = 100),
                    ToneSpec(frequencyHz = 1046.50, durationMs = 120, amplitude = 0.34, startDelayMs = 155)
                )
            )
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 35L, heavy = true)
    }

    fun playSnakeSlide(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playCustomTones(
                listOf(
                    ToneSpec(frequencyHz = 698.46, durationMs = 55, amplitude = 0.28, startDelayMs = 0),
                    ToneSpec(frequencyHz = 523.25, durationMs = 60, amplitude = 0.28, startDelayMs = 55),
                    ToneSpec(frequencyHz = 392.00, durationMs = 75, amplitude = 0.28, startDelayMs = 115),
                    ToneSpec(frequencyHz = 293.66, durationMs = 120, amplitude = 0.30, startDelayMs = 185)
                )
            )
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 48L, heavy = true)
    }

    fun playCardFlip(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playCustomTones(
                listOf(
                    ToneSpec(frequencyHz = 920.0, durationMs = 18, amplitude = 0.18, startDelayMs = 0),
                    ToneSpec(frequencyHz = 1240.0, durationMs = 24, amplitude = 0.18, startDelayMs = 18)
                )
            )
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 14L, heavy = false)
    }

    fun playTurnNotice(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playCustomTones(
                listOf(
                    ToneSpec(frequencyHz = 880.0, durationMs = 45, amplitude = 0.22, startDelayMs = 0),
                    ToneSpec(frequencyHz = 1174.66, durationMs = 80, amplitude = 0.24, startDelayMs = 50)
                )
            )
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 18L, heavy = false)
    }

    fun playMatchWin(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playAchievementChime()
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 65L, heavy = true)
    }

    fun playError(context: Context, soundEnabled: Boolean, hapticEnabled: Boolean) {
        if (soundEnabled) {
            SoundEffectManager.playErrorTone()
        }
        if (hapticEnabled) triggerHaptic(context, durationMs = 30L, heavy = false)
    }

    @Suppress("DEPRECATION")
    private fun triggerHaptic(context: Context, durationMs: Long, heavy: Boolean) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return@runCatching
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (heavy) VibrationEffect.DEFAULT_AMPLITUDE else 96
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                vibrator.vibrate(durationMs)
            }
        }
    }
}
