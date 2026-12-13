package id.tugasakhirandi.com

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import id.tugasakhirandi.com.databinding.ActivityTransaksiFormBinding
import java.io.File
import java.util.Calendar

class TransaksiFormActivity : BaseActivity() {

    private lateinit var b: ActivityTransaksiFormBinding
    private lateinit var tabs: PillTabs
    private var bitmap: Bitmap? = null
    private var tanggal: Long = System.currentTimeMillis()
    private var cameraUri: Uri? = null

    private val pilihGambar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) aturFoto(PhotoUtil.decodeUri(this, uri))
    }

    private val ambilFoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) aturFoto(PhotoUtil.decodeUri(this, u))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.loggedIn(this)) { goLogin(); return }
        if (!Session.isRt(this)) { finish(); return }
        b = ActivityTransaksiFormBinding.inflate(layoutInflater)
        setContentView(b.root)

        tabs = PillTabs(b.tabBox, b.indicator, listOf(b.tabMasuk, b.tabKeluar)) { }
        if (intent.getStringExtra("tipe") == "KELUAR") {
            b.tabBox.post { tabs.select(1, animate = false, notify = false) }
        }
        tampilTanggal()
        Anim.pressable(b.btnSimpan)
        Anim.enter(listOf(b.formCard))

        b.btnBack.setOnClickListener { finish() }
        b.btnTanggal.setOnClickListener {
            val c = Calendar.getInstance()
            c.timeInMillis = tanggal
            DatePickerDialog(this, { _, y, m, d ->
                tanggal = Fmt.tengahHari(y, m, d)
                tampilTanggal()
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }
        b.btnGaleri.setOnClickListener { pilihGambar.launch("image/*") }
        b.btnKamera.setOnClickListener {
            try {
                val dir = File(cacheDir, "images")
                dir.mkdirs()
                val f = File(dir, "nota_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
                cameraUri = uri
                ambilFoto.launch(uri)
            } catch (e: ActivityNotFoundException) {
                toast("Aplikasi kamera tidak ditemukan. Gunakan Galeri.")
            } catch (e: Exception) {
                toast("Tidak bisa membuka kamera: ${e.message}")
            }
        }
        b.btnHapusFoto.setOnClickListener { aturFoto(null) }
        b.btnSimpan.setOnClickListener { simpan() }
    }

    private fun tampilTanggal() {
        b.btnTanggal.text = "Tanggal: ${Fmt.tanggal(tanggal)}"
    }

    private fun aturFoto(bmp: Bitmap?) {
        bitmap = bmp
        if (bmp != null) {
            b.imgNota.setImageBitmap(bmp)
            b.imgNota.visibility = View.VISIBLE
            b.btnHapusFoto.visibility = View.VISIBLE
        } else {
            b.imgNota.setImageDrawable(null)
            b.imgNota.visibility = View.GONE
            b.btnHapusFoto.visibility = View.GONE
        }
    }

    private fun error(msg: String) {
        b.tvError.text = msg
        b.tvError.visibility = View.VISIBLE
        Anim.shake(b.formCard)
    }

    private fun simpan() {
        b.tvError.visibility = View.GONE
        val jumlah = b.etJumlah.text.toString().trim().toLongOrNull()
        val kategori = b.etKategori.text.toString().trim()
        val ket = b.etKet.text.toString().trim()
        if (jumlah == null || jumlah <= 0L) { error("Jumlah harus lebih dari 0"); return }
        if (kategori.isEmpty()) { error("Kategori wajib diisi"); return }
        if (ket.isEmpty()) { error("Keterangan wajib diisi"); return }

        b.btnSimpan.isEnabled = false
        b.btnSimpan.text = ""
        b.progress.visibility = View.VISIBLE
        val foto = bitmap?.let { PhotoUtil.toBase64(it) } ?: ""
        val body = jsonOf(
            "tipe" to (if (tabs.index == 0) "MASUK" else "KELUAR"),
            "jumlah" to jumlah, "kategori" to kategori, "keterangan" to ket,
            "tanggal" to tanggal, "foto" to foto
        )
        Api.call("POST", "/api/transaksi", body) { r ->
            if (isFinishing || isDestroyed) return@call
            b.progress.visibility = View.GONE
            b.btnSimpan.isEnabled = true
            b.btnSimpan.text = "Simpan"
            if (r.ok) {
                toast("Transaksi tersimpan")
                finish()
            } else {
                error(r.error ?: "Gagal menyimpan")
            }
        }
    }
}
