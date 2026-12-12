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
import kotlin.math.roundToInt

class HomeFragment : Fragment(), AnimatedTab {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private var lastState: VehicleState? = null
    private var indicatorColor = 0
    private var indicatorPulse: ValueAnimator? = null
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
        UiAnim.bindPress(binding.ignitionContainer)
        UiAnim.bindPress(binding.starterContainer)
        UiAnim.bindPress(binding.ledContainer)
        UiAnim.bindPress(binding.ledChangeButton)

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
        val previous = lastState
        val b = _binding ?: return

        b.connectButtonText.text = getString(
            if (state.connected) R.string.disconnect else R.string.connect
        )

        renderIndicator(state)

        UiAnim.setTextAnimated(b.ignitionStatus, if (state.ignitionOn == true) "ON" else "OFF")
        UiAnim.setTextAnimated(b.starterStatus, if (state.starterOn == true) "ON" else "OFF")
        UiAnim.setTextAnimated(b.ledStatus, if (state.ledOn == true) "ON" else "OFF")
        setLedDotActive(state.ledOn == true)

        state.voltage?.let { value ->
            UiAnim.animateNumber(
                b.voltageStatus,
                previous?.voltage ?: 0f,
                value,
                520
            ) { String.format(Locale.US, "%.1fV", it) }
        } ?: run {
            UiAnim.cancelNumber(b.voltageStatus)
            UiAnim.setTextAnimated(b.voltageStatus, "0.0V")
        }

        renderTemperature(b.engineTempStatus, previous?.engineTemp, state.engineTemp)
        renderTemperature(b.streetTempStatus, previous?.streetTemp, state.streetTemp)

        if (state.fuel != null) {
            UiAnim.animateNumber(
                b.fuelLevel,
                previous?.fuel?.toFloat() ?: 0f,
                state.fuel.toFloat(),
                650
            ) { "${it.roundToInt()} %" }
            b.fuelWaves.setFuelLevel(state.fuel)
        } else {
            UiAnim.cancelNumber(b.fuelLevel)
            UiAnim.setTextAnimated(b.fuelLevel, "— %")
            b.fuelWaves.setFuelLevel(null)
        }

        UiAnim.setTextTicker(b.timeTextView, state.time)
        UiAnim.setTextTicker(b.dateTextView, state.date)

        lastState = state
    }

    private fun renderTemperature(
        view: android.widget.TextView,
        previous: Float?,
        value: Float?
    ) {
        if (value == null) {
            UiAnim.cancelNumber(view)
            UiAnim.setTextAnimated(view, "—°C")
        } else {
            UiAnim.animateNumber(view, previous ?: value, value, 500) {
                String.format(Locale.US, "%.1f°C", it)
            }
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

        if (state.connecting) startIndicatorPulse() else stopIndicatorPulse()
    }

    private fun indicatorDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke((2 * resources.displayMetrics.density).toInt(), android.graphics.Color.WHITE)
    }

    private fun startIndicatorPulse() {
        if (indicatorPulse?.isRunning == true) return
        val dot = _binding?.connectionIndicator ?: return
        indicatorPulse = ValueAnimator.ofFloat(1f, 1.45f).apply {
            duration = 480
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                val scale = it.animatedValue as Float
                dot.scaleX = scale
                dot.scaleY = scale
            }
            start()
        }
    }

    private fun stopIndicatorPulse() {
        indicatorPulse?.cancel()
        indicatorPulse = null
        _binding?.connectionIndicator?.apply {
            scaleX = 1f
            scaleY = 1f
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
