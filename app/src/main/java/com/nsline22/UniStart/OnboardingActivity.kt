package com.nsline22.UniStart

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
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
    private val dotColors = mutableListOf<Int>()
    private val dotAnimators = mutableListOf<ValueAnimator?>()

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
        binding.viewPager.setPageTransformer { page, position ->
            val distance = kotlin.math.abs(position).coerceIn(0f, 1f)
            page.alpha = 0.35f + (1f - distance) * 0.65f
            val scale = 0.88f + (1f - distance) * 0.12f
            page.scaleX = scale
            page.scaleY = scale
            page.translationX = -position * page.width * 0.12f
        }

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
        dotColors.clear()
        dotAnimators.clear()
        binding.dotsContainer.removeAllViews()

        val inactiveColor = ThemeColors.color(this, R.attr.usDivider)
        for (i in 0 until viewPagerAdapter.itemCount) {
            val dot = View(this)
            val size = resources.getDimensionPixelSize(R.dimen.dot_size)
            val margin = resources.getDimensionPixelSize(R.dimen.dot_margin)
            dot.layoutParams = LinearLayout.LayoutParams(size, size).apply {
                setMargins(margin, 0, margin, 0)
            }
            dot.background = dotDrawable(inactiveColor)
            dotColors.add(inactiveColor)
            dotAnimators.add(null)
            binding.dotsContainer.addView(dot)
            dots.add(dot)
        }
        updateDots(0)
    }

    /** Dots morph like drops: color blends smoothly and the active one stretches. */
    private fun updateDots(currentPosition: Int) {
        val activeColor = ThemeColors.color(this, R.attr.usPrimary)
        val inactiveColor = ThemeColors.color(this, R.attr.usDivider)
        dots.forEachIndexed { index, dot ->
            val isActive = index == currentPosition
            val target = if (isActive) activeColor else inactiveColor
            dotAnimators[index]?.cancel()
            val colorAnimator = ValueAnimator.ofObject(ArgbEvaluator(), dotColors[index], target)
            colorAnimator.duration = 300
            colorAnimator.addUpdateListener {
                val color = it.animatedValue as Int
                dotColors[index] = color
                (dot.background as? GradientDrawable)?.setColor(color)
            }
            colorAnimator.start()
            dotAnimators[index] = colorAnimator

            dot.animate().cancel()
            dot.animate()
                .scaleX(if (isActive) 1.85f else 1f)
                .scaleY(if (isActive) 1f else 1f)
                .setDuration(340)
                .setInterpolator(android.view.animation.OvershootInterpolator(2.4f))
                .start()
        }
    }

    private fun dotDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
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
}
