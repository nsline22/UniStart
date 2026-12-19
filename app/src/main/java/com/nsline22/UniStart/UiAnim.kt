package com.nsline22.UniStart

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.TextView

/**
 * Shared motion language for every screen. Keeping all timings/curves here makes
 * Home, Logs and Settings feel like one app instead of three different ones.
 */
object UiAnim {

    private val numberAnimators = HashMap<TextView, ValueAnimator>()
    private val argb = ArgbEvaluator()

    /** Tactile press feedback: quick squash, springy release. */
    fun pressBounce(view: View) {
        view.animate().cancel()
        view.animate()
            .scaleX(0.95f).scaleY(0.95f)
            .setDuration(90)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                view.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(220)
                    .setInterpolator(OvershootInterpolator(2.2f))
                    .start()
            }
            .start()
    }

    /**
     * Immediate press feedback: the target starts squashing on ACTION_DOWN,
     * not after the click is delivered, and springs back on release/cancel.
     * Returns false so the view keeps its normal click/ripple handling.
     */
    private val pressAnimators = HashMap<View, ValueAnimator>()
    private val tiltAnimators = HashMap<View, ValueAnimator>()

    /**
     * @param view        the touch target
     * @param target      view that squashes/dims (defaults to the touch target)
     * @param tiltTarget  optional row that gets a small 3D tilt toward the pressed side
     * @param tiltDegrees positive = right side recedes (tilt right), negative = left
     */
    fun bindPress(
        view: View,
        target: View = view,
        tiltTarget: View? = null,
        tiltDegrees: Float = 0f,
        sink: Boolean = true
    ) {
        view.setOnTouchListener { _, event ->
            if (!view.isEnabled) return@setOnTouchListener false
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    Haptics.tap(view)
                    if (sink) {
                        animatePress(target, 0.94f, 0.82f, 70, DecelerateInterpolator())
                    }
                    if (tiltTarget != null) {
                        animateTilt(tiltTarget, tiltDegrees, 90, DecelerateInterpolator())
                    }
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    if (event.actionMasked == android.view.MotionEvent.ACTION_UP) {
                        Sounds.tap(view)
                    }
                    if (sink) {
                        animatePress(target, 1f, 1f, 260, OvershootInterpolator(2.6f))
                    }
                    if (tiltTarget != null) {
                        animateTilt(tiltTarget, 0f, 260, OvershootInterpolator(2.2f))
                    }
                }
            }
            false
        }
    }

    private fun animateTilt(target: View, degrees: Float, duration: Long, interpolator: android.animation.TimeInterpolator) {
        tiltAnimators.remove(target)?.cancel()
        if (target.cameraDistance == 0f) {
            target.cameraDistance = 8000f * target.resources.displayMetrics.density
        }
        val from = target.rotationY
        val animator = ValueAnimator.ofFloat(from, degrees)
        animator.duration = duration
        animator.interpolator = interpolator
        animator.addUpdateListener { target.rotationY = it.animatedValue as Float }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (tiltAnimators[target] === animator) tiltAnimators.remove(target)
            }
        })
        tiltAnimators[target] = animator
        animator.start()
    }

    private fun animatePress(
        target: View,
        toScale: Float,
        toAlpha: Float,
        duration: Long,
        interpolator: android.animation.TimeInterpolator
    ) {
        pressAnimators.remove(target)?.cancel()
        val fromScale = target.scaleX
        val fromAlpha = target.alpha
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = duration
        animator.interpolator = interpolator
        animator.addUpdateListener {
            val fraction = (it.animatedValue as Float).coerceIn(-0.2f, 1.2f)
            val scale = fromScale + (toScale - fromScale) * fraction
            target.scaleX = scale
            target.scaleY = scale
            target.alpha = (fromAlpha + (toAlpha - fromAlpha) * fraction).coerceIn(0f, 1f)
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (pressAnimators[target] === animator) pressAnimators.remove(target)
            }
        })
        pressAnimators[target] = animator
        animator.start()
    }

    /**
     * Rolling digit/value change: the old value slides down out of the view and
     * the new one enters from above. Used for the clock, statuses and telemetry.
     */
    fun setTextSlide(view: TextView, newText: String, duration: Long = 190) {
        if (view.text.toString() == newText) return
        view.animate().cancel()
        val offset = view.textSize * 0.58f
        view.animate()
            .alpha(0f)
            .translationY(offset)
            .setDuration((duration * 0.45f).toLong())
            .setInterpolator(DecelerateInterpolator(1.7f))
            .withEndAction {
                view.text = newText
                view.alpha = 0f
                view.translationY = -offset
                view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(duration)
                    .setInterpolator(DecelerateInterpolator(1.4f))
                    .start()
            }
            .start()
    }

    /** Cross-fade + tiny vertical slide whenever a status value changes. */
    fun setTextAnimated(view: TextView, newText: String) {
        if (view.text.toString() == newText) return
        view.animate().cancel()
        view.animate()
            .alpha(0f).translationY(-6f)
            .setDuration(100)
            .withEndAction {
                view.text = newText
                view.translationY = 6f
                view.animate()
                    .alpha(1f).translationY(0f)
                    .setDuration(150)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

    /** Gentle alpha/vertical crossfade for the clock (updates every second). */
    fun setTextTicker(view: TextView, newText: String) {
        if (view.text.toString() == newText) return
        view.animate().cancel()
        view.animate()
            .alpha(0.25f)
            .translationY(-5f)
            .setDuration(110)
            .withEndAction {
                view.text = newText
                view.translationY = 5f
                view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(190)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

    /** Alias kept for older call sites. */
    fun setTextCrossfade(view: TextView, newText: String) = setTextTicker(view, newText)

    /** Count-up animation for numeric values (fuel %, voltage, temperatures). */
    fun animateNumber(
        view: TextView,
        from: Float,
        to: Float,
        duration: Long = 550,
        formatter: (Float) -> String
    ) {
        numberAnimators.remove(view)?.cancel()
        val animator = ValueAnimator.ofFloat(from, to)
        animator.duration = duration
        animator.interpolator = DecelerateInterpolator(1.7f)
        animator.addUpdateListener { view.text = formatter(it.animatedValue as Float) }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (numberAnimators[view] === animator) numberAnimators.remove(view)
            }
        })
        numberAnimators[view] = animator
        animator.start()
    }

    fun cancelNumber(view: TextView) {
        numberAnimators.remove(view)?.cancel()
    }

    /** Smoothly blends a tint between two colors. */
    fun tintAnimated(view: ImageView, fromColor: Int, toColor: Int, duration: Long = 300) {
        val animator = ValueAnimator.ofObject(argb, fromColor, toColor)
        animator.duration = duration
        animator.addUpdateListener { view.setColorFilter(it.animatedValue as Int) }
        animator.start()
    }

    /** Staggered rise-in used whenever a tab becomes visible. */
    fun entrance(views: List<View>, startDelay: Long = 60, step: Long = 55, fromY: Float = 24f) {
        views.forEachIndexed { index, view ->
            view.animate().cancel()
            view.alpha = 0f
            view.translationY = fromY
            view.animate()
                .alpha(1f).translationY(0f)
                .setStartDelay(startDelay + index * step)
                .setDuration(360)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .start()
        }
    }

    /** Staggered entrance for every visible direct child of a container. */
    fun entranceChildren(
        group: ViewGroup,
        startDelay: Long = 80,
        step: Long = 80,
        fromY: Float = 26f
    ) {
        val views = (0 until group.childCount)
            .map { group.getChildAt(it) }
            .filter { it.visibility == View.VISIBLE }
        entrance(views, startDelay, step, fromY)
    }

    /** Soft scale pulse (e.g. the selected nav icon). */
    fun pop(view: View) {
        view.animate().cancel()
        view.animate()
            .scaleX(1.16f).scaleY(1.16f)
            .setDuration(120)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                view.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(240)
                    .setInterpolator(OvershootInterpolator(2.4f))
                    .start()
            }
            .start()
    }

    fun blend(from: Int, to: Int, fraction: Float): Int =
        argb.evaluate(fraction.coerceIn(0f, 1f), from, to) as Int
}
