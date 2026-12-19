package com.nsline22.UniStart

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.nsline22.UniStart.databinding.FragmentThemeSetupBinding

/**
 * First-run theme step.
 *
 * Android 7–11 always use Legacy (blue) and Material is not offered there.
 * On Android 12+ the user can pick Legacy or Material; Material additionally
 * has the wallpaper-colors (Material You) switch.
 */
class ThemeSetupFragment : Fragment() {

    private var _binding: FragmentThemeSetupBinding? = null
    private val binding get() = _binding!!

    private var selectedStyle = ThemeManager.STYLE_LEGACY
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
        val prefs = ThemeManager.prefs(requireContext())
        wallpaperEnabled = prefs.getBoolean(ThemeManager.KEY_WALLPAPER, true)
        val materialYouAvailable = ThemeManager.materialYouSupported()
        selectedStyle = if (materialYouAvailable) ThemeManager.style(requireContext()) else ThemeManager.STYLE_LEGACY

        if (!materialYouAvailable) {
            // No Material option at all on Android 7–11.
            selectedStyle = ThemeManager.STYLE_LEGACY
            binding.themeStockCard.visibility = View.GONE
            binding.wallpaperBlock.visibility = View.GONE
            binding.materialYouNote.visibility = View.VISIBLE
            binding.themeSubtitle.setText(R.string.choose_theme_sub_legacy)
            binding.themeTitle.setText(R.string.theme_legacy_page_title)
        }

        binding.themeBrandCard.setOnClickListener { select(ThemeManager.STYLE_LEGACY) }
        binding.themeStockCard.setOnClickListener { select(ThemeManager.STYLE_MATERIAL) }
        binding.wallpaperBlock.setOnClickListener { toggleWallpaper() }
        UiAnim.bindPress(binding.themeBrandCard)
        UiAnim.bindPress(binding.themeStockCard)

        renderSelection()
        val content = _binding?.root?.getChildAt(0) as? android.view.ViewGroup
        if (content != null) {
            UiAnim.entranceChildren(content, startDelay = 60, step = 75, fromY = 24f)
        }
    }

    private fun select(style: String) {
        if (!ThemeManager.materialYouSupported()) return
        if (selectedStyle == style) return
        selectedStyle = style
        renderSelection()
    }

    private fun toggleWallpaper() {
        if (!ThemeManager.materialYouSupported()) return
        if (selectedStyle != ThemeManager.STYLE_MATERIAL) {
            showMessage("Wallpaper colors are part of the Material theme")
            return
        }
        wallpaperEnabled = !wallpaperEnabled
        renderSelection()
    }

    private fun renderSelection() {
        val b = _binding ?: return
        val isMaterial = selectedStyle == ThemeManager.STYLE_MATERIAL
        val materialYouAvailable = ThemeManager.materialYouSupported()

        b.themeBrandCard.setBackgroundResource(
            if (!isMaterial) R.drawable.bg_theme_option_selected else R.drawable.bg_theme_option
        )
        b.themeStockCard.setBackgroundResource(
            if (isMaterial) R.drawable.bg_theme_option_selected else R.drawable.bg_theme_option
        )
        b.themeBrandCheck.visibility = if (!isMaterial) View.VISIBLE else View.GONE
        b.themeStockCheck.visibility = if (isMaterial) View.VISIBLE else View.GONE

        val wallpaperUsable = isMaterial && materialYouAvailable
        b.wallpaperBlock.visibility = if (materialYouAvailable) View.VISIBLE else View.GONE
        b.onboardingWallpaperSwitch.isEnabled = wallpaperUsable
        b.wallpaperBlock.alpha = if (wallpaperUsable) 1f else 0.55f
        b.onboardingWallpaperSwitch.isChecked = wallpaperUsable && wallpaperEnabled
        b.wallpaperNote.setText(
            if (materialYouAvailable) R.string.wallpaper_colors_sum
            else R.string.theme_requires_12
        )
    }

    fun getSelectedStyle(): String =
        if (ThemeManager.materialYouSupported()) selectedStyle else ThemeManager.STYLE_LEGACY

    fun isWallpaperEnabled(): Boolean =
        ThemeManager.materialYouSupported() &&
            selectedStyle == ThemeManager.STYLE_MATERIAL &&
            wallpaperEnabled

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
