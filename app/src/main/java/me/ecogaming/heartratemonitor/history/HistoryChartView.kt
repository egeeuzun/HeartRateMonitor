package me.ecogaming.heartratemonitor.history

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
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

    /** The line has this colour within a value range, e.g. for a stress level. */
    class Zone(val from: Int, val to: Int, val color: Int)

    class Label(val position: Float, val text: String)

    var onPointSelected: ((ChartPoint?) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val lineColor = themeColor(androidx.appcompat.R.attr.colorPrimary)
    private val textColor = themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant)
    private val surfaceColor = themeColor(com.google.android.material.R.attr.colorSurfaceContainer)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = 11 * density * resources.configuration.fontScale
    }
    private val gridPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(textColor, 40)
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
        pathEffect = DashPathEffect(floatArrayOf(2 * density, 4 * density), 0f)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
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

    // Everything that stays the same between frames is calculated only once
    private var plotLeft = 0f
    private var plotRight = 0f
    private val plotTop = 8 * density
    private var plotBottom = 0f

    /**
     * @param ticks ascending values of the grid lines, the first and last one limit the axis
     * @param average shown as dotted line
     */
    fun setData(
        points: List<ChartPoint>, labels: List<Label>, ticks: List<Int>, zones: List<Zone>, average: Int?
    ) {
        this.points = points
        this.labels = labels
        this.ticks = ticks
        this.zones = zones
        this.average = average
        selected = null
        updateGeometry()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = updateGeometry()

    private fun updateGeometry() {
        if (width == 0 || height == 0) return
        plotLeft = ticks.maxOf { textPaint.measureText(it.toString()) } + 8 * density
        plotRight = width - 8 * density
        plotBottom = height - textPaint.textSize - 10 * density

        val shader = if (zones.isEmpty()) null else {
            // Each colour is reached in the middle of its zone
            val range = (ticks.last() - ticks.first()).toFloat()
            LinearGradient(
                0f, plotBottom, 0f, plotTop, IntArray(zones.size) { zones[it].color },
                FloatArray(zones.size) { ((zones[it].from + zones[it].to) / 2f - ticks.first()) / range },
                Shader.TileMode.CLAMP
            )
        }
        linePaint.color = lineColor
        linePaint.shader = shader
        rangePaint.color = lineColor
        rangePaint.shader = shader
        rangePaint.alpha = 90
        // Leave space between the days of a month
        rangePaint.strokeWidth = if (points.size > 14) 5 * density else 8 * density

        linePath.rewind()
        points.forEachIndexed { i, point ->
            if (i == 0) linePath.moveTo(x(point.position), y(point.average))
            else linePath.lineTo(x(point.position), y(point.average))
        }
    }

    private fun x(position: Float) = plotLeft + position * (plotRight - plotLeft)

    private fun y(value: Int): Float {
        val fraction = (value - ticks.first()).toFloat() / (ticks.last() - ticks.first())
        return plotBottom - fraction * (plotBottom - plotTop)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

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
        canvas.drawPath(linePath, linePaint)

        val scale = if (points.size > 14) 0.7f else 1f
        for (point in points) {
            val radius = (if (point === selected) 7 else 4) * density * scale
            dotPaint.color = surfaceColor
            canvas.drawCircle(x(point.position), y(point.average), radius + 2 * density * scale, dotPaint)
            dotPaint.color = zones.lastOrNull { point.average >= it.from }?.color ?: lineColor
            canvas.drawCircle(x(point.position), y(point.average), radius, dotPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // All values are also available in the list
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (points.isEmpty()) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val nearest = points.minByOrNull { abs(x(it.position) - event.x) }
                if (nearest !== selected) {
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
