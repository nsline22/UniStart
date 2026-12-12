package com.nsline22.UniStart

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter

class OnboardingViewPagerAdapter(fragmentActivity: FragmentActivity) : FragmentStateAdapter(fragmentActivity) {

    override fun getItemCount(): Int = 4

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> WelcomeFragment()
            1 -> DeviceSelectionFragment()
            2 -> PinSetupFragment()
            3 -> ThemeSetupFragment()
            else -> WelcomeFragment()
        }
    }
}
