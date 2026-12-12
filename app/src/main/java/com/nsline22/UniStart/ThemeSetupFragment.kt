package com.nsline22.UniStart

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.nsline22.UniStart.databinding.FragmentThemeSetupBinding

/**
 * First-run theme chooser.
 *
 * Material You (wallpaper colors) is explicitly blocked before Android 12:
 * the switch is disabled, unchecked and explained. The stock blue palette is
 * still available on Android 7–11.
 */
class ThemeSetupFragment : Fragment() {

    private var _binding: FragmentThemeSetupBinding? = null
    private val binding get() = _binding!!

    private var selectedStyle = ThemeManager.STYLE_BRAND
    private var wallpaperEnabled = true

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentThemeSetupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val prefs = requireContext().getSharedPreferences(ThemeManager.PREFS, android.content.Context.MODE_PRIVATE)
        selectedStyle = prefs.getString(ThemeManager.KEY_STYLE, ThemeManager.STYLE_BRAND)
            ?: ThemeManager.STYLE_BRAND
        wallpaperEnabled = prefs.getBoolean(ThemeManager.KEY_WALLPAPER, true)

        val materialYouAvailable = ThemeManager.materialYouSupported()
        if (!materialYouAvailable) {
            wallpaperEnabled = false
            binding.materialYouNote.visibility = View.VISIBLE
            binding.onboardingWallpaperSwitch.isEnabled = false
            binding.wallpaperBlock.alpha = 0.55f
            binding.themeStockSummary.setText(R.string.theme_stock_summary_legacy)
        }

        binding.themeBrandCard.setOnClickListener { select(ThemeManager.STYLE_BRAND) }
        binding.themeStockCard.setOnClickListener { select(ThemeManager.STYLE_STOCK) }
        binding.wallpaperBlock.setOnClickListener { toggleWallpaper() }

        renderSelection()
    }

    private fun select(style: String) {
        if (selectedStyle == style) return
        selectedStyle = style
        UiAnim.pressBounce(if (style == ThemeManager.STYLE_BRAND) binding.themeBrandCard else binding.themeStockCard)
        renderSelection()
    }

    private fun toggleWallpaper() {
        if (!ThemeManager.materialYouSupported()) {
            showMessage(getString(R.string.material_you_unavailable))
            return
        }
        if (selectedStyle != ThemeManager.STYLE_STOCK) {
            showMessage("Wallpaper colors are part of the Material theme")
            return
        }
        wallpaperEnabled = !wallpaperEnabled
        renderSelection()
    }

    private fun renderSelection() {
        val b = _binding ?: return
        val isStock = selectedStyle == ThemeManager.STYLE_STOCK

        b.themeBrandCard.setBackgroundResource(
            if (!isStock) R.drawable.bg_theme_option_selected else R.drawable.bg_theme_option
        )
        b.themeStockCard.setBackgroundResource(
            if (isStock) R.drawable.bg_theme_option_selected else R.drawable.bg_theme_option
        )
        b.themeBrandCheck.visibility = if (!isStock) View.VISIBLE else View.GONE
        b.themeStockCheck.visibility = if (isStock) View.VISIBLE else View.GONE

        val materialYouAvailable = ThemeManager.materialYouSupported()
        val wallpaperUsable = isStock && materialYouAvailable
        b.onboardingWallpaperSwitch.isEnabled = wallpaperUsable
        b.wallpaperBlock.alpha = if (wallpaperUsable) 1f else 0.55f
        b.onboardingWallpaperSwitch.isChecked = wallpaperUsable && wallpaperEnabled
        b.wallpaperNote.setText(
            if (materialYouAvailable) R.string.wallpaper_colors_sum
            else R.string.theme_requires_12
        )
    }

    fun getSelectedStyle(): String = selectedStyle

    fun isWallpaperEnabled(): Boolean =
        ThemeManager.materialYouSupported() && wallpaperEnabled

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
