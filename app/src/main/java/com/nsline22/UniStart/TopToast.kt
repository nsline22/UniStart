package com.nsline22.UniStart

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat

/**
 * Frosted-glass notification banner shown at the TOP of the screen.
 * Replaces bottom Snackbars: slightly translucent, rounded, outlined and elevated.
 */
object TopToast {

    private const val TAG = "uni_start_top_toast"

    fun show(activity: Activity, message: String) {
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return

        // Only one banner at a time — remove the previous one immediately.
        (root.findViewWithTag<View>(TAG))?.let { previous ->
            (previous.parent as? ViewGroup)?.removeView(previous)
        }

        val context = activity
        val dp = context.resources.displayMetrics.density

        val banner = TextView(context).apply {
            tag = TAG
            text = message
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(ThemeColors.color(context, R.attr.usOnGlass))
            textSize = 14f
            typeface = ResourcesCompat.getFont(context, R.font.quicksand_medium) ?: Typeface.DEFAULT
            includeFontPadding = false
            setLineSpacing(dp * 2f, 1f)
            setPadding((dp * 18).toInt(), (dp * 12).toInt(), (dp * 18).toInt(), (dp * 12).toInt())
            background = context.getDrawable(R.drawable.bg_glass_banner)
            elevation = dp * 8f
            alpha = 0f
            translationY = -dp * 18f
        }

        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP
            marginStart = (dp * 16).toInt()
            marginEnd = (dp * 16).toInt()
            val header = activity.findViewById<View>(R.id.topBar)
            topMargin = (header?.height ?: 0) + (dp * 8).toInt()
        }

        root.addView(banner, params)
        banner.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(220)
            .setInterpolator(DecelerateInterpolator())
            .start()

        banner.postDelayed({ dismiss(banner) }, 2400)
    }

    private fun dismiss(banner: View) {
        if (banner.parent == null) return
        banner.animate()
            .alpha(0f)
            .translationY(-dp(banner, 14f))
            .setDuration(180)
            .withEndAction {
                (banner.parent as? ViewGroup)?.removeView(banner)
            }
            .start()
    }

    private fun dp(view: View, value: Float) = value * view.resources.displayMetrics.density
}

/** Finds the Activity behind any (wrapped) View context. */
fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}
