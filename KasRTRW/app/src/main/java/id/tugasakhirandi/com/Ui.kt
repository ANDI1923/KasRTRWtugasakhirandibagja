package id.tugasakhirandi.com

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.text.InputType
import android.util.Base64
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.recyclerview.widget.RecyclerView
import id.tugasakhirandi.com.databinding.ItemHeaderBinding
import id.tugasakhirandi.com.databinding.ItemRowBinding
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Baris generik untuk semua daftar. */
data class Row(
    val id: String,
    val title: String,
    val sub: String = "",
    val right: String = "",
    val rightColor: Int = 0,
    val header: Boolean = false
)

class RowAdapter(
    private val onClick: (Row) -> Unit,
    private val onLong: ((Row) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var items: List<Row> = emptyList()
    private var animatedUpTo = -1

    fun submit(list: List<Row>) {
        items = list
        animatedUpTo = -1
        notifyDataSetChanged()
    }

    class VH(val b: ItemRowBinding) : RecyclerView.ViewHolder(b.root)
    class HVH(val b: ItemHeaderBinding) : RecyclerView.ViewHolder(b.root)

    override fun getItemViewType(position: Int): Int = if (items[position].header) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == 1) HVH(ItemHeaderBinding.inflate(inf, parent, false))
        else VH(ItemRowBinding.inflate(inf, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val r = items[position]
        when (holder) {
            is HVH -> holder.b.tvHeader.text = r.title
            is VH -> {
                val ctx = holder.b.root.context
                holder.b.tvAvatar.text = r.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
                holder.b.tvTitle.text = r.title
                holder.b.tvSub.text = r.sub
                holder.b.tvSub.visibility = if (r.sub.isEmpty()) View.GONE else View.VISIBLE
                holder.b.tvRight.text = r.right
                holder.b.tvRight.setTextColor(
                    if (r.rightColor != 0) r.rightColor else ContextCompat.getColor(ctx, R.color.text_primary)
                )
                holder.b.root.setOnClickListener { onClick(r) }
                if (onLong != null) {
                    holder.b.root.setOnLongClickListener { onLong.invoke(r); true }
                } else {
                    holder.b.root.setOnLongClickListener(null)
                }
            }
        }
        val v = holder.itemView
        v.animate().cancel()
        if (position > animatedUpTo && position < 12) {
            animatedUpTo = position
            v.alpha = 0f
            v.translationY = 36f
            v.animate().alpha(1f).translationY(0f).setStartDelay(position * 45L).setDuration(380)
                .setInterpolator(DecelerateInterpolator()).start()
        } else {
            v.animate().setStartDelay(0L)
            v.alpha = 1f
            v.translationY = 0f
        }
    }

    override fun getItemCount(): Int = items.size
}

object Anim {
    fun enter(views: List<View>, startDelay: Long = 0L, step: Long = 70L) {
        views.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = 48f
            v.animate().alpha(1f).translationY(0f)
                .setStartDelay(startDelay + i * step).setDuration(450)
                .setInterpolator(DecelerateInterpolator()).start()
        }
    }

    fun enterChildren(group: ViewGroup, startDelay: Long = 0L) {
        enter((0 until group.childCount).map { group.getChildAt(it) }, startDelay)
    }

    fun count(tv: TextView, to: Long, format: (Long) -> String = { Fmt.rupiah(it) }) {
        val from = (tv.tag as? Long) ?: 0L
        tv.tag = to
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 900
            interpolator = DecelerateInterpolator()
            addUpdateListener { tv.text = format((from + (to - from) * it.animatedFraction).toLong()) }
            start()
        }
    }

    fun pressable(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }
            false
        }
    }

    fun pulse(v: View): ValueAnimator = ValueAnimator.ofFloat(1f, 0.35f).apply {
        duration = 800
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        addUpdateListener { v.alpha = it.animatedValue as Float }
        start()
    }

    fun shake(v: View) {
        v.animate().translationX(14f).setDuration(60).withEndAction {
            v.animate().translationX(-14f).setDuration(80).withEndAction {
                v.animate().translationX(0f).setDuration(60).start()
            }.start()
        }.start()
    }
}

/** Dua/lebih tab berbentuk pil dengan indikator yang meluncur. */
class PillTabs(
    private val box: View,
    private val indicator: View,
    private val tabs: List<TextView>,
    private val onSelect: (Int) -> Unit
) {
    var index = 0
        private set
    private var tabW = 0

    init {
        tabs.forEachIndexed { i, t -> t.setOnClickListener { select(i, true) } }
        box.post {
            tabW = (box.width - box.paddingLeft - box.paddingRight) / tabs.size
            val lp = indicator.layoutParams as FrameLayout.LayoutParams
            lp.width = tabW
            indicator.layoutParams = lp
            apply(false)
        }
    }

    fun select(i: Int, animate: Boolean = true, notify: Boolean = true) {
        index = i
        apply(animate)
        if (notify) onSelect(i)
    }

    private fun apply(animate: Boolean) {
        val x = (index * tabW).toFloat()
        if (animate) indicator.animate().translationX(x).setDuration(280)
            .setInterpolator(OvershootInterpolator(0.7f)).start()
        else indicator.translationX = x
        tabs.forEachIndexed { i, t ->
            t.setTextColor(
                ContextCompat.getColor(t.context, if (i == index) R.color.white else R.color.text_primary)
            )
        }
    }
}

open class BaseActivity : AppCompatActivity() {
    protected fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    protected fun goLogin() {
        startActivity(
            android.content.Intent(this, LoginActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }
}

object Dialogs {
    class Field(
        val hint: String,
        val inputType: Int = InputType.TYPE_CLASS_TEXT,
        val initial: String = ""
    )

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    private fun alive(ctx: Context): Boolean =
        !(ctx is Activity && (ctx.isFinishing || ctx.isDestroyed))

    /** [onSave] mengembalikan pesan error (dialog tetap terbuka) atau null jika sukses. */
    fun form(ctx: Context, title: String, fields: List<Field>, onSave: (List<String>) -> String?) {
        if (!alive(ctx)) return
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(ctx, 22), dp(ctx, 8), dp(ctx, 22), 0)
        val edits = fields.map { f ->
            val e = EditText(ctx)
            e.hint = f.hint
            e.inputType = f.inputType
            e.setText(f.initial)
            box.addView(e, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            e
        }
        val scroll = ScrollView(ctx)
        scroll.addView(box)
        val dlg = AlertDialog.Builder(ctx)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val err = onSave(edits.map { it.text.toString().trim() })
                if (err == null) dlg.dismiss() else Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
            }
        }
        dlg.show()
    }

    fun confirm(ctx: Context, msg: String, yes: String = "Ya", onYes: () -> Unit) {
        if (!alive(ctx)) return
        AlertDialog.Builder(ctx)
            .setMessage(msg)
            .setPositiveButton(yes) { _, _ -> onYes() }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun pilih(ctx: Context, title: String, items: Array<String>, onPick: (Int) -> Unit) {
        if (!alive(ctx)) return
        AlertDialog.Builder(ctx)
            .setTitle(title)
            .setItems(items) { _, i -> onPick(i) }
            .show()
    }

    fun info(ctx: Context, title: String, text: String) {
        if (!alive(ctx)) return
        val tv = TextView(ctx)
        tv.text = text
        tv.textSize = 15f
        tv.setLineSpacing(4f, 1f)
        tv.setPadding(dp(ctx, 22), dp(ctx, 12), dp(ctx, 22), dp(ctx, 4))
        val sv = ScrollView(ctx)
        sv.addView(tv)
        AlertDialog.Builder(ctx).setTitle(title).setView(sv).setPositiveButton("Tutup", null).show()
    }

    /** Ambil detail lengkap (termasuk foto nota) dari server lalu tampilkan. */
    fun detailTransaksi(ctx: Context, id: String) {
        Api.call("GET", "/api/transaksi/$id") { r ->
            if (!r.ok) {
                Toast.makeText(ctx, r.error ?: "Gagal memuat", Toast.LENGTH_SHORT).show()
                return@call
            }
            if (!alive(ctx)) return@call
            val o = r.obj
            val box = LinearLayout(ctx)
            box.orientation = LinearLayout.VERTICAL
            box.setPadding(dp(ctx, 22), dp(ctx, 12), dp(ctx, 22), dp(ctx, 4))
            val tv = TextView(ctx)
            tv.textSize = 15f
            tv.setLineSpacing(4f, 1f)
            tv.text = (if (o.optString("tipe") == "MASUK") "Pemasukan" else "Pengeluaran") +
                "\nJumlah: " + Fmt.rupiah(o.optLong("jumlah")) +
                "\nKategori: " + o.optString("kategori") +
                "\nKeterangan: " + o.optString("keterangan") +
                "\nTanggal: " + Fmt.tanggal(o.optLong("tanggal")) +
                "\nDicatat oleh: " + o.optString("dibuatOleh")
            box.addView(tv)
            val foto = o.optString("foto")
            if (foto.isNotEmpty()) {
                val bmp = PhotoUtil.fromBase64(foto)
                if (bmp != null) {
                    val iv = ImageView(ctx)
                    iv.adjustViewBounds = true
                    iv.setImageBitmap(bmp)
                    val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    lp.topMargin = dp(ctx, 12)
                    box.addView(iv, lp)
                }
            }
            val sv = ScrollView(ctx)
            sv.addView(box)
            AlertDialog.Builder(ctx).setTitle("Detail transaksi").setView(sv).setPositiveButton("Tutup", null).show()
        }
    }
}

object PhotoUtil {
    fun decodeUri(ctx: Context, uri: Uri, maxSide: Int = 900): Bitmap? {
        return try {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options()
            bounds.inJustDecodeBounds = true
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide * 2) sample *= 2
            val opts = BitmapFactory.Options()
            opts.inSampleSize = sample
            var bmp: Bitmap = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null
            val degrees = cr.openInputStream(uri)?.use { exifDegrees(it) } ?: 0
            val longest = maxOf(bmp.width, bmp.height)
            val m = Matrix()
            if (longest > maxSide) {
                val s = maxSide.toFloat() / longest
                m.postScale(s, s)
            }
            if (degrees != 0) m.postRotate(degrees.toFloat())
            if (!m.isIdentity) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            bmp
        } catch (e: Exception) {
            null
        }
    }

    private fun exifDegrees(input: InputStream): Int {
        return try {
            val exif = ExifInterface(input)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (e: Exception) {
            0
        }
    }

    fun toBase64(bmp: Bitmap): String {
        var q = 70
        var bytes = ByteArray(0)
        do {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, q, out)
            bytes = out.toByteArray()
            q -= 15
        } while (bytes.size > 600_000 && q > 10)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun fromBase64(s: String): Bitmap? {
        return try {
            val b = Base64.decode(s, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(b, 0, b.size)
        } catch (e: Exception) {
            null
        }
    }
}
