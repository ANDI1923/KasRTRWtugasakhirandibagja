package id.tugasakhirandi.com

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class RoutineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var labels = emptyList<String>()
    private var hadir = emptyList<Int>()
    private var ganti = emptyList<Int>()
    private var progress = 1f
    private var animation: ValueAnimator? = null
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.5f * d
        color = ContextCompat.getColor(context, R.color.text_secondary)
    }

    fun setData(labels: List<String>, hadir: List<Int>, ganti: List<Int>) {
        this.labels = labels
        this.hadir = hadir
        this.ganti = ganti
        animation?.cancel()
        animation = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 750
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animation?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (labels.isEmpty()) {
            text.textAlign = Paint.Align.CENTER
            canvas.drawText(
                "Belum ada grafik rutinitas",
                width / 2f,
                height / 2f - (text.ascent() + text.descent()) / 2f,
                text
            )
            return
        }

        val left = 38f * d
        val right = width - 10f * d
        val top = 14f * d
        val bottom = height - 29f * d
        if (right <= left || bottom <= top) return

        val maxValue = max(
            1,
            max(hadir.maxOrNull() ?: 0, ganti.maxOrNull() ?: 0)
        )
        val tick = max(1, ceil(maxValue / 3.0).toInt())
        val axisMax = tick * 3f
        val plotHeight = bottom - top
        val grid = ContextCompat.getColor(context, R.color.chart_grid)

        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d
        paint.color = grid
        text.textAlign = Paint.Align.RIGHT
        for (i in 0..3) {
            val value = tick * i
            val y = bottom - plotHeight * value / axisMax
            canvas.drawLine(left, y, right, y, paint)
            canvas.drawText(
                value.toString(),
                left - 7f * d,
                y - (text.ascent() + text.descent()) / 2f,
                text
            )
        }

        val green = ContextCompat.getColor(context, R.color.green)
        val yellow = ContextCompat.getColor(context, R.color.yellow)
        val column = (right - left) / labels.size
        val barWidth = min(column * 0.27f, 16f * d)
        paint.style = Paint.Style.FILL

        labels.forEachIndexed { i, label ->
            val cx = left + column * (i + 0.5f)
            val hadirValue = hadir.getOrNull(i) ?: 0
            val gantiValue = ganti.getOrNull(i) ?: 0
            val hadirHeight = plotHeight * hadirValue / axisMax * progress
            val gantiHeight = plotHeight * gantiValue / axisMax * progress
            val hadirRect = RectF(
                cx - barWidth - d,
                bottom - hadirHeight,
                cx - d,
                bottom
            )
            val gantiRect = RectF(
                cx + d,
                bottom - gantiHeight,
                cx + barWidth + d,
                bottom
            )

            if (hadirHeight > 0.5f) {
                paint.shader = LinearGradient(
                    0f, hadirRect.top, 0f, bottom,
                    green, Color.argb(185, Color.red(green), Color.green(green), Color.blue(green)),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(hadirRect, 5f * d, 5f * d, paint)
            }
            if (gantiHeight > 0.5f) {
                paint.shader = LinearGradient(
                    0f, gantiRect.top, 0f, bottom,
                    yellow, Color.argb(185, Color.red(yellow), Color.green(yellow), Color.blue(yellow)),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(gantiRect, 5f * d, 5f * d, paint)
            }
        }
        paint.shader = null

        text.textAlign = Paint.Align.CENTER
        val labelStep = max(1, ceil(labels.size / 8.0).toInt())
        labels.forEachIndexed { i, label ->
            if (i % labelStep == 0 || i == labels.lastIndex) {
                val short = if (label.length > 9) label.take(8) + "." else label
                canvas.drawText(short, left + column * (i + 0.5f), height - 7f * d, text)
            }
        }
    }
}
