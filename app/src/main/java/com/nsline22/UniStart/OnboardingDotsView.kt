package com.nsline22.UniStart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.ceil
import kotlin.math.max

/**
 * Onboarding page indicator: a row of round dots with a single round active dot
 * that glides from one position to the next as the pager scrolls.
 *
 * Feed it the pager's scroll position via [setProgress] (`position + positionOffset`
 * from ViewPager2's `onPageScrolled`) so the active circle travels with the swipe
 * instead of jumping pages or stretching into an oval. The active dot is slightly
 * larger than the inactive ones but always a perfect circle.
 */
class OnboardingDotsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dotSize = resources.getDimensionPixelSize(R.dimen.dot_size).toFloat()
    private val dotMargin = resources.getDimensionPixelSize(R.dimen.dot_margin).toFloat()

    /** Center-to-center distance, matching the old LinearLayout dots (size + 2 × margin). */
    private val pitch = dotSize + dotMargin * 2f

    /** Inactive dots keep the old 8dp size; the active dot is 10dp — both are circles. */
    private val inactiveRadius = dotSize / 2f
    private val activeRadius = dotSize * 0.625f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private var activeColor = 0
    private var inactiveColor = 0

    private var pageCount = 0
    private var progress = 0f

    init {
        // Purely decorative: never intercept touches meant for the pager.
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        refreshColors()
    }

    /** Number of dots, usually the pager adapter's item count. Call before [setProgress]. */
    fun setPageCount(count: Int) {
        val safeCount = count.coerceAtLeast(0)
        if (pageCount == safeCount) return
        pageCount = safeCount
        progress = progress.coerceIn(0f, maxProgress())
        requestLayout()
        invalidate()
    }

    /**
     * Moves the active circle. [progress] is a page position: `0f` is the first dot,
     * `1.5f` is halfway between the second and third, matching ViewPager2's
     * `position + positionOffset`.
     */
    fun setProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, maxProgress())
        if (this.progress == clamped) return
        this.progress = clamped
        invalidate()
    }

    private fun maxProgress(): Float = (pageCount - 1).coerceAtLeast(0).toFloat()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Re-resolve the design tokens so recreated activities / re-applied themes stay in sync.
        refreshColors()
    }

    private fun refreshColors() {
        activeColor = ThemeColors.color(context, R.attr.usPrimary)
        inactiveColor = ThemeColors.color(context, R.attr.usDivider)
        invalidate()
    }

    private fun contentWidthPx(): Float =
        if (pageCount <= 0) 0f else (pageCount - 1) * pitch + activeRadius * 2f

    private fun contentHeightPx(): Float =
        if (pageCount <= 0) 0f else activeRadius * 2f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Round up so the slightly larger active circle is never clipped at the edges.
        val desiredWidth = max(
            ceil(contentWidthPx()).toInt() + paddingLeft + paddingRight,
            suggestedMinimumWidth
        )
        val desiredHeight = max(
            ceil(contentHeightPx()).toInt() + paddingTop + paddingBottom,
            suggestedMinimumHeight
        )
        setMeasuredDimension(
            View.resolveSize(desiredWidth, widthMeasureSpec),
            View.resolveSize(desiredHeight, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (pageCount <= 0) return

        val availableWidth = width - paddingLeft - paddingRight
        val availableHeight = height - paddingTop - paddingBottom
        if (availableWidth <= 0 || availableHeight <= 0) return

        val rowWidth = contentWidthPx()
        val rowLeft = paddingLeft + (availableWidth - rowWidth) / 2f
        val centerY = paddingTop + availableHeight / 2f
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL

        // Page 0 sits at the start side; in RTL the row mirrors the pager's direction.
        val firstCenterX = if (rtl) rowLeft + rowWidth - activeRadius else rowLeft + activeRadius
        val stepX = if (rtl) -pitch else pitch

        paint.color = inactiveColor
        for (index in 0 until pageCount) {
            canvas.drawCircle(firstCenterX + index * stepX, centerY, inactiveRadius, paint)
        }

        // One round active circle glides over the inactive dots.
        paint.color = activeColor
        canvas.drawCircle(firstCenterX + progress * stepX, centerY, activeRadius, paint)
    }
}
