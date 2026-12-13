package id.tugasakhirandi.com

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import id.tugasakhirandi.com.databinding.ActivityPaymentBinding
import org.json.JSONObject

/** Memulai pembayaran VA/QRIS lewat backend (Midtrans). Tidak ada QR/konfirmasi palsu. */
object Pay {
    private val bankNama = arrayOf("BCA", "BNI", "BRI", "CIMB Niaga", "Permata")
    private val bankKode = arrayOf("bca", "bni", "bri", "cimb", "permata")

    fun pilihDanMulai(ctx: Context, tagihanId: String, mode: String) {
        when (mode) {
            "QRIS" -> mulai(ctx, tagihanId, "QRIS", "")
            "VA" -> pilihBank(ctx, tagihanId)
            else -> Dialogs.pilih(ctx, "Pilih metode pembayaran", arrayOf("Virtual Account", "QRIS")) { i ->
                if (i == 0) pilihBank(ctx, tagihanId) else mulai(ctx, tagihanId, "QRIS", "")
            }
        }
    }

    private fun pilihBank(ctx: Context, id: String) {
        Dialogs.pilih(ctx, "Pilih bank", bankNama) { i -> mulai(ctx, id, "VA", bankKode[i]) }
    }

    fun mulai(ctx: Context, tagihanId: String, metode: String, bank: String) {
        Toast.makeText(ctx, "Membuat pembayaran...", Toast.LENGTH_SHORT).show()
        Api.call("POST", "/api/pembayaran", jsonOf("tagihanId" to tagihanId, "metode" to metode, "bank" to bank)) { r ->
            if (ctx is Activity && (ctx.isFinishing || ctx.isDestroyed)) return@call
            if (!r.ok) {
                Dialogs.info(ctx, "Pembayaran", r.error ?: "Gagal membuat pembayaran")
                return@call
            }
            ctx.startActivity(Intent(ctx, PaymentActivity::class.java).putExtra("id", r.obj.optString("id")))
        }
    }
}

class PembayaranFragment : ListFragment() {
    companion object {
        fun of(mode: String) = PembayaranFragment().apply { arguments = Bundle().apply { putString("mode", mode) } }
    }

    private val mode get() = arguments?.getString("mode") ?: "ALL"
    private var belum: List<JSONObject> = emptyList()
    override val emptyText get() = if (isRt) "Belum ada transaksi pembayaran online." else "Tidak ada tagihan atau pembayaran."

    override fun load() {
        showLoading()
        api("GET", "/api/ping") { p ->
            if (!p.ok) { showError(p.error ?: "Gagal terhubung"); return@api }
            val konf = p.obj.optBoolean("paymentConfigured")
            api("GET", "/api/pembayaran") { r ->
                if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
                val pays = r.arr.objs().filter { mode == "ALL" || (mode == "VA" && it.optString("metode") == "VA") || (mode == "QRIS" && it.optString("metode") == "QRIS") }
                if (isRt) {
                    tampil(konf, emptyList(), pays)
                } else {
                    api("GET", "/api/tagihan/belum") { t ->
                        if (!t.ok) { showError(t.error ?: "Gagal memuat"); return@api }
                        tampil(konf, t.arr.objs(), pays)
                    }
                }
            }
        }
    }

    private fun tampil(konf: Boolean, tagihan: List<JSONObject>, pays: List<JSONObject>) {
        belum = tagihan
        val rows = mutableListOf<Row>()
        if (!konf) rows.add(Row("info", "Pembayaran online (VA/QRIS) tidak tersedia di versi offline ini. Pembayaran dicatat tunai oleh RT.", header = true))
        if (tagihan.isNotEmpty()) {
            rows.add(Row("h1", "TAGIHAN BELUM DIBAYAR - ketuk untuk membayar", header = true))
            val m = merah()
            for (t in tagihan) {
                rows.add(Row(
                    "t:" + t.optString("id"), "${t.optString("jenisNama")} • ${Fmt.bulanLabel(t.optString("periode"))}",
                    "Jatuh tempo ${Fmt.tanggal(t.optLong("jatuhTempo"))}", Fmt.rupiah(t.optLong("nominal")), m
                ))
            }
        }
        if (pays.isNotEmpty()) {
            rows.add(Row("h2", "RIWAYAT PEMBAYARAN ONLINE", header = true))
            val g = hijau(); val m = merah(); val k = kuning()
            for (p in pays) {
                val st = p.optString("status")
                val (label, warna) = when (st) {
                    "settlement" -> "LUNAS" to g
                    "pending" -> "MENUNGGU" to k
                    "expire" -> "KEDALUWARSA" to m
                    else -> "GAGAL" to m
                }
                val cara = if (p.optString("metode") == "QRIS") "QRIS" else "VA ${p.optString("bank").uppercase()}"
                val judul = p.optString("jenisNama") + " • " + Fmt.bulanLabel(p.optString("periode")) + if (isRt) " • ${p.optString("wargaNama")}" else ""
                rows.add(Row("p:" + p.optString("id"), judul, "$cara • ${Fmt.tanggal(p.optLong("createdAt"))} • ${Fmt.rupiah(p.optLong("amount"))}", label, warna))
            }
        }
        showRows(rows)
    }

    override fun onRow(r: Row) {
        val ctx = requireContext()
        when {
            r.id.startsWith("t:") -> Pay.pilihDanMulai(ctx, r.id.removePrefix("t:"), mode)
            r.id.startsWith("p:") -> startActivity(Intent(ctx, PaymentActivity::class.java).putExtra("id", r.id.removePrefix("p:")))
        }
    }
}

class PaymentActivity : BaseActivity() {

    private lateinit var b: ActivityPaymentBinding
    private val handler = Handler(Looper.getMainLooper())
    private var id = ""
    private var qrDimuat = false
    private var selesai = false

    private val poll = object : Runnable {
        override fun run() {
            muat(false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.loggedIn(this)) { goLogin(); return }
        id = intent.getStringExtra("id") ?: ""
        if (id.isEmpty()) { finish(); return }
        b = ActivityPaymentBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }
        Anim.pressable(b.btnRefresh)
        b.btnRefresh.setOnClickListener { if (selesai) finish() else muat(true) }
        Anim.enter(listOf(b.card))
        muat(true)
    }

    private fun muat(manual: Boolean) {
        handler.removeCallbacks(poll)
        if (manual) b.btnRefresh.isEnabled = false
        Api.call("GET", "/api/pembayaran/$id") { r ->
            if (isFinishing || isDestroyed) return@call
            b.btnRefresh.isEnabled = true
            if (!r.ok) {
                toast(r.error ?: "Gagal memuat pembayaran")
                handler.postDelayed(poll, 8000)
                return@call
            }
            tampil(r.obj)
            if (r.obj.optString("status") == "pending") handler.postDelayed(poll, 6000)
        }
    }

    private fun tampil(o: JSONObject) {
        val st = o.optString("status")
        val va = o.optString("metode") == "VA"
        b.tvTitle.text = if (va) "Virtual Account" else "QRIS"
        b.tvInfo.text = "Iuran ${o.optString("jenisNama")} • ${Fmt.bulanLabel(o.optString("periode"))}"
        Anim.count(b.tvAmount, o.optLong("amount"))

        val (teks, warna) = when (st) {
            "settlement" -> "Pembayaran berhasil ✓" to R.color.green
            "pending" -> "Menunggu pembayaran" to R.color.amber
            "expire" -> "Kedaluwarsa" to R.color.red
            else -> "Pembayaran gagal" to R.color.red
        }
        b.tvStatus.text = teks
        b.tvStatus.setTextColor(ContextCompat.getColor(this, warna))

        val aktif = st == "pending"
        b.vaBox.visibility = if (va && aktif) View.VISIBLE else View.GONE
        b.qrBox.visibility = if (!va && aktif) View.VISIBLE else View.GONE

        if (va) {
            val nomor = o.optString("vaNumber")
            b.tvVaLabel.text = "Nomor Virtual Account ${o.optString("bank").uppercase()}"
            b.tvVa.text = nomor.chunked(4).joinToString(" ")
            b.btnCopy.setOnClickListener {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("VA", nomor))
                toast("Nomor VA disalin")
            }
            b.tvInstruksi.text = if (aktif)
                "1. Buka aplikasi m-banking atau ATM bank Anda.\n2. Pilih Transfer, lalu Virtual Account.\n3. Masukkan nomor VA di atas.\n4. Pastikan nominal sesuai, lalu konfirmasi.\n\nStatus diperbarui otomatis setelah pembayaran diterima."
            else ""
        } else {
            if (aktif && !qrDimuat) {
                val url = o.optString("qrUrl")
                if (url.isEmpty()) {
                    b.tvQrNote.text = "Penyedia pembayaran tidak mengirim gambar QR."
                } else {
                    qrDimuat = true
                    b.tvQrNote.text = "Memuat kode QR..."
                    Api.downloadBitmap(url) { bmp ->
                        if (isFinishing || isDestroyed) return@downloadBitmap
                        if (bmp != null) {
                            b.imgQr.setImageBitmap(bmp)
                            b.tvQrNote.text = "Pindai dengan aplikasi e-wallet atau mobile banking yang mendukung QRIS."
                        } else {
                            qrDimuat = false
                            b.tvQrNote.text = "Gagal memuat gambar QR. Tekan Perbarui status untuk mencoba lagi."
                        }
                    }
                }
            }
            b.tvInstruksi.text = if (aktif)
                "1. Buka aplikasi e-wallet atau mobile banking.\n2. Pilih Scan atau Bayar dengan QRIS.\n3. Pindai kode di atas dan konfirmasi pembayaran.\n\nStatus diperbarui otomatis setelah pembayaran diterima."
            else ""
        }

        if (st == "settlement") {
            b.tvInstruksi.text = "Pembayaran sudah diterima dan tercatat sebagai pemasukan kas RT. Terima kasih."
        } else if (st != "pending") {
            b.tvInstruksi.text = "Pembayaran ini tidak dapat dilanjutkan. Kembali dan buat pembayaran baru."
        }
        selesai = st != "pending"
        b.btnRefresh.text = if (selesai) "Selesai" else "Perbarui status"
    }

    override fun onDestroy() {
        handler.removeCallbacks(poll)
        super.onDestroy()
    }
}
