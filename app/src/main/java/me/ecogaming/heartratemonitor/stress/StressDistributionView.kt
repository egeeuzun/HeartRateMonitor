package me.ecogaming.heartratemonitor.stress

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import me.ecogaming.heartratemonitor.R
import kotlin.math.max

/** Shows how many of the measurements belong to each stress level. */
class StressDistributionView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val barHeight = 14 * density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(
            this@StressDistributionView, com.google.android.material.R.attr.colorOnSurface
        )
        textSize = 14 * density * resources.configuration.fontScale
    }
    private val rowHeight = max(barHeight, textPaint.fontSpacing) + 10 * density

    private val levels = StressLevel.values().reversed()
    private var percentages = levels.associateWith { 0 }

    fun setScores(scores: List<Int>) {
        percentages = StressLevel.percentages(scores)
        contentDescription = levels.joinToString { label(it) }
        invalidate()
    }

    private fun label(level: StressLevel) =
        context.getString(R.string.level_percentage, context.getString(level.label), percentages.getValue(level))

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize((rowHeight * levels.size).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val labelSpace = levels.maxOf { textPaint.measureText(label(it)) } + 10 * density
        levels.forEachIndexed { i, level ->
            val centerY = rowHeight * (i + 0.5f)
            val barWidth = (width - labelSpace) * percentages.getValue(level) / 100
            barPaint.color = ContextCompat.getColor(context, level.color)
            canvas.drawRoundRect(
                0f, centerY - barHeight / 2, barWidth, centerY + barHeight / 2,
                barHeight / 2, barHeight / 2, barPaint
            )
            val baseline = centerY - (textPaint.ascent() + textPaint.descent()) / 2
            canvas.drawText(label(level), if (barWidth > 0) barWidth + 10 * density else 0f, baseline, textPaint)
        }
    }
}
