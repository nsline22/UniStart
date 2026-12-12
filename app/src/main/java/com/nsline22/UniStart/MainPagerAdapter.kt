package com.nsline22.UniStart

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

/** Logs (0) — Home (1) — Settings (2). Home is the centre tab. */
class MainPagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {

    override fun getItemCount(): Int = 3

    override fun createFragment(position: Int): Fragment = when (position) {
        0 -> LogsFragment()
        2 -> SettingsFragment()
        else -> HomeFragment()
    }
}
