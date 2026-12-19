package com.nsline22.UniStart

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import androidx.fragment.app.Fragment
import com.nsline22.UniStart.databinding.FragmentHomeBinding
import java.util.Locale

class HomeFragment : Fragment(), AnimatedTab {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private var indicatorColor = 0
    private var indicatorPulse: ValueAnimator? = null
    private var indicatorMode = -1
    private var unlockReset: Runnable? = null
    private var ledPulsing = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        indicatorColor = ThemeColors.color(requireContext(), R.attr.usDisconnected)
        binding.connectionIndicator.background = indicatorDrawable(indicatorColor)

        setupButtons()
        observeState()
        playEntrance()
    }

    override fun onResume() {
        super.onResume()
        _binding?.fuelWaves?.resume()
    }

    override fun onPause() {
        super.onPause()
        _binding?.fuelWaves?.pause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        indicatorPulse?.cancel()
        unlockReset?.let { binding.buttonU.removeCallbacks(it) }
        _binding = null
    }

    override fun playEntrance() {
        val b = _binding ?: return
        UiAnim.entrance(
            listOf(
                b.timeTextView,
                b.dateTextView,
                b.rowIgnitionStarter,
                b.rowLed,
                b.rowTemps,
                b.rowVoltageFuel,
                b.connectButton
            ),
            startDelay = 40,
            step = 55
        )
    }

    private fun observeState() {
        (activity as? MainActivity)?.state?.observe(viewLifecycleOwner) { render(it) }
    }

    private fun setupButtons() {
        UiAnim.bindPress(binding.connectButton)
        UiAnim.bindPress(binding.buttonU)
        UiAnim.bindPress(binding.ignitionContainer, tiltTarget = binding.rowIgnitionStarter, tiltDegrees = -6f)
        UiAnim.bindPress(binding.starterContainer, tiltTarget = binding.rowIgnitionStarter, tiltDegrees = 6f)
        UiAnim.bindPress(binding.ledContainer, tiltTarget = binding.rowLed, tiltDegrees = -6f)
        UiAnim.bindPress(binding.ledChangeButton, tiltTarget = binding.rowLed, tiltDegrees = 6f)

        binding.connectButton.setDebouncedClickListener(1200L) {
            UiAnim.pressBounce(binding.connectButton)
            (activity as? MainActivity)?.toggleConnection()
        }

        binding.buttonU.setDebouncedClickListener(900L) {
            playUnlockAnimation()
            (activity as? MainActivity)?.sendUnlock()
        }

        binding.ignitionContainer.setOnClickListener {
            UiAnim.pressBounce(binding.rowIgnitionStarter)
            (activity as? MainActivity)?.sendIgnition()
        }

        binding.starterContainer.setOnClickListener {
            UiAnim.pressBounce(binding.rowIgnitionStarter)
            (activity as? MainActivity)?.sendStarter()
        }

        binding.ledContainer.setOnClickListener {
            UiAnim.pressBounce(binding.rowLed)
            (activity as? MainActivity)?.toggleLed()
        }

        binding.ledChangeButton.setOnClickListener {
            UiAnim.pressBounce(binding.rowLed)
            (activity as? MainActivity)?.toggleLed()
        }
    }

    private fun render(state: VehicleState) {
        val b = _binding ?: return

        b.connectButtonText.text = getString(
            if (state.connected) R.string.disconnect else R.string.connect
        )

        renderIndicator(state)

        UiAnim.setTextSlide(b.ignitionStatus, if (state.ignitionOn == true) "ON" else "OFF")
        UiAnim.setTextSlide(b.starterStatus, if (state.starterOn == true) "ON" else "OFF")
        UiAnim.setTextSlide(b.ledStatus, if (state.ledOn == true) "ON" else "OFF")
        setLedDotActive(state.ledOn == true)

        state.voltage?.let { value ->
            UiAnim.setTextSlide(b.voltageStatus, String.format(Locale.US, "%.1fV", value))
        } ?: UiAnim.setTextSlide(b.voltageStatus, "0.0V")

        renderTemperature(b.engineTempStatus, state.engineTemp)
        renderTemperature(b.streetTempStatus, state.streetTemp)

        if (state.fuel != null) {
            UiAnim.setTextSlide(b.fuelLevel, "${state.fuel} %")
            b.fuelWaves.setFuelLevel(state.fuel)
        } else {
            UiAnim.setTextSlide(b.fuelLevel, "— %")
            b.fuelWaves.setFuelLevel(null)
        }

        UiAnim.setTextSlide(b.timeTextView, state.time)
        UiAnim.setTextSlide(b.dateTextView, state.date)

    }

    private fun renderTemperature(view: android.widget.TextView, value: Float?) {
        if (value == null) {
            UiAnim.setTextSlide(view, "—°C")
        } else {
            UiAnim.setTextSlide(view, String.format(Locale.US, "%.1f°C", value))
        }
    }

    private fun renderIndicator(state: VehicleState) {
        val b = _binding ?: return
        val context = context ?: return
        val target = when {
            state.connecting -> ThemeColors.color(context, R.attr.usConnecting)
            state.connected -> ThemeColors.color(context, R.attr.usConnected)
            else -> ThemeColors.color(context, R.attr.usDisconnected)
        }

        if (target != indicatorColor) {
            val from = indicatorColor
            ValueAnimator.ofObject(ArgbEvaluator(), from, target).apply {
                duration = 320
                addUpdateListener {
                    indicatorColor = it.animatedValue as Int
                    b.connectionIndicator.background = indicatorDrawable(indicatorColor)
                }
                start()
            }
        }

        updateIndicatorBlink(state)
    }

    private fun indicatorDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke((2 * resources.displayMetrics.density).toInt(), android.graphics.Color.WHITE)
    }

    /**
     * The center of the link icon blinks in the status color:
     * connecting — fast, connected — gentle breathing, disconnected — slow.
     * Only restarts when the state actually changes (status updates arrive every second).
     */
    private fun updateIndicatorBlink(state: VehicleState) {
        val mode = when {
            state.connecting -> 1
            state.connected -> 2
            else -> 0
        }
        if (mode == indicatorMode && indicatorPulse?.isRunning == true) return
        indicatorMode = mode
        indicatorPulse?.cancel()
        val dot = _binding?.connectionIndicator ?: return
        dot.alpha = 1f
        val minAlpha = when (mode) {
            1 -> 0.2f
            2 -> 0.75f
            else -> 0.3f
        }
        val duration = when (mode) {
            1 -> 420L
            2 -> 1500L
            else -> 1100L
        }
        indicatorPulse = ValueAnimator.ofFloat(1f, minAlpha).apply {
            this.duration = duration
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { dot.alpha = it.animatedValue as Float }
            start()
        }
    }

    private fun setLedDotActive(active: Boolean) {
        val b = _binding ?: return
        if (active == ledPulsing) return
        ledPulsing = active
        b.ledDot.clearAnimation()
        if (active) {
            b.ledDot.startAnimation(AnimationUtils.loadAnimation(requireContext(), R.anim.us_pulse))
        } else {
            b.ledDot.alpha = 1f
        }
    }

    /**
     * Lock animation: the closed padlock shrinks/rotates away, an expanding ring
     * pulses out and the open padlock springs in, then everything settles back.
     */
    private fun playUnlockAnimation() {
        val b = _binding ?: return
        val ring = b.unlockRing
        val closed = b.unlockIcon
        val open = b.unlockIconOpen

        unlockReset?.let { b.buttonU.removeCallbacks(it) }
        ring.animate().cancel()
        closed.animate().cancel()
        open.animate().cancel()

        ring.alpha = 0f
        ring.scaleX = 0.55f
        ring.scaleY = 0.55f
        ring.animate()
            .alpha(0.9f)
            // Stay inside the 64dp lock button: the ring is a clean pulse
            // instead of being clipped into quadrant arcs by the button bounds.
            .scaleX(1.25f)
            .scaleY(1.25f)
            .setDuration(520)
            .withEndAction { ring.alpha = 0f }
            .start()

        closed.animate()
            .alpha(0f)
            .scaleX(0.55f)
            .scaleY(0.55f)
            .rotation(-16f)
            .setDuration(130)
            .start()

        open.alpha = 0f
        open.scaleX = 0.5f
        open.scaleY = 0.5f
        open.rotation = 12f
        open.animate()
            .alpha(1f)
            .scaleX(1.15f)
            .scaleY(1.15f)
            .rotation(0f)
            .setDuration(230)
            .withEndAction {
                open.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }
            .start()

        val reset = Runnable {
            open.animate().alpha(0f).setDuration(170).start()
            closed.rotation = 0f
            closed.scaleX = 1f
            closed.scaleY = 1f
            closed.alpha = 0f
            closed.animate().alpha(1f).setDuration(170).start()
        }
        unlockReset = reset
        b.buttonU.postDelayed(reset, 1050)
    }
}
