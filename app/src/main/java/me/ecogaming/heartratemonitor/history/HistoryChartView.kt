package me.ecogaming.heartratemonitor.history

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import kotlin.math.abs
import kotlin.math.max

/** Values over time. Days with several measurements show their range as a vertical bar. */
class HistoryChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    /** A coloured background area, e.g. for a stress level. */
    class Zone(val from: Int, val to: Int, val color: Int)

    class Label(val position: Float, val text: String)

    var onPointSelected: ((ChartPoint?) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val lineColor = themeColor(com.google.android.material.R.attr.colorPrimary)
    private val textColor = themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
    private val surfaceColor = themeColor(com.google.android.material.R.attr.colorSurface)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = 11 * resources.displayMetrics.scaledDensity
    }
    private val gridPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(textColor, 50)
        strokeWidth = density
    }
    private val crosshairPaint = Paint().apply {
        color = textColor
        strokeWidth = density
    }
    private val averagePaint = Paint().apply {
        color = textColor
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        pathEffect = DashPathEffect(floatArrayOf(6 * density, 4 * density), 0f)
    }
    private val zonePaint = Paint()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = lineColor
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        strokeJoin = Paint.Join.ROUND
    }
    private val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(lineColor, 90)
        strokeWidth = 8 * density
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePath = Path()

    private var points = emptyList<ChartPoint>()
    private var labels = emptyList<Label>()
    private var ticks = listOf(0, 100)
    private var zones = emptyList<Zone>()
    private var average: Int? = null
    private var selected: ChartPoint? = null

    /**
     * @param ticks ascending values of the grid lines, the first and last one limit the axis
     * @param average shown as dashed line
     */
    fun setData(
        points: List<ChartPoint>, labels: List<Label>, ticks: List<Int>, zones: List<Zone>, average: Int?
    ) {
        this.average = average
        this.points = points
        this.labels = labels
        this.ticks = ticks
        this.zones = zones
        selected = null
        invalidate()
    }

    private val plotLeft get() = ticks.maxOf { textPaint.measureText(it.toString()) } + 8 * density
    private val plotRight get() = width - 8 * density
    private val plotTop get() = 8 * density
    private val plotBottom get() = height - textPaint.textSize - 10 * density

    private fun x(position: Float) = plotLeft + position * (plotRight - plotLeft)

    private fun y(value: Int): Float {
        val fraction = (value - ticks.first()).toFloat() / (ticks.last() - ticks.first())
        return plotBottom - fraction * (plotBottom - plotTop)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        for (zone in zones) {
            zonePaint.color = ColorUtils.setAlphaComponent(zone.color, 36)
            canvas.drawRect(plotLeft, y(zone.to), plotRight, y(zone.from), zonePaint)
        }

        textPaint.textAlign = Paint.Align.RIGHT
        for (tick in ticks) {
            canvas.drawLine(plotLeft, y(tick), plotRight, y(tick), gridPaint)
            canvas.drawText(tick.toString(), plotLeft - 6 * density, y(tick) + textPaint.textSize / 3, textPaint)
        }

        textPaint.textAlign = Paint.Align.CENTER
        for (label in labels) {
            // Keep labels at the border inside of the view
            val halfWidth = textPaint.measureText(label.text) / 2
            val labelX = x(label.position).coerceIn(halfWidth, max(halfWidth, width - halfWidth))
            canvas.drawText(label.text, labelX, height - 2 * density, textPaint)
        }

        average?.let { canvas.drawLine(plotLeft, y(it), plotRight, y(it), averagePaint) }
        selected?.let { canvas.drawLine(x(it.position), plotTop, x(it.position), plotBottom, crosshairPaint) }

        for (point in points) {
            if (point.min != point.max) {
                canvas.drawLine(x(point.position), y(point.min), x(point.position), y(point.max), rangePaint)
            }
        }

        linePath.rewind()
        points.forEachIndexed { i, point ->
            if (i == 0) linePath.moveTo(x(point.position), y(point.average))
            else linePath.lineTo(x(point.position), y(point.average))
        }
        canvas.drawPath(linePath, linePaint)

        for (point in points) {
            val radius = (if (point == selected) 6 else 4) * density
            dotPaint.color = surfaceColor
            canvas.drawCircle(x(point.position), y(point.average), radius + 2 * density, dotPaint)
            dotPaint.color = lineColor
            canvas.drawCircle(x(point.position), y(point.average), radius, dotPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // All values are also available in the list
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (points.isEmpty()) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val nearest = points.minByOrNull { abs(x(it.position) - event.x) }
                if (nearest != selected) {
                    selected = nearest
                    onPointSelected?.invoke(nearest)
                    invalidate()
                }
            }
        }
        return true
    }

    private fun themeColor(attribute: Int) = MaterialColors.getColor(this, attribute)
}
