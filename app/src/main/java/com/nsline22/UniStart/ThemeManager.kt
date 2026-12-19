package com.nsline22.UniStart

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.color.DynamicColors

/**
 * Single source of truth for the visual style.
 *
 * Two styles are available:
 *  - LEGACY   — blue accent, static. Used automatically on Android 7–11 (and
 *               selectable on 12+).
 *  - MATERIAL — Material/stock. On Android 12+ it can pull the accent colors
 *               from the wallpaper (Material You).
 *
 * Android 7–11 are forced to Legacy: Material You and the newer Material
 * components are not offered there. Light/dark always follows the system.
 */
object ThemeManager {

    const val PREFS = "UniStartPrefs"

    const val KEY_STYLE = "theme_style"
    const val KEY_WALLPAPER = "theme_wallpaper"
    const val KEY_MODE = "theme_mode"

    const val STYLE_LEGACY = "legacy"
    const val STYLE_MATERIAL = "stock"
    // Alias kept for older call sites.
    const val STYLE_STOCK = STYLE_MATERIAL

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Android 7–11 always get Legacy (blue). On 12+ the user can pick Legacy
     * or Material; an old "brand" value migrates to Legacy.
     */
    fun style(context: Context): String {
        if (!materialYouSupported()) return STYLE_LEGACY
        return when (prefs(context).getString(KEY_STYLE, STYLE_MATERIAL)) {
            STYLE_LEGACY, "brand" -> STYLE_LEGACY
            else -> STYLE_MATERIAL
        }
    }

    fun isStock(context: Context) = style(context) == STYLE_MATERIAL
    fun isMaterial(context: Context) = style(context) == STYLE_MATERIAL
    fun isLegacy(context: Context) = style(context) == STYLE_LEGACY

    fun materialYouSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * Wallpaper colors are only meaningful for the stock theme on Android 12+.
     * On older versions the flag is ignored (which also "forbids" Material You there).
     */
    fun wallpaperEnabled(context: Context): Boolean =
        materialYouSupported() && isStock(context) && prefs(context).getBoolean(KEY_WALLPAPER, true)

    fun isLightTheme(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) !=
            Configuration.UI_MODE_NIGHT_YES

    fun themeRes(context: Context): Int =
        if (isMaterial(context)) R.style.Theme_UniStart_Stock else R.style.Theme_UniStart_Legacy

    /** Must be called before super.onCreate() so inflation uses the right palette. */
    fun applyTheme(activity: android.app.Activity) {
        activity.setTheme(themeRes(activity))
        if (isStock(activity) && wallpaperEnabled(activity)) {
            // Applies ThemeOverlay.Material3.DynamicColors.* (API 31+) which points the
            // Material color roles at the wallpaper palette. Our ?attr/us* tokens follow.
            runCatching { DynamicColors.applyToActivityIfAvailable(activity) }
        }
    }

    /** Status/navigation bar colors and icon contrast for the active palette. */
    fun applySystemBars(activity: android.app.Activity) {
        val apply = {
            val window = activity.window
            val light = isLightTheme(activity)
            val background = ThemeColors.color(activity, R.attr.usBackground)
            val surface = ThemeColors.color(activity, R.attr.usSurface)

            @Suppress("DEPRECATION")
            run {
                window.statusBarColor = background
                window.navigationBarColor = surface
            }

            val controller = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = light
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                controller.isAppearanceLightNavigationBars = light
            } else {
                // Android 7.x cannot tint nav-bar buttons; keep the bar dark for contrast.
                window.navigationBarColor = android.graphics.Color.BLACK
                controller.isAppearanceLightNavigationBars = false
            }
        }
        apply()
        // Re-apply after the window is attached: AppCompat can swap the night
        // configuration after the first onCreate pass.
        activity.window.decorView.post(apply)
    }

    /** Light/dark always follows the system, as requested. */
    fun applyNightMode(context: Context) {
        // Clear the mode key left by older builds that offered a manual override.
        prefs(context).edit().remove(KEY_MODE).apply()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    }

    fun setStyle(context: Context, value: String) {
        val allowed = if (materialYouSupported()) value else STYLE_LEGACY
        prefs(context).edit().putString(KEY_STYLE, allowed).apply()
    }

    fun setWallpaper(context: Context, enabled: Boolean) {
        val allowed = enabled && materialYouSupported()
        prefs(context).edit().putBoolean(KEY_WALLPAPER, allowed).apply()
    }

    /** Changes the style and recreates the activity so every view re-inflates. */
    fun applyStyleAndRecreate(activity: android.app.Activity, value: String) {
        if (!materialYouSupported()) {
            // Android 7–11: Legacy is the only theme, Material is not offered.
            setStyle(activity, STYLE_LEGACY)
            return
        }
        setStyle(activity, value)
        activity.recreate()
    }
}
