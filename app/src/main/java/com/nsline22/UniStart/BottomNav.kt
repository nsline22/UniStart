package com.nsline22.UniStart

import android.content.Intent
import android.view.View
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.nsline22.UniStart.databinding.ViewBottomNavBinding

/**
 * Shared bottom navigation (Home / Logs / Settings) with animated active state
 * and cross-fade tab switching, matching the reference design.
 */
object BottomNav {

    enum class Tab { HOME, LOGS, SETTINGS }

    fun bind(activity: AppCompatActivity, nav: ViewBottomNavBinding, active: Tab) {
        setupItem(activity, nav.navHome, nav.navHomePill, nav.navHomeIcon, Tab.HOME, active)
        setupItem(activity, nav.navLogs, nav.navLogsPill, nav.navLogsIcon, Tab.LOGS, active)
        setupItem(activity, nav.navSettings, nav.navSettingsPill, nav.navSettingsIcon, Tab.SETTINGS, active)
    }

    private fun setupItem(
        activity: AppCompatActivity,
        root: View,
        pill: View,
        icon: ImageView,
        tab: Tab,
        active: Tab
    ) {
        val isActive = tab == active
        val tint = ContextCompat.getColor(
            activity,
            if (isActive) R.color.us_primary_bright else R.color.us_nav_inactive
        )
        icon.setColorFilter(tint)
        pill.alpha = if (isActive) 1f else 0f
        pill.scaleX = if (isActive) 1f else 0.5f
        pill.scaleY = if (isActive) 1f else 0.5f

        root.setOnClickListener {
            if (tab == active) {
                UiAnim.pressBounce(icon)
                return@setOnClickListener
            }
            UiAnim.pressBounce(icon)
            // Animate the pill in on the tapped item before switching.
            pill.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
            root.postDelayed({ navigate(activity, tab) }, 120)
        }
    }

    private fun navigate(activity: AppCompatActivity, tab: Tab) {
        when (tab) {
            Tab.HOME -> {
                if (activity is MainActivity) return
                activity.finish()
                activity.overridePendingTransition(R.anim.us_fade_in, R.anim.us_fade_out)
            }
            Tab.LOGS, Tab.SETTINGS -> {
                val target = if (tab == Tab.LOGS) LogActivity::class.java else SettingsActivity::class.java
                val intent = Intent(activity, target)
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                activity.startActivity(intent)
                activity.overridePendingTransition(R.anim.us_fade_in, R.anim.us_fade_out)
                // Tabs replace each other; Home stays as the root of the stack.
                if (activity !is MainActivity) activity.finish()
            }
        }
    }
}
