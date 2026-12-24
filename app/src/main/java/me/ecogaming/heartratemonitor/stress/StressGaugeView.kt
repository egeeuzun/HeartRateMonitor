package me.ecogaming.heartratemonitor.stress

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import me.ecogaming.heartratemonitor.R

/** Horizontal bar from low to high stress, marking the current score and the personal average. */
class StressGaugeView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val markerSize = 12 * density
    private val barHeight = 16 * density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@StressGaugeView, com.google.android.material.R.attr.colorOnSurface)
        strokeWidth = 2 * density
    }
    private val markerPath = Path()

    private var score: Int? = null
    private var average: Int? = null

    fun setScores(score: Int?, average: Int?) {
        this.score = score
        this.average = average
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = (barHeight + 2 * markerSize).toInt()
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(height, heightMeasureSpec)
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        barPaint.shader = LinearGradient(
            markerSize, 0f, w - markerSize, 0f,
            intArrayOf(
                ContextCompat.getColor(context, R.color.stress_low),
                ContextCompat.getColor(context, R.color.stress_medium),
                ContextCompat.getColor(context, R.color.stress_high)
            ), null, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val top = markerSize
        val bottom = top + barHeight
        canvas.drawRoundRect(
            markerSize, top, width - markerSize, bottom, barHeight / 2, barHeight / 2, barPaint
        )
        score?.let {
            // Triangle above the bar
            val x = position(it)
            markerPath.reset()
            markerPath.moveTo(x - markerSize / 2, 0f)
            markerPath.lineTo(x + markerSize / 2, 0f)
            markerPath.lineTo(x, markerSize)
            markerPath.close()
            canvas.drawPath(markerPath, markerPaint)
        }
        average?.let {
            // Line through the bar
            val x = position(it)
            canvas.drawLine(x, top, x, bottom + markerSize / 2, markerPaint)
        }
    }

    private fun position(score: Int) = markerSize + (width - 2 * markerSize) * score / 100f
}
