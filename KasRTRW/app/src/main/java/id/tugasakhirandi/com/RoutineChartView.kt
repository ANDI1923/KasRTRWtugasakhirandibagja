package id.tugasakhirandi.com

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.max

class RoutineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private var labels = emptyList<String>()
    private var hadir = emptyList<Int>()
    private var ganti = emptyList<Int>()
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f * d
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textAlign = Paint.Align.CENTER
    }

    fun setData(labels: List<String>, hadir: List<Int>, ganti: List<Int>) {
        this.labels = labels
        this.hadir = hadir
        this.ganti = ganti
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (labels.isEmpty()) {
            text.textAlign = Paint.Align.CENTER
            canvas.drawText("Belum ada grafik rutinitas", width / 2f, height / 2f, text)
            return
        }
        val left = 12f * d
        val right = width - 12f * d
        val top = 14f * d
        val bottom = height - 28f * d
        val column = (right - left) / labels.size
        val maxValue = max(1, max(hadir.maxOrNull() ?: 0, ganti.maxOrNull() ?: 0))
        val green = ContextCompat.getColor(context, R.color.green)
        val yellow = ContextCompat.getColor(context, R.color.yellow)
        val grid = ContextCompat.getColor(context, R.color.chart_grid)
        paint.color = grid
        paint.strokeWidth = d
        for (i in 0..3) {
            val y = top + (bottom - top) * i / 3f
            canvas.drawLine(left, y, right, y, paint)
        }
        paint.style = Paint.Style.FILL
        labels.forEachIndexed { i, label ->
            val cx = left + column * (i + 0.5f)
            val barWidth = (column * 0.28f).coerceAtMost(18f * d)
            val hadirHeight = (bottom - top) * (hadir.getOrNull(i) ?: 0) / maxValue
            val gantiHeight = (bottom - top) * (ganti.getOrNull(i) ?: 0) / maxValue
            paint.color = green
            canvas.drawRoundRect(RectF(cx - barWidth - d, bottom - hadirHeight, cx - d, bottom), 4f * d, 4f * d, paint)
            paint.color = yellow
            canvas.drawRoundRect(RectF(cx + d, bottom - gantiHeight, cx + barWidth + d, bottom), 4f * d, 4f * d, paint)
            text.textAlign = Paint.Align.CENTER
            val short = if (label.length > 9) label.take(8) + "." else label
            canvas.drawText(short, cx, height - 8f * d, text)
        }
    }
}
