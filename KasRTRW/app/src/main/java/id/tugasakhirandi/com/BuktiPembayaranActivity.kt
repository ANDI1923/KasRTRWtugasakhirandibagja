package id.tugasakhirandi.com

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import id.tugasakhirandi.com.databinding.ActivityBuktiPembayaranBinding
import java.io.File

class BuktiPembayaranActivity : BaseActivity() {
    private lateinit var b: ActivityBuktiPembayaranBinding
    private var foto: Bitmap? = null
    private var cameraUri: Uri? = null
    private val tagihanId by lazy { intent.getStringExtra("tagihanId").orEmpty() }

    private val pilihGambar = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) aturFoto(PhotoUtil.decodeUri(this, uri))
    }

    private val ambilFoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) aturFoto(PhotoUtil.decodeUri(this, uri))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.loggedIn(this) || Session.isRt(this)) {
            finish()
            return
        }
        if (tagihanId.isEmpty()) {
            finish()
            return
        }

        b = ActivityBuktiPembayaranBinding.inflate(layoutInflater)
        setContentView(b.root)
        val jenis = intent.getStringExtra("jenisNama").orEmpty()
        val periode = intent.getStringExtra("periode").orEmpty()
        val nominal = intent.getLongExtra("nominal", 0L)
        b.tvTagihan.text = "$jenis • ${Fmt.bulanLabel(periode)}\n${Fmt.rupiah(nominal)}"
        Anim.enter(listOf(b.formCard))
        Anim.pressable(b.btnBack)
        Anim.pressable(b.btnGaleri)
        Anim.pressable(b.btnKamera)
        Anim.pressable(b.btnKirim)

        b.btnBack.setOnClickListener { finish() }
        b.btnGaleri.setOnClickListener { pilihGambar.launch("image/*") }
        b.btnKamera.setOnClickListener {
            try {
                val dir = File(cacheDir, "payment-proofs")
                if (!dir.exists() && !dir.mkdirs()) {
                    tampilError("Tidak dapat menyiapkan penyimpanan foto.")
                    return@setOnClickListener
                }
                val file = File(dir, "bukti_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
                cameraUri = uri
                ambilFoto.launch(uri)
            } catch (e: ActivityNotFoundException) {
                tampilError("Aplikasi kamera tidak ditemukan. Silakan pilih foto dari Galeri.")
            } catch (e: Exception) {
                tampilError("Tidak dapat membuka kamera: ${e.message ?: "kesalahan tidak diketahui"}")
            }
        }
        b.btnHapusFoto.setOnClickListener { aturFoto(null) }
        b.btnKirim.setOnClickListener { kirim() }
    }

    private fun aturFoto(bitmap: Bitmap?) {
        foto = bitmap
        if (bitmap == null) {
            b.imgBukti.setImageDrawable(null)
            b.imgBukti.visibility = View.GONE
            b.btnHapusFoto.visibility = View.GONE
            tampilError("Foto tidak dapat dibaca. Coba pilih gambar lain.")
        } else {
            b.tvError.visibility = View.GONE
            b.imgBukti.setImageBitmap(bitmap)
            b.imgBukti.visibility = View.VISIBLE
            b.btnHapusFoto.visibility = View.VISIBLE
        }
    }

    private fun tampilError(message: String) {
        b.tvError.text = message
        b.tvError.visibility = View.VISIBLE
        Anim.shake(b.formCard)
    }

    private fun kirim() {
        b.tvError.visibility = View.GONE
        val bitmap = foto
        if (bitmap == null) {
            tampilError("Foto bukti pembayaran wajib dipilih.")
            return
        }
        val encoded = PhotoUtil.toBase64(bitmap)
        if (encoded.isEmpty() || encoded.length > 1_000_000) {
            tampilError("Ukuran foto terlalu besar. Pilih foto yang lebih kecil.")
            return
        }

        b.btnKirim.isEnabled = false
        b.progress.visibility = View.VISIBLE
        val request = jsonOf(
            "tagihanId" to tagihanId,
            "foto" to encoded,
            "keterangan" to b.etKeterangan.text.toString().trim()
        )
        Api.call("POST", "/api/bukti-pembayaran", request) { result ->
            if (isFinishing || isDestroyed) return@call
            b.progress.visibility = View.GONE
            b.btnKirim.isEnabled = true
            if (result.ok) {
                toast("Bukti terkirim. Menunggu pemeriksaan Ketua RT di perangkat ini.")
                finish()
            } else {
                tampilError(result.error ?: "Bukti pembayaran gagal disimpan.")
            }
        }
    }
}
