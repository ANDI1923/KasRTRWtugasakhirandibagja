package id.tugasakhirandi.com

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import kotlin.math.cos
import kotlin.math.sin

/** Latar gradien dengan "blob" cahaya lembut yang bergerak pelan. Kartu kaca tampak membias di atasnya. */
class GlassBackground @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val c0 = ContextCompat.getColor(ctx, R.color.bg_start)
    private val c1 = ContextCompat.getColor(ctx, R.color.bg_end)
    private val b1 = ContextCompat.getColor(ctx, R.color.blob1)
    private val b2 = ContextCompat.getColor(ctx, R.color.blob2)
    private val b3 = ContextCompat.getColor(ctx, R.color.blob3)
    private var t = 0f
    private var bg: LinearGradient? = null
    private var g1: RadialGradient? = null
    private var g2: RadialGradient? = null
    private var g3: RadialGradient? = null

    private val anim = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 24000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
    }

    private fun radial(r: Float, color: Int) =
        RadialGradient(0f, 0f, r, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bg = LinearGradient(0f, 0f, 0f, h.toFloat(), c0, c1, Shader.TileMode.CLAMP)
        g1 = radial(w * 0.75f, b1)
        g2 = radial(w * 0.65f, b2)
        g3 = radial(w * 0.6f, b3)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    private fun blob(c: Canvas, g: RadialGradient?, x: Float, y: Float, r: Float) {
        if (g == null) return
        paint.shader = g
        c.save()
        c.translate(x, y)
        c.drawCircle(0f, 0f, r, paint)
        c.restore()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.shader = bg
        c.drawRect(0f, 0f, w, h, paint)
        blob(c, g1, w * (0.15f + 0.08f * sin(t)), h * (0.12f + 0.04f * cos(t)), w * 0.75f)
        blob(c, g2, w * (0.95f + 0.06f * cos(t * 1f)), h * (0.45f + 0.05f * sin(t)), w * 0.65f)
        blob(c, g3, w * (0.2f + 0.07f * cos(t)), h * (0.92f + 0.03f * sin(t)), w * 0.6f)
    }
}
