package com.nsline22.UniStart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.min

/**
 * Subtle short divider used between the control and telemetry groups.
 * The line is centered and drawn with the theme's divider color, so it can
 * fade in together with the rest of the Home entrance animation.
 */
class SectionDividerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        strokeCap = Paint.Cap.ROUND
        val base = ThemeColors.color(context, R.attr.usDivider)
        color = ColorUtils.setAlphaComponent(base, 150)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val centerY = height / 2f
        val lineWidth = min(width.toFloat(), 140f * density)
        val startX = (width - lineWidth) / 2f
        canvas.drawLine(startX, centerY, startX + lineWidth, centerY, linePaint)
    }
}
