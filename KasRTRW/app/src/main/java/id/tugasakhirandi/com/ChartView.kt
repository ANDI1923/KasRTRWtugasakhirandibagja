package id.tugasakhirandi.com

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Grafik batang (pemasukan/pengeluaran) + garis saldo. Beranimasi dan bisa disentuh. */
class ChartView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private var labels: List<String> = emptyList()
    private var masuk: List<Long> = emptyList()
    private var keluar: List<Long> = emptyList()
    private var saldo: List<Long> = emptyList()
    private var progress = 1f
    private var selected = -1
    private var downX = 0f
    private var downY = 0f
    private var anim: ValueAnimator? = null
    private val d = resources.displayMetrics.density

    private val cGreen = ContextCompat.getColor(ctx, R.color.green)
    private val cRed = ContextCompat.getColor(ctx, R.color.red)
    private val cAccent = ContextCompat.getColor(ctx, R.color.accent)
    private val cGrid = ContextCompat.getColor(ctx, R.color.chart_grid)
    private val cText = ContextCompat.getColor(ctx, R.color.text_secondary)
    private val cSoft = ContextCompat.getColor(ctx, R.color.accent_soft)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f * d; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f * d; color = cText }
    private val tipTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f * d; color = Color.WHITE }

    private fun withAlpha(color: Int, alpha: Int) =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    fun setData(l: List<String>, m: List<Long>, k: List<Long>, s: List<Long>) {
        labels = l; masuk = m; keluar = k; saldo = s
        selected = -1
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900
            interpolator = DecelerateInterpolator()
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }

    private fun compact(v: Long): String {
        val a = abs(v)
        val s = when {
            a >= 1_000_000 -> String.format(Locale.US, "%.1fjt", a / 1_000_000.0)
            a >= 1_000 -> "${a / 1000}rb"
            else -> "$a"
        }
        return if (v < 0) "-$s" else s
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val n = labels.size
        if (n == 0 || masuk.size != n || keluar.size != n || saldo.size != n) {
            txt.textAlign = Paint.Align.CENTER
            c.drawText("Belum ada data", width / 2f, height / 2f - (txt.ascent() + txt.descent()) / 2f, txt)
            return
        }
        val left = 52 * d
        val right = width - 10 * d
        val top = 18 * d
        val bottom = height - 28 * d
        val allValues = masuk + keluar + saldo
        val vmax = max(0L, allValues.max()).toFloat()
        val vmin = min(0L, allValues.min()).toFloat()
        val span = max(1f, vmax - vmin)
        fun y(v: Float) = bottom - (v - vmin) / span * (bottom - top)

        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f * d
        p.color = cGrid
        txt.textAlign = Paint.Align.RIGHT
        for (i in 0..3) {
            val v = vmin + span * i / 3f
            val yy = y(v)
            c.drawLine(left, yy, right, yy, p)
            c.drawText(compact(v.toLong()), left - 8 * d, yy - (txt.ascent() + txt.descent()) / 2f, txt)
        }

        val colW = (right - left) / n
        val base = y(0f)
        if (selected in 0 until n) {
            p.style = Paint.Style.FILL
            p.color = cSoft
            val inset = 2 * d
            c.drawRoundRect(
                RectF(left + colW * selected + inset, top, left + colW * (selected + 1) - inset, bottom),
                10 * d, 10 * d, p
            )
        }

        val bw = min(colW * 0.28f, 13 * d)
        p.style = Paint.Style.FILL
        for (i in 0 until n) {
            val cx = left + colW * (i + 0.5f)
            val masukY = y(masuk[i].toFloat())
            val keluarY = y(keluar[i].toFloat())
            val masukTop = min(base, masukY)
            val masukBottom = max(base, masukY)
            val keluarTop = min(base, keluarY)
            val keluarBottom = max(base, keluarY)
            val offsetM = (masukY - base) * (1f - progress)
            val offsetK = (keluarY - base) * (1f - progress)
            val masukRect = RectF(cx - bw - d, masukTop + offsetM, cx - d, masukBottom + offsetM)
            val keluarRect = RectF(cx + d, keluarTop + offsetK, cx + bw + d, keluarBottom + offsetK)
            if (masukRect.height() > 0.5f) {
                p.shader = LinearGradient(
                    0f, masukRect.top, 0f, masukRect.bottom,
                    cGreen, withAlpha(cGreen, 190), Shader.TileMode.CLAMP
                )
                c.drawRoundRect(masukRect, 5 * d, 5 * d, p)
            }
            if (keluarRect.height() > 0.5f) {
                p.shader = LinearGradient(
                    0f, keluarRect.top, 0f, keluarRect.bottom,
                    cRed, withAlpha(cRed, 190), Shader.TileMode.CLAMP
                )
                c.drawRoundRect(keluarRect, 5 * d, 5 * d, p)
            }
        }
        p.shader = null

        val path = Path()
        val points = ArrayList<Pair<Float, Float>>(n)
        for (i in 0 until n) {
            val cx = left + colW * (i + 0.5f)
            val cy = base - (base - y(saldo[i].toFloat())) * progress
            points += cx to cy
        }
        points.firstOrNull()?.let { path.moveTo(it.first, it.second) }
        for (i in 1 until points.size) {
            val previous = points[i - 1]
            val current = points[i]
            val middleX = (previous.first + current.first) / 2f
            path.cubicTo(middleX, previous.second, middleX, current.second, current.first, current.second)
        }
        line.strokeWidth = 7 * d
        line.color = withAlpha(cAccent, 48)
        c.drawPath(path, line)
        line.strokeWidth = 2.8f * d
        line.color = cAccent
        c.drawPath(path, line)
        p.style = Paint.Style.FILL
        for (i in 0 until n) {
            val (cx, cy) = points[i]
            p.color = cAccent
            c.drawCircle(cx, cy, (if (i == selected) 5.5f else 4f) * d, p)
            p.color = Color.WHITE
            c.drawCircle(cx, cy, (if (i == selected) 2.5f else 1.8f) * d, p)
        }

        txt.textAlign = Paint.Align.CENTER
        val step = max(1, ceil(n / 7.0).toInt())
        for (i in 0 until n) {
            if (i % step == 0 || i == selected) c.drawText(labels[i], left + colW * (i + 0.5f), height - 6 * d, txt)
        }

        if (selected in 0 until n) {
            val i = selected
            val l1 = labels[i]
            val l2 = "Masuk  " + Fmt.rupiah(masuk[i])
            val l3 = "Keluar  " + Fmt.rupiah(keluar[i])
            val l4 = "Saldo  " + Fmt.rupiah(saldo[i])
            val w = listOf(l1, l2, l3, l4).maxOf { tipTxt.measureText(it) } + 24 * d
            val h = 4 * 17 * d + 14 * d
            val cx = left + colW * (i + 0.5f)
            val x0 = min(max(cx - w / 2, 4 * d), width - w - 4 * d)
            val pointY = points[i].second
            val y0 = (pointY - h - 12 * d).coerceAtLeast(top)
                .coerceAtMost(max(top, bottom - h))
            p.style = Paint.Style.FILL
            p.color = Color.argb(242, 10, 26, 63)
            c.drawRoundRect(RectF(x0, y0, x0 + w, y0 + h), 12 * d, 12 * d, p)
            tipTxt.textAlign = Paint.Align.LEFT
            listOf(l1, l2, l3, l4).forEachIndexed { k, s ->
                c.drawText(s, x0 + 12 * d, y0 + 19 * d + k * 17 * d - 3 * d, tipTxt)
            }
        }
    }

    private fun pick(x: Float) {
        val n = labels.size
        if (n == 0) return
        val left = 40 * d
        val right = width - 6 * d
        val i = ((x - left) / ((right - left) / n)).toInt().coerceIn(0, n - 1)
        if (i != selected) {
            selected = i
            invalidate()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y
                pick(e.x)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(e.x - downX) > abs(e.y - downY)) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    pick(e.x)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(e)
    }

    override fun performClick(): Boolean = super.performClick()
}
