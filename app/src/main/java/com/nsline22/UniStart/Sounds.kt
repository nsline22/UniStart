package com.nsline22.UniStart

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.View

/** Short, bundled button click with an independent Settings switch. */
object Sounds {

    const val KEY_ENABLED = "sound_enabled"

    private var pool: SoundPool? = null
    private var clickId = 0
    private var loaded = false

    fun enabled(context: Context): Boolean =
        ThemeManager.prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        ThemeManager.prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun tap(view: View) {
        val context = view.context
        if (!enabled(context)) return
        try {
            ensurePool(context.applicationContext)
            if (loaded) {
                pool?.play(clickId, 0.65f, 0.65f, 1, 0, 1f)
            }
        } catch (_: Exception) {
        }
    }

    /** Preload the click so the very first button press already has sound. */
    fun warmUp(context: Context) {
        try {
            ensurePool(context.applicationContext)
        } catch (_: Exception) {
        }
    }

    private fun ensurePool(context: Context) {
        if (pool != null) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        pool = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(attributes)
            .build()
            .apply {
                setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        clickId = sampleId
                        loaded = true
                    }
                }
                load(context, R.raw.click, 1)
            }
    }
}
