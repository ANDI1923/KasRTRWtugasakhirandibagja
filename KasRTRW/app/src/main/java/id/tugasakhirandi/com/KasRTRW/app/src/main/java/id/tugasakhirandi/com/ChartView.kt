package id.tugasakhirandi.com

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
            c.drawText("Belum ada data", width / 2f, height / 2f, txt)
            return
        }
        val left = 40 * d
        val right = width - 6 * d
        val top = 10 * d
        val bottom = height - 24 * d
        val vmax = max(1L, max(masuk.max(), max(keluar.max(), saldo.max()))).toFloat()
        val vmin = min(0L, saldo.min()).toFloat()
        val span = max(1f, vmax - vmin)
        fun y(v: Float) = bottom - (v - vmin) / span * (bottom - top)

        // grid + label sumbu Y
        p.style = Paint.Style.STROKE; p.strokeWidth = 1f * d; p.color = cGrid
        txt.textAlign = Paint.Align.RIGHT
        for (i in 0..3) {
            val v = vmin + span * i / 3f
            val yy = y(v)
            c.drawLine(left, yy, right, yy, p)
            c.drawText(compact(v.toLong()), left - 6 * d, yy + 4 * d, txt)
        }

        val colW = (right - left) / n
        val base = y(0f)
        if (selected in 0 until n) {
            p.style = Paint.Style.FILL; p.color = cSoft
            c.drawRoundRect(RectF(left + colW * selected, top, left + colW * (selected + 1), bottom), 8 * d, 8 * d, p)
        }

        // batang
        val bw = min(colW * 0.3f, 14 * d)
        p.style = Paint.Style.FILL
        for (i in 0 until n) {
            val cx = left + colW * (i + 0.5f)
            val hm = (base - y(masuk[i].toFloat())) * progress
            val hk = (base - y(keluar[i].toFloat())) * progress
            p.color = cGreen
            if (hm > 0.5f) c.drawRoundRect(RectF(cx - bw - 1 * d, base - hm, cx - 1 * d, base), 4 * d, 4 * d, p)
            p.color = cRed
            if (hk > 0.5f) c.drawRoundRect(RectF(cx + 1 * d, base - hk, cx + bw + 1 * d, base), 4 * d, 4 * d, p)
        }

        // garis saldo
        val path = Path()
        for (i in 0 until n) {
            val cx = left + colW * (i + 0.5f)
            val cy = base - (base - y(saldo[i].toFloat())) * progress
            if (i == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
        }
        line.color = cAccent
        c.drawPath(path, line)
        p.color = cAccent
        for (i in 0 until n) {
            val cx = left + colW * (i + 0.5f)
            val cy = base - (base - y(saldo[i].toFloat())) * progress
            c.drawCircle(cx, cy, (if (i == selected) 5 else 3) * d, p)
        }

        // label sumbu X
        txt.textAlign = Paint.Align.CENTER
        val step = max(1, ceil(n / 7.0).toInt())
        for (i in 0 until n) {
            if (i % step == 0 || i == selected) c.drawText(labels[i], left + colW * (i + 0.5f), height - 6 * d, txt)
        }

        // tooltip
        if (selected in 0 until n) {
            val i = selected
            val l1 = labels[i]
            val l2 = "Masuk  " + Fmt.rupiah(masuk[i])
            val l3 = "Keluar  " + Fmt.rupiah(keluar[i])
            val l4 = "Saldo  " + Fmt.rupiah(saldo[i])
            val w = listOf(l1, l2, l3, l4).maxOf { tipTxt.measureText(it) } + 20 * d
            val h = 4 * 17 * d + 10 * d
            val cx = left + colW * (i + 0.5f)
            val x0 = min(max(cx - w / 2, left), right - w)
            p.style = Paint.Style.FILL; p.color = Color.argb(235, 10, 26, 63)
            c.drawRoundRect(RectF(x0, top, x0 + w, top + h), 12 * d, 12 * d, p)
            tipTxt.textAlign = Paint.Align.LEFT
            listOf(l1, l2, l3, l4).forEachIndexed { k, s ->
                c.drawText(s, x0 + 10 * d, top + 20 * d + k * 17 * d - 3 * d, tipTxt)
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
