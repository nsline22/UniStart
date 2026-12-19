package com.nsline22.UniStart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils

/**
 * Soft transition under the shared top bar: opaque background at the top,
 * fading to transparent over the first few dp of the current page. Keeps the
 * header from ending as a hard horizontal cut, especially over scrolling
 * Settings content.
 */
class TopBarFadeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backgroundColor = ThemeColors.color(context, R.attr.usBackground)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        paint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            backgroundColor,
            ColorUtils.setAlphaComponent(backgroundColor, 0),
            Shader.TileMode.CLAMP
        )
        // A soft shadow on top of the fade makes the header boundary visible
        // even when the page below it is empty or the same color.
        shadowPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            intArrayOf(
                Color.argb(18, 0, 0, 0),
                Color.argb(5, 0, 0, 0),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), shadowPaint)
    }
}
