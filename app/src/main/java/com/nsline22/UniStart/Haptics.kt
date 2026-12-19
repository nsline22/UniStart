package com.nsline22.UniStart

import android.content.Context
import android.view.HapticFeedbackConstants
import android.view.View

/** Central haptic feedback with a user-facing on/off switch. */
object Haptics {

    const val KEY_ENABLED = "haptics_enabled"

    fun enabled(context: Context): Boolean =
        ThemeManager.prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        ThemeManager.prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Short tick for buttons, pills and cards. */
    fun tap(view: View) {
        if (!enabled(view.context)) return
        // Single-argument overload exists on every supported API (24+).
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }
}
