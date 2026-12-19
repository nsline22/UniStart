package com.nsline22.UniStart

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View

/** Central haptic feedback with a user-facing on/off switch. */
object Haptics {

    const val KEY_ENABLED = "haptics_enabled"

    fun enabled(context: Context): Boolean =
        ThemeManager.prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        ThemeManager.prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /**
     * Short vibration for buttons, pills and cards.
     *
     * Uses the Vibrator directly and a hardware-feedback usage. This matters on
     * devices where "Vibrate on touch" is disabled in system settings: plain
     * performHapticFeedback (and the default TOUCH vibration usage) is ignored
     * there, while our in-app haptic switch should still work independently.
     */
    @Suppress("DEPRECATION")
    fun tap(view: View) {
        val context = view.context
        if (!enabled(context)) return
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return

            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    val attributes = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
                        .build()
                    vibrator.vibrate(VibrationEffect.createOneShot(32L, 180), attributes)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    val attributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .build()
                    vibrator.vibrate(VibrationEffect.createOneShot(32L, 180), attributes)
                }
                else -> vibrator.vibrate(32L)
            }
        } catch (_: Exception) {
            // Some devices can reject vibration (e.g. restricted profile).
        }
    }
}
