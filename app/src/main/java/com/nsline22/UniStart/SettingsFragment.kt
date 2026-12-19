package com.nsline22.UniStart

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.nsline22.UniStart.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment(), AnimatedTab {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var sharedPreferences: SharedPreferences
    private val handler = Handler(Looper.getMainLooper())
    private var isPinVisible = false
    private var isPinClickEnabled = true
    private val revealTargets = mutableListOf<View>()
    private val revealed = mutableSetOf<View>()
    private var revealSetup = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sharedPreferences = requireContext().getSharedPreferences("UniStartPrefs", android.content.Context.MODE_PRIVATE)
        setupListeners()
        setupPressFeedback()
        setupCurrentSettings()
        refreshThemeUi()
        refreshHapticsUi()
        refreshSoundUi()
        playEntrance()
    }

    private fun setupPressFeedback() {
        listOf(
            binding.deviceInfoContainer,
            binding.pinInfoContainer,
            binding.changePinButton,
            binding.syncTimeButton,
            binding.configureStartupButton,
            binding.calibrateFuelButton,
            binding.listCardsButton,
            binding.addCardButton,
            binding.factoryResetButton,
            binding.themeStyleRow,
            binding.hapticsRow,
            binding.soundRow
        ).forEach { UiAnim.bindPress(it) }
    }

    override fun onResume() {
        super.onResume()
        setupCurrentSettings()
        refreshThemeUi()
        refreshHapticsUi()
        refreshSoundUi()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        handler.removeCallbacksAndMessages(null)
        revealTargets.clear()
        revealed.clear()
        revealSetup = false
        _binding = null
    }

    /**
     * Settings items reveal as they scroll into view. Items already on screen
     * appear staggered; the rest animate in when the user scrolls down.
     */
    override fun playEntrance() {
        setupScrollReveal()
        _binding?.settingsScroll?.post { revealVisible() }
        revealVisible()
    }

    private fun setupScrollReveal() {
        val b = _binding ?: return
        if (revealSetup) return
        val container = b.settingsScroll.getChildAt(0) as? ViewGroup ?: return
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            child.alpha = 0f
            child.translationY = dp(18f)
            revealTargets.add(child)
        }
        b.settingsScroll.setOnScrollChangeListener { _, _, _, _, _ -> revealVisible() }
        revealSetup = true
    }

    private fun revealVisible() {
        val b = _binding ?: return
        if (revealTargets.isEmpty()) return
        val scroll = b.settingsScroll
        val topEdge = scroll.scrollY - dp(40f)
        val bottomEdge = scroll.scrollY + scroll.height + dp(40f)
        val newlyVisible = revealTargets.filter { view ->
            view !in revealed && view.bottom > topEdge && view.top < bottomEdge
        }
        // Items the user scrolled past very quickly should simply be visible
        // already if they scroll back up.
        revealTargets.filter { it !in revealed && it.bottom <= topEdge }.forEach { view ->
            view.animate().cancel()
            view.alpha = 1f
            view.translationY = 0f
            revealed.add(view)
        }
        if (newlyVisible.isEmpty()) return
        newlyVisible.forEachIndexed { index, view ->
            view.animate().cancel()
            view.alpha = 0f
            view.translationY = dp(18f)
            view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 45L)
                .setDuration(320)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.5f))
                .start()
            revealed.add(view)
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    // ======================================================================
    // Content
    // ======================================================================

    private fun setupCurrentSettings() {
        val address = sharedPreferences.getString("selected_device", null)
        val pin = sharedPreferences.getString("device_pin", "0000") ?: "0000"
        binding.deviceInfoText.text = if (address != null) getDeviceInfo(address) else getString(R.string.select_device)
        binding.pinInfoText.text = "••••"
        binding.pinInfoText.tag = pin
        refreshThemeUi()
    }

    private fun getDeviceInfo(address: String): String = try {
        val device = BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(address)
        val name = try {
            device?.name ?: "Unknown Device"
        } catch (_: SecurityException) {
            "Unknown Device"
        }
        "$name\n${formatDeviceAddress(address)}"
    } catch (_: Exception) {
        formatDeviceAddress(address)
    }

    private fun formatDeviceAddress(address: String): String = try {
        address.replace(":", "").chunked(2).joinToString(":")
    } catch (_: Exception) {
        address
    }

    private fun setupListeners() {
        binding.syncTimeButton.setDebouncedClickListener(1500L) {
            (activity as? MainActivity)?.syncTimeWithESP32()
                ?: showMessage("Main screen is not available")
        }

        binding.changePinButton.setOnClickListener { showChangePinDialog() }

        binding.listCardsButton.setDebouncedClickListener(1500L) {
            (activity as? MainActivity)?.openLogsAndSend("F")
        }

        binding.addCardButton.setDebouncedClickListener(1500L) {
            (activity as? MainActivity)?.openLogsAndSend("A")
        }

        binding.calibrateFuelButton.setDebouncedClickListener(1500L) {
            (activity as? MainActivity)?.sendCommandDirectly("C")
            showMessage("Fuel calibration command sent")
        }

        binding.configureStartupButton.setDebouncedClickListener(1500L) {
            val builder = MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.configure_startup))
                .setMessage("Startup configuration is a BETA feature and will be available in a future update.")
                .setPositiveButton("OK") { dialog, _ -> dialog.dismiss() }
            styleDialog(builder.show())
        }

        binding.factoryResetButton.setOnClickListener { showFactoryResetConfirmation() }
        binding.deviceInfoContainer.setOnClickListener { showDeviceDetails() }
        binding.pinInfoContainer.setOnClickListener { togglePinVisibility() }

        binding.themeStyleRow.setOnClickListener { showThemeDialog() }
        binding.hapticsRow.setOnClickListener { toggleHaptics() }
        binding.soundRow.setOnClickListener { toggleSound() }

        binding.signlink.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://t.me/nsline22")))
            } catch (_: Exception) {
            }
        }
    }

    // ======================================================================
    // Theme & appearance
    // ======================================================================

    private fun refreshThemeUi() {
        val b = _binding ?: return
        val isMaterial = ThemeManager.isMaterial(requireContext())
        b.themeStyleSummary.text = getString(
            if (isMaterial) R.string.theme_stock_summary else R.string.theme_legacy_summary
        )
    }

    private fun showThemeDialog() {
        if (!ThemeManager.materialYouSupported()) {
            showMessage(getString(R.string.theme_legacy_auto))
            return
        }
        val current = ThemeManager.style(requireContext())
        val options = arrayOf(
            getString(R.string.theme_legacy_dialog),
            getString(R.string.theme_material_dialog)
        )
        val checked = if (current == ThemeManager.STYLE_MATERIAL) 1 else 0
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.theme))
            .setSingleChoiceItems(options, checked) { dialog, which ->
                dialog.dismiss()
                val style = if (which == 1) ThemeManager.STYLE_MATERIAL else ThemeManager.STYLE_LEGACY
                if (style != current) {
                    ThemeManager.applyStyleAndRecreate(requireActivity(), style)
                }
            }
            .setNegativeButton(getString(R.string.cancel)) { dialog, _ -> dialog.dismiss() }
        styleDialog(builder.show())
    }

    private fun refreshHapticsUi() {
        val b = _binding ?: return
        val enabled = Haptics.enabled(requireContext())
        b.hapticsSwitch.isChecked = enabled
        b.hapticsSummary.setText(
            if (enabled) R.string.haptic_feedback_sub else R.string.haptic_feedback_off
        )
    }

    private fun toggleHaptics() {
        val next = !Haptics.enabled(requireContext())
        Haptics.setEnabled(requireContext(), next)
        refreshHapticsUi()
        if (next) Feedback.tap(binding.hapticsRow)
    }

    private fun refreshSoundUi() {
        val b = _binding ?: return
        val enabled = Sounds.enabled(requireContext())
        b.soundSwitch.isChecked = enabled
        b.soundSummary.setText(
            if (enabled) R.string.sound_feedback_sub else R.string.sound_feedback_off
        )
    }

    private fun toggleSound() {
        val next = !Sounds.enabled(requireContext())
        Sounds.setEnabled(requireContext(), next)
        refreshSoundUi()
        if (next) Feedback.tap(binding.soundRow)
    }


    // ======================================================================
    // Dialogs
    // ======================================================================

    private fun showChangePinDialog() {
        val context = requireContext()
        val builder = MaterialAlertDialogBuilder(context)
        builder.setTitle("Change PIN Code")

        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Enter new 4-digit PIN"
            maxLines = 1
            filters = arrayOf<InputFilter>(InputFilter.LengthFilter(4))
            background = ContextCompat.getDrawable(context, R.drawable.bg_input_pill)
            setTextColor(ThemeColors.color(context, R.attr.usTitle))
            setHintTextColor(ThemeColors.color(context, R.attr.usLabel))
            val hPad = resources.getDimensionPixelSize(R.dimen.dialog_margin)
            setPadding(hPad, hPad / 2, hPad, hPad / 2)
        }

        val container = FrameLayout(context)
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        )
        params.leftMargin = resources.getDimensionPixelSize(R.dimen.dialog_margin)
        params.rightMargin = resources.getDimensionPixelSize(R.dimen.dialog_margin)
        params.topMargin = resources.getDimensionPixelSize(R.dimen.dialog_margin)
        input.layoutParams = params
        container.addView(input)
        builder.setView(container)

        builder.setPositiveButton("Save") { dialog, _ ->
            val newPin = input.text.toString().trim()
            if (newPin.length == 4 && newPin.all { it.isDigit() }) {
                sharedPreferences.edit().putString("device_pin", newPin).apply()
                binding.pinInfoText.tag = newPin
                binding.pinInfoText.text = "••••"
                (activity as? MainActivity)?.let {
                    it.reloadPin()
                    it.sendCommandSilent("P:$newPin")
                }
                showMessage("PIN changed and sent to device")
            } else {
                showMessage("PIN must be exactly 4 digits")
                handler.postDelayed({ showChangePinDialog() }, 400)
            }
            dialog.dismiss()
        }

        builder.setNegativeButton("Cancel") { dialog, _ -> dialog.dismiss() }

        val dialog = builder.show()
        styleDialog(dialog)
        val positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        positive.isEnabled = false
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val text = s?.toString() ?: ""
                positive.isEnabled = text.length == 4 && text.all { it.isDigit() }
            }
        })

        input.requestFocus()
        handler.postDelayed({
            val imm = requireContext().getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            imm?.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }, 200)
    }

    private fun showFactoryResetConfirmation() {
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Factory Reset")
            .setMessage("This will reset all settings and return to device setup. Your current device and PIN will be cleared. Continue?")
            .setPositiveButton("Reset") { dialog, _ ->
                performFactoryReset()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel") { dialog, _ -> dialog.dismiss() }
        styleDialog(builder.show())
    }

    private fun performFactoryReset() {
        sharedPreferences.edit().apply {
            remove("selected_device")
            remove("device_pin")
            remove("onboarding_complete")
            apply()
        }
        val intent = Intent(requireContext(), OnboardingActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        requireActivity().finish()
    }

    private fun showDeviceDetails() {
        val address = sharedPreferences.getString("selected_device", null)
        if (address == null) {
            showMessage("No device selected")
            return
        }
        val device = try {
            BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(address)
        } catch (_: Exception) {
            null
        }
        val name = try {
            device?.name ?: "Unknown Device"
        } catch (_: SecurityException) {
            "Unknown Device"
        }
        val message = """
            Device: $name
            Address: ${formatDeviceAddress(address)}
            Type: ${getDeviceType(device)}
        """.trimIndent()
        showInfoDialog("Device Information", message)
    }

    private fun getDeviceType(device: BluetoothDevice?): String = try {
        when (device?.type) {
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
            BluetoothDevice.DEVICE_TYPE_LE -> "Low Energy"
            BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual"
            else -> "Unknown"
        }
    } catch (_: SecurityException) {
        "Unknown"
    }

    private fun togglePinVisibility() {
        if (!isPinClickEnabled) return
        isPinClickEnabled = false
        val fullPin = binding.pinInfoText.tag as? String ?: "0000"

        if (!isPinVisible) {
            binding.pinInfoText.text = fullPin
            isPinVisible = true
            handler.postDelayed({
                if (_binding == null) return@postDelayed
                binding.pinInfoText.text = "••••"
                isPinVisible = false
                isPinClickEnabled = true
            }, 3000)
        } else {
            binding.pinInfoText.text = "••••"
            isPinVisible = false
            handler.postDelayed({ isPinClickEnabled = true }, 400)
        }
    }

    private fun showInfoDialog(title: String, message: String) {
        val builder = MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK") { dialog, _ -> dialog.dismiss() }
        styleDialog(builder.show())
    }

    /** Rounded, palette-aware dialog surface (Material3 uses a fixed macro otherwise). */
    private fun styleDialog(dialog: AlertDialog) {
        val context = requireContext()
        val surface = ThemeColors.color(context, R.attr.usDialogSurface)
        val outline = ThemeColors.color(context, R.attr.usDividerDark)
        val density = resources.displayMetrics.density
        val background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 26f * density
            setColor(surface)
            setStroke((1.2f * density).toInt().coerceAtLeast(1), outline)
        }
        dialog.window?.setBackgroundDrawable(background)
        dialog.window?.setDimAmount(0.55f)
        dialog.listView?.setOnTouchListener { v, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) Feedback.tap(v)
            false
        }
        listOf(
            AlertDialog.BUTTON_POSITIVE,
            AlertDialog.BUTTON_NEGATIVE,
            AlertDialog.BUTTON_NEUTRAL
        ).forEach { which ->
            dialog.getButton(which)?.setOnTouchListener { v, event ->
                if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) Feedback.tap(v)
                false
            }
        }
    }
}
