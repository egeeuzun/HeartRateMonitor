package me.ecogaming.heartratemonitor.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import com.google.android.material.color.MaterialColors
import kotlin.math.exp

/** Material shape which slowly turns during a measurement and beats with the measured heart rate. */
class PulseView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Beats per minute, or 0 while unknown. */
    var heartRate = 0

    var isMeasuring = false
        set(value) {
            field = value
            updateAnimator()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(
            this@PulseView, com.google.android.material.R.attr.colorPrimaryContainer
        )
    }
    private val morph = Morph(CookieShape.COOKIE, CookieShape.BURST)
    private val path = Path()
    private val matrix = Matrix()

    private var rotationDegrees = 0f
    private var beatPhase = 1f
    private var lastFrame = 0L

    // Only a frame ticker. This way, a changed heart rate does not cause a jump.
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { advance(drawingTime) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimator()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    private fun updateAnimator() {
        if (isMeasuring && isAttachedToWindow) {
            lastFrame = drawingTime
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
            beatPhase = 1f
            invalidate()
        }
    }

    private fun advance(now: Long) {
        val elapsed = (now - lastFrame).coerceIn(0, 100)
        lastFrame = now
        rotationDegrees = (rotationDegrees + elapsed * DEGREES_PER_MS) % 360
        beatPhase = if (heartRate > 0) (beatPhase + elapsed * heartRate / 60_000f) % 1 else 1f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Expands quickly and relaxes slowly, like a pulse wave
        val beat = (beatPhase / 0.12f).coerceAtMost(1f) * exp(-4 * beatPhase)
        val strength = if (heartRate > 0 && isMeasuring) beat else 0f

        morph.toPath(strength, path)
        val radius = minOf(width, height) / 2f * (0.96f + 0.12f * strength)
        matrix.setScale(radius, radius)
        matrix.postRotate(rotationDegrees)
        matrix.postTranslate(width / 2f, height / 2f)
        path.transform(matrix)
        canvas.drawPath(path, paint)
    }

    companion object {
        private const val DEGREES_PER_MS = 0.012f
    }
}
