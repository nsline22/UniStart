package com.nsline22.UniStart

import android.view.View

/** Combined press feedback: vibration and click sound (both switchable in Settings). */
object Feedback {
    fun tap(view: View) {
        Haptics.tap(view)
        Sounds.tap(view)
    }
}
