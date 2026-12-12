package com.nsline22.UniStart

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.TextView

/**
 * Small animation helpers used across the redesigned screens.
 */
object UiAnim {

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

    /** Gentle alpha-only crossfade for frequently updating values (clock). */
    fun setTextCrossfade(view: TextView, newText: String) {
        if (view.text.toString() == newText) return
        view.animate().cancel()
        view.animate()
            .alpha(0.25f)
            .setDuration(90)
            .withEndAction {
                view.text = newText
                view.animate().alpha(1f).setDuration(140).start()
            }
            .start()
    }

    /** Smoothly blends an ImageView tint between two colors. */
    fun tintAnimated(view: ImageView, fromColor: Int, toColor: Int, duration: Long = 350) {
        val animator = ValueAnimator.ofObject(ArgbEvaluator(), fromColor, toColor)
        animator.duration = duration
        animator.addUpdateListener { view.setColorFilter(it.animatedValue as Int) }
        animator.start()
    }

    /** Staggered pop-in for a list of views (screen entrance). */
    fun entrance(views: List<View>, startDelay: Long = 80, step: Long = 70) {
        views.forEachIndexed { index, view ->
            view.alpha = 0f
            view.translationY = 26f
            view.animate()
                .alpha(1f).translationY(0f)
                .setStartDelay(startDelay + index * step)
                .setDuration(380)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .start()
        }
    }
}
