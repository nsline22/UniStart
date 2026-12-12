package com.nsline22.UniStart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private const val TWO_PI = 6.2831855f

/**
 * Grey fuel "waves" behind the Fuel Level value.
 *
 * The waterline sits exactly at the reported fuel percentage. The surface is
 * made of two moving sine waves, tilts with the gyroscope (forward/back) and
 * changes its rhythm/size when the phone is rotated left/right — a small nod to
 * the MIUI battery gauge. On devices without a gyroscope it keeps a calm sway.
 */
class FuelWavesView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var targetLevel = 0f
    private var displayedLevel = 0f
    private var phase = 0f
    private var tilt = 0f
    private var tiltSlope = 0f

    private var lastFrameNanos = 0L
    private var animating = false

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroscope = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val wave1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val wave2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.1f)
        strokeCap = Paint.Cap.ROUND
    }

    private val clipPath = Path()
    private val wave1Path = Path()
    private val wave2Path = Path()
    private val linePath = Path()
    private val clipRect = RectF()

    private val waveColor1: Int by lazy { ThemeColors.color(context, R.attr.usWave1) }
    private val waveColor2: Int by lazy { ThemeColors.color(context, R.attr.usWave2) }
    private val accentColor: Int by lazy { ThemeColors.color(context, R.attr.usPrimary) }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
            val rawTilt = event.values[1].coerceIn(-3f, 3f)
            val rawSlope = event.values[0].coerceIn(-3f, 3f)
            tilt += (rawTilt - tilt) * 0.09f
            tiltSlope += (rawSlope - tiltSlope) * 0.09f
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    init {
        wave1Paint.color = ColorUtils.setAlphaComponent(waveColor1, 72)
        wave2Paint.color = ColorUtils.setAlphaComponent(waveColor2, 34)
        linePaint.color = ColorUtils.setAlphaComponent(accentColor, 100)
    }

    fun setFuelLevel(percent: Int?) {
        targetLevel = (percent ?: 0).coerceIn(0, 100).toFloat()
        startAnimating()
    }

    fun pause() {
        animating = false
        sensorManager?.unregisterListener(sensorListener)
    }

    fun resume() {
        if (!isAttachedToWindow) return
        if (gyroscope != null) {
            sensorManager?.registerListener(sensorListener, gyroscope, SensorManager.SENSOR_DELAY_GAME)
        }
        startAnimating()
    }

    private fun startAnimating() {
        if (!animating && isAttachedToWindow && visibility == VISIBLE) {
            animating = true
            lastFrameNanos = System.nanoTime()
            postInvalidateOnAnimation()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        resume()
    }

    override fun onDetachedFromWindow() {
        pause()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) resume() else pause()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0f else ((now - lastFrameNanos) / 1_000_000_000f).coerceAtMost(0.05f)
        lastFrameNanos = now

        displayedLevel += (targetLevel - displayedLevel) * min(1f, dt * 6f)
        if (abs(targetLevel - displayedLevel) < 0.05f) displayedLevel = targetLevel

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // No signal / 0% fuel: stop the 60 fps loop until data arrives.
        if (targetLevel <= 0.001f && displayedLevel <= 0.001f) {
            animating = false
            return
        }

        val radius = dp(44f)
        clipRect.set(dp(1.5f), dp(1.5f), w - dp(1.5f), h - dp(1.5f))
        clipPath.reset()
        clipPath.addRoundRect(
            clipRect,
            floatArrayOf(0f, 0f, radius, radius, radius, radius, 0f, 0f),
            Path.Direction.CW
        )

        val fraction = displayedLevel / 100f
        if (fraction > 0.005f) {
            phase += dt * (1.15f + tilt * 1.5f)

            val amplitude = dp(3.6f) + min(abs(tilt) * dp(7f), dp(6f))
            val centerY = dp(2f) + (h - dp(4f)) * (1f - fraction)
            val slope = tiltSlope * dp(11f) / w
            val wavelength1 = w * 0.82f
            val wavelength2 = w * 0.54f

            canvas.save()
            canvas.clipPath(clipPath)

            buildWave(
                wave2Path, w, h, centerY + dp(2.2f), amplitude * 0.8f,
                wavelength2, phase * 1.4f + 2.1f, slope
            )
            canvas.drawPath(wave2Path, wave2Paint)

            buildWave(
                wave1Path, w, h, centerY, amplitude, wavelength1, phase, slope
            )
            canvas.drawPath(wave1Path, wave1Paint)

            linePath.reset()
            var x = 0f
            val step = dp(4f)
            linePath.moveTo(0f, surfaceY(0f, centerY, wavelength1, amplitude, phase, slope))
            while (x <= w) {
                linePath.lineTo(x, surfaceY(x, centerY, wavelength1, amplitude, phase, slope))
                x += step
            }
            canvas.drawPath(linePath, linePaint)

            canvas.restore()
        }

        if (animating) postInvalidateOnAnimation()
    }

    private fun surfaceY(
        x: Float,
        centerY: Float,
        wavelength: Float,
        amplitude: Float,
        phaseOffset: Float,
        slope: Float
    ): Float = centerY +
        sin(TWO_PI * x / wavelength + phaseOffset) * amplitude +
        (x - width / 2f) * slope

    private fun buildWave(
        path: Path,
        w: Float,
        h: Float,
        centerY: Float,
        amplitude: Float,
        wavelength: Float,
        phaseOffset: Float,
        slope: Float
    ) {
        path.reset()
        path.moveTo(0f, h)
        path.lineTo(0f, surfaceY(0f, centerY, wavelength, amplitude, phaseOffset, slope))
        val step = dp(4f)
        var x = step
        while (x <= w) {
            path.lineTo(x, surfaceY(x, centerY, wavelength, amplitude, phaseOffset, slope))
            x += step
        }
        path.lineTo(w, h)
        path.close()
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
