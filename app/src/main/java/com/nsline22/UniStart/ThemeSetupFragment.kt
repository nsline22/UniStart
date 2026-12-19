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
 * On Android 12+ the user can pick Legacy or Material. Material always uses
 * Material You wallpaper colors; there is no blue fallback option.
 */
class ThemeSetupFragment : Fragment() {

    private var _binding: FragmentThemeSetupBinding? = null
    private val binding get() = _binding!!

    private var selectedStyle = ThemeManager.STYLE_LEGACY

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
        val materialYouAvailable = ThemeManager.materialYouSupported()
        selectedStyle = if (materialYouAvailable) ThemeManager.style(requireContext()) else ThemeManager.STYLE_LEGACY

        if (!materialYouAvailable) {
            // No Material option at all on Android 7–11.
            selectedStyle = ThemeManager.STYLE_LEGACY
            binding.themeStockCard.visibility = View.GONE
            binding.themeSubtitle.setText(R.string.choose_theme_sub_legacy)
            binding.themeTitle.setText(R.string.theme_legacy_page_title)
        }

        binding.themeBrandCard.setOnClickListener { select(ThemeManager.STYLE_LEGACY) }
        binding.themeStockCard.setOnClickListener { select(ThemeManager.STYLE_MATERIAL) }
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

    private fun renderSelection() {
        val b = _binding ?: return
        val isMaterial = selectedStyle == ThemeManager.STYLE_MATERIAL

        b.themeBrandCard.setBackgroundResource(
            if (!isMaterial) R.drawable.bg_theme_option_selected else R.drawable.bg_theme_option
        )
        b.themeStockCard.setBackgroundResource(
            if (isMaterial) R.drawable.bg_theme_option_selected else R.drawable.bg_theme_option
        )
        b.themeBrandCheck.visibility = if (!isMaterial) View.VISIBLE else View.GONE
        b.themeStockCheck.visibility = if (isMaterial) View.VISIBLE else View.GONE
    }

    fun getSelectedStyle(): String =
        if (ThemeManager.materialYouSupported()) selectedStyle else ThemeManager.STYLE_LEGACY

    /** Kept for the onboarding saver; Material always follows wallpaper colors. */
    fun isWallpaperEnabled(): Boolean =
        ThemeManager.materialYouSupported() && selectedStyle == ThemeManager.STYLE_MATERIAL

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
