package com.nsline22.UniStart

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.viewpager2.widget.ViewPager2
import com.nsline22.UniStart.databinding.ActivityOnboardingBinding

class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var viewPagerAdapter: OnboardingViewPagerAdapter
    private val dots = mutableListOf<View>()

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
        setupDots()
        setupListeners()
        updateButtonVisibility()
    }

    private fun setupViewPager() {
        viewPagerAdapter = OnboardingViewPagerAdapter(this)
        binding.viewPager.adapter = viewPagerAdapter
        binding.viewPager.isUserInputEnabled = true

        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updateDots(position)
                updateButtonVisibility()
                if (position != 2) hideKeyboard()
            }
        })
    }

    private fun setupDots() {
        dots.clear()
        binding.dotsContainer.removeAllViews()

        for (i in 0 until viewPagerAdapter.itemCount) {
            val dot = View(this)
            val size = resources.getDimensionPixelSize(R.dimen.dot_size)
            val margin = resources.getDimensionPixelSize(R.dimen.dot_margin)
            dot.layoutParams = LinearLayout.LayoutParams(size, size).apply {
                setMargins(margin, 0, margin, 0)
            }
            dot.background = dotDrawable(i == 0)
            binding.dotsContainer.addView(dot)
            dots.add(dot)
        }
    }

    private fun updateDots(currentPosition: Int) {
        dots.forEachIndexed { index, dot ->
            val isActive = index == currentPosition
            dot.background = dotDrawable(isActive)
            dot.animate()
                .scaleX(if (isActive) 1.35f else 1f)
                .scaleY(if (isActive) 1.35f else 1f)
                .setDuration(220)
                .setInterpolator(android.view.animation.OvershootInterpolator(2f))
                .start()
        }
    }

    private fun dotDrawable(isActive: Boolean): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(
            ThemeColors.color(
                this@OnboardingActivity,
                if (isActive) R.attr.usPrimary else R.attr.usDivider
            )
        )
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
            val style = themeFragment?.getSelectedStyle() ?: ThemeManager.STYLE_BRAND
            val wallpaper = themeFragment?.isWallpaperEnabled() ?: false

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
}
