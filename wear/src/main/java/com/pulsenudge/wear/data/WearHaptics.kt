package com.pulsenudge.wear.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object WearHaptics {
    private fun vibrator(context: Context): Vibrator {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    fun playTap(context: Context, strong: Boolean = false) {
        val prefs = WearPrefs(context)
        if (!prefs.isTapHapticsEnabled()) return
        val v = vibrator(context)
        val effect = if (strong) {
            VibrationEffect.createOneShot(32L, 175)
        } else {
            VibrationEffect.createOneShot(18L, 110)
        }
        v.vibrate(effect)
    }

    fun playNudge(context: Context, styleOverride: HapticStyle? = null, celebration: Boolean = false) {
        val style = styleOverride ?: WearPrefs(context).getHapticStyle()
        if (style == HapticStyle.OFF) return
        val v = vibrator(context)

        val effect = when {
            celebration -> VibrationEffect.createWaveform(
                longArrayOf(0, 65, 45, 65, 45, 140),
                intArrayOf(0, 160, 0, 210, 0, 255),
                -1
            )
            style == HapticStyle.SUBTLE -> VibrationEffect.createOneShot(70L, 115)
            style == HapticStyle.STRONG -> VibrationEffect.createOneShot(220L, 255)
            else -> VibrationEffect.createWaveform(
                longArrayOf(0, 110, 85, 170),
                intArrayOf(0, 185, 0, 255),
                -1
            )
        }
        v.vibrate(effect)
    }
}