package com.nsline22.UniStart

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.widget.ViewPager2
import com.nsline22.UniStart.databinding.ActivityOnboardingBinding

class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var viewPagerAdapter: OnboardingViewPagerAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)

        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ThemeManager.applySystemBars(this)

        sharedPreferences = getSharedPreferences("UniStartPrefs", MODE_PRIVATE)

        if (sharedPreferences.getBoolean("onboarding_complete", false)) {
            startActivity(Intent(this, MainActivity::class.java))
            overridePendingTransition(R.anim.us_fade_in, R.anim.us_fade_out)
            finish()
            return
        }

        setupViewPager()
        setupListeners()
        updateButtonVisibility()
    }

    private fun setupViewPager() {
        viewPagerAdapter = OnboardingViewPagerAdapter(this)
        binding.viewPager.adapter = viewPagerAdapter
        binding.viewPager.isUserInputEnabled = true
        binding.viewPager.setPageTransformer { page, position ->
            val distance = kotlin.math.abs(position).coerceIn(0f, 1f)
            page.alpha = 0.35f + (1f - distance) * 0.65f
            val scale = 0.88f + (1f - distance) * 0.12f
            page.scaleX = scale
            page.scaleY = scale
        }

        binding.dotsView.setPageCount(viewPagerAdapter.itemCount)
        binding.dotsView.setProgress(binding.viewPager.currentItem.toFloat())

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int
            ) {
                super.onPageScrolled(position, positionOffset, positionOffsetPixels)
                // One round dot travels with the pages: position + offset spans 0..itemCount-1.
                binding.dotsView.setProgress(position + positionOffset)
            }

            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updateButtonVisibility()
                if (position != 2) hideKeyboard()
            }
        })
    }

    private fun setupListeners() {
        UiAnim.bindPress(binding.nextButton)
        UiAnim.bindPress(binding.backButton)
        binding.nextButton.setOnClickListener {
            val currentItem = binding.viewPager.currentItem
            if (currentItem < viewPagerAdapter.itemCount - 1) {
                binding.viewPager.currentItem = currentItem + 1
            } else {
                completeOnboarding()
            }
        }

        binding.backButton.setOnClickListener {
            val currentItem = binding.viewPager.currentItem
            if (currentItem > 0) binding.viewPager.currentItem = currentItem - 1
        }
    }

    private fun updateButtonVisibility() {
        val currentItem = binding.viewPager.currentItem
        val totalItems = viewPagerAdapter.itemCount

        binding.backButton.visibility = if (currentItem == 0) View.GONE else View.VISIBLE
        binding.nextButton.text = if (currentItem == totalItems - 1) "COMPLETE" else "NEXT"
    }

    private fun completeOnboarding() {
        try {
            val deviceFragment = supportFragmentManager.findFragmentByTag("f1") as? DeviceSelectionFragment
            val selectedDevice = deviceFragment?.getSelectedDevice()
            if (selectedDevice.isNullOrEmpty()) {
                showError("Please select a Bluetooth device", 1)
                return
            }

            val pinFragment = supportFragmentManager.findFragmentByTag("f2") as? PinSetupFragment
            val pinCode = pinFragment?.getPinCode() ?: ""
            if (pinCode.isEmpty()) {
                showError("Please enter a PIN code", 2)
                return
            }
            if (pinCode.length < 4) {
                showError("PIN must be exactly 4 digits", 2)
                return
            }
            if (!pinCode.all { it.isDigit() }) {
                showError("PIN must contain only digits", 2)
                return
            }

            val themeFragment = supportFragmentManager.findFragmentByTag("f3") as? ThemeSetupFragment
            val style = if (ThemeManager.materialYouSupported()) {
                themeFragment?.getSelectedStyle() ?: ThemeManager.STYLE_MATERIAL
            } else {
                ThemeManager.STYLE_LEGACY
            }
            val wallpaper = if (style == ThemeManager.STYLE_MATERIAL) {
                themeFragment?.isWallpaperEnabled() ?: false
            } else {
                false
            }

            sharedPreferences.edit().apply {
                putBoolean("onboarding_complete", true)
                putString("device_pin", pinCode)
                putString("selected_device", selectedDevice)
                putBoolean("first_run_after_onboarding", true)
                putString(ThemeManager.KEY_STYLE, style)
                putBoolean(ThemeManager.KEY_WALLPAPER, wallpaper)
                apply()
            }

            startActivity(Intent(this, MainActivity::class.java))
            overridePendingTransition(R.anim.us_fade_in, R.anim.us_fade_out)
            finish()
        } catch (e: Exception) {
            android.util.Log.e("Onboarding", "Error completing onboarding", e)
            showError("Error completing setup. Please try again.", 2)
        }
    }

    private fun showError(message: String, goToPage: Int) {
        showMessage(message)
        binding.viewPager.currentItem = goToPage
    }

    private fun hideKeyboard() {
        try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(binding.viewPager.windowToken, 0)
        } catch (_: Exception) {
        }
    }

    override fun onBackPressed() {
        if (binding.viewPager.currentItem > 0) {
            binding.viewPager.currentItem = binding.viewPager.currentItem - 1
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        ThemeManager.applySystemBars(this)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        // ViewPager2 restores its own page from saved state; mirror it on the indicator.
        if (::viewPagerAdapter.isInitialized) {
            binding.dotsView.setProgress(binding.viewPager.currentItem.toFloat())
        }
    }
}
