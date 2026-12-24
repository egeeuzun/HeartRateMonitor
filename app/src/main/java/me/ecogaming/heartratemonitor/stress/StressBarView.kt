package me.ecogaming.heartratemonitor.stress

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.google.android.material.color.MaterialColors
import me.ecogaming.heartratemonitor.R

/** Bar with one segment per stress level, marking a score and optionally an average. */
class StressBarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val barHeight = 32 * density
    private val gap = 3 * density
    private val markerRadius = 11 * density

    private val levels = StressLevel.values()
    private val colors = levels.map { ContextCompat.getColor(context, it.color) }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val averagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = BAR_INK
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        pathEffect = DashPathEffect(floatArrayOf(4 * density, 3 * density), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(
            this@StressBarView, com.google.android.material.R.attr.colorOnSurfaceVariant
        )
        textSize = 12 * density * resources.configuration.fontScale
    }
    private val path = Path()
    private val radii = FloatArray(8)

    private var hasScore = false
    private var average: Int? = null
    private var averageLabel = ""
    private val position = FloatValueHolder()
    private val spring = SpringAnimation(position).apply {
        spring = SpringForce().setStiffness(120f).setDampingRatio(0.7f)
        minimumVisibleChange = 0.1f
        addUpdateListener { _, _, _ -> invalidate() }
    }

    /** @param score null to show the bar without a marker */
    fun setScores(score: Int?, average: Int?, averageLabel: String) {
        this.average = average
        this.averageLabel = averageLabel
        hasScore = score != null
        if (score != null) spring.animateToFinalPosition(score.toFloat()) else spring.cancel()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        if (spring.canSkipToEnd() && spring.isRunning) spring.skipToEnd()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = (barHeight + 8 * density + textPaint.fontSpacing).toInt()
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec), resolveSize(height, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (i in levels.indices) {
            val from = x(levels[i].minScore.toFloat()) + if (i == 0) 0f else gap / 2
            val to = if (i == levels.lastIndex) width.toFloat() else x(levels[i + 1].minScore.toFloat()) - gap / 2
            val left = if (i == 0) barHeight / 2 else 4 * density
            val right = if (i == levels.lastIndex) barHeight / 2 else 4 * density
            // Corners in the order top left, top right, bottom right, bottom left
            for (corner in 0 until 8) radii[corner] = if (corner in 2..5) right else left
            path.rewind()
            path.addRoundRect(from, 0f, to, barHeight, radii, Path.Direction.CW)
            fillPaint.color = colors[i]
            canvas.drawPath(path, fillPaint)
        }

        val baseline = height - textPaint.descent()
        val first = context.getString(levels.first().label)
        val last = context.getString(levels.last().label)
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(first, 0f, baseline, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(last, width.toFloat(), baseline, textPaint)

        average?.let {
            canvas.drawLine(x(it.toFloat()), 0f, x(it.toFloat()), barHeight, averagePaint)
            // Stay between the other labels, or leave it out if there is no space
            val halfWidth = textPaint.measureText(averageLabel) / 2 + 8 * density
            val min = textPaint.measureText(first) + halfWidth
            val max = width - textPaint.measureText(last) - halfWidth
            if (min <= max) {
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(averageLabel, x(it.toFloat()).coerceIn(min, max), baseline, textPaint)
            }
        }

        if (hasScore) {
            val margin = markerRadius + 4 * density
            val markerX = x(position.value).coerceIn(margin, width - margin)
            fillPaint.color = BAR_INK
            canvas.drawCircle(markerX, barHeight / 2, markerRadius, fillPaint)
            fillPaint.color = MARKER
            canvas.drawCircle(markerX, barHeight / 2, markerRadius - 3 * density, fillPaint)
        }
    }

    private fun x(score: Float) = width * score / 100

    companion object {
        // On top of the level colours, which are the same in light and dark theme
        private const val BAR_INK = 0xFF1B1B1F.toInt()
        private const val MARKER = 0xFFFFFFFF.toInt()
    }
}
