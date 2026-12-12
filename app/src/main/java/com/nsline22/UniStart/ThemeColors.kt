package com.nsline22.UniStart

import android.content.Context
import android.graphics.Color
import androidx.annotation.AttrRes

/** Resolves the theme design tokens at runtime (for custom views and dialogs). */
object ThemeColors {

    fun color(context: Context, @AttrRes attr: Int): Int {
        val typed = context.obtainStyledAttributes(intArrayOf(attr))
        return try {
            typed.getColor(0, Color.MAGENTA)
        } finally {
            typed.recycle()
        }
    }
}
