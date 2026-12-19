package com.nsline22.UniStart

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.doOnLayout
import com.nsline22.UniStart.databinding.ViewBottomNavBinding
import kotlin.math.abs

/**
 * Bottom navigation with a single sliding pill. Because there is exactly one
 * indicator whose position is interpolated from the pager offset, the old
 * "two/three icons glow at once" bug is structurally impossible.
 */
class BottomNavController(
    private val activity: AppCompatActivity,
    private val nav: ViewBottomNavBinding,
    private val onSelect: (Tab) -> Unit
) {

    enum class Tab(val index: Int, val titleRes: Int) {
        LOGS(0, R.string.nav_logs),
        HOME(1, R.string.nav_home),
        SETTINGS(2, R.string.nav_settings)
    }

    private val icons: List<ImageView> = listOf(nav.navLogsIcon, nav.navHomeIcon, nav.navSettingsIcon)
    private val labels: List<TextView> = listOf(nav.navLogsLabel, nav.navHomeLabel, nav.navSettingsLabel)
    private val items: List<View> = listOf(nav.navLogs, nav.navHome, nav.navSettings)

    private val activeColor by lazy { ThemeColors.color(activity, R.attr.usPrimaryBright) }
    private val inactiveColor by lazy { ThemeColors.color(activity, R.attr.usNavInactive) }

    fun bind(initial: Tab) {
        nav.navLogs.setOnClickListener { select(Tab.LOGS) }
        nav.navHome.setOnClickListener { select(Tab.HOME) }
        nav.navSettings.setOnClickListener { select(Tab.SETTINGS) }
        items.forEachIndexed { index, view ->
            view.contentDescription = activity.getString(Tab.entries[index].titleRes)
        }

        nav.navItems.doOnLayout { setProgress(initial.index.toFloat()) }
        setProgress(initial.index.toFloat())
    }

    private fun select(tab: Tab) {
        Feedback.tap(nav.bottomNavRoot)
        UiAnim.pressBounce(icons[tab.index])
        onSelect(tab)
    }

    /** Called from ViewPager2.onPageScrolled: progress = page + offset. */
    fun setProgress(progress: Float) {
        val width = nav.navItems.width.toFloat()
        if (width <= 0f) return
        val cell = width / 3f
        val pillWidth = nav.navPill.width.toFloat().takeIf { it > 0f } ?: cell * 0.55f
        nav.navPill.translationX = cell * progress + (cell - pillWidth) / 2f
        // Liquid stretch while the pill travels between tabs.
        val travel = abs(progress - kotlin.math.round(progress)).coerceIn(0f, 0.5f) * 2f
        nav.navPill.scaleX = 1f + travel * 0.22f
        nav.navPill.scaleY = 1f - travel * 0.06f

        icons.forEachIndexed { index, icon ->
            val closeness = (1f - abs(progress - index)).coerceIn(0f, 1f)
            icon.setColorFilter(UiAnim.blend(inactiveColor, activeColor, closeness))
            icon.scaleX = 1f + closeness * 0.08f
            icon.scaleY = 1f + closeness * 0.08f
            labels[index].setTextColor(UiAnim.blend(inactiveColor, activeColor, closeness))
            labels[index].alpha = 0.62f + closeness * 0.38f
            items[index].isSelected = closeness > 0.5f
        }
    }

    /** Called when a page becomes selected; the scroll callback owns the pill position. */
    fun onPageSelected(tab: Tab) {
        UiAnim.pop(icons[tab.index])
    }
}
