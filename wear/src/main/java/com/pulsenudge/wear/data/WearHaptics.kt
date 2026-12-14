package com.pulsenudge.wear.data

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            v.vibrate(effect, attrs)
        } else {
            v.vibrate(effect)
        }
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
            style == HapticStyle.SUBTLE -> VibrationEffect.createWaveform(
                longArrayOf(0, 150, 100, 150),
                intArrayOf(0, 140, 0, 160),
                -1
            )
            style == HapticStyle.STRONG -> VibrationEffect.createWaveform(
                longArrayOf(0, 400, 140, 400, 140, 500),
                intArrayOf(0, 255, 0, 255, 0, 255),
                -1
            )
            else -> VibrationEffect.createWaveform(
                longArrayOf(0, 280, 120, 280, 120, 380),
                intArrayOf(0, 220, 0, 240, 0, 255),
                -1
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            v.vibrate(effect, attrs)
        } else {
            v.vibrate(effect)
        }
    }
}