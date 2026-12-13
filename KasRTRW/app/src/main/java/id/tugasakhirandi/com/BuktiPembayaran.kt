package id.tugasakhirandi.com

import android.app.AlertDialog
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONObject

class BuktiPembayaranFragment : ListFragment() {
    private var data: List<JSONObject> = emptyList()
    override val emptyText get() = "Belum ada bukti pembayaran yang dikirim warga."

    override fun load() {
        if (!isRt) {
            showError("Menu ini khusus untuk akun Ketua RT.")
            return
        }
        showLoading()
        api("GET", "/api/bukti-pembayaran") { result ->
            if (!result.ok) {
                showError(result.error ?: "Gagal memuat bukti pembayaran")
                return@api
            }
            data = result.arr.objs()
            val green = hijau()
            val red = merah()
            val amber = kuning()
            showRows(data.map {
                val status = it.optString("status")
                Row(
                    it.optString("id"),
                    "${it.optString("wargaNama")} • ${it.optString("jenisNama")}",
                    "${Fmt.bulanLabel(it.optString("periode"))} • ${Fmt.rupiah(it.optLong("nominal"))} • ${Fmt.tanggal(it.optLong("tanggal"))}",
                    status.uppercase(),
                    when (status) {
                        "disetujui" -> green
                        "ditolak" -> red
                        "menunggu" -> amber
                        else -> ContextCompat.getColor(requireContext(), R.color.text_secondary)
                    }
                )
            })
        }
    }

    override fun onRow(r: Row) {
        if (!isRt) return
        val proof = data.firstOrNull { it.optString("id") == r.id } ?: return
        val ctx = requireContext()
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Dialogs.dp(ctx, 22), Dialogs.dp(ctx, 14), Dialogs.dp(ctx, 22), Dialogs.dp(ctx, 8))
        }
        val details = TextView(ctx).apply {
            text = buildString {
                append("Warga: ${proof.optString("wargaNama")}")
                append("\nTagihan: ${proof.optString("jenisNama")} • ${Fmt.bulanLabel(proof.optString("periode"))}")
                append("\nNominal: ${Fmt.rupiah(proof.optLong("nominal"))}")
                append("\nDikirim: ${Fmt.tanggal(proof.optLong("tanggal"))}")
                proof.optString("keterangan").takeIf { it.isNotBlank() }?.let { append("\nKeterangan: $it") }
                if (proof.optString("status") != "menunggu") {
                    append("\nStatus: ${proof.optString("status")}")
                    append("\nDiperiksa oleh: ${proof.optString("diperiksaOleh")}")
                }
            }
            textSize = 15f
            setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
            setLineSpacing(Dialogs.dp(ctx, 4).toFloat(), 1f)
        }
        content.addView(details)
        PhotoUtil.fromBase64(proof.optString("foto"))?.let { bitmap ->
            content.addView(ImageView(ctx).apply {
                adjustViewBounds = true
                setImageBitmap(bitmap)
                contentDescription = "Foto bukti pembayaran"
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Dialogs.dp(ctx, 260)
            ).apply {
                topMargin = Dialogs.dp(ctx, 12)
            })
        }
        val scroll = ScrollView(ctx).apply { addView(content) }
        val pending = proof.optString("status") == "menunggu"
        val dialog = AlertDialog.Builder(ctx)
            .setTitle("Bukti pembayaran")
            .setView(scroll)
            .setNegativeButton("Tutup", null)
            .apply {
                if (pending) {
                    setNeutralButton("Tolak", null)
                    setPositiveButton("Setujui", null)
                }
            }
            .create()
        dialog.setOnShowListener {
            if (!pending) return@setOnShowListener
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                ubahStatus(proof, "disetujui", dialog)
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                Dialogs.confirm(ctx, "Tolak bukti pembayaran ini? Warga dapat mengirim ulang bukti.", "Tolak") {
                    ubahStatus(proof, "ditolak", dialog)
                }
            }
        }
        dialog.show()
    }

    private fun ubahStatus(proof: JSONObject, status: String, dialog: AlertDialog) {
        api("POST", "/api/bukti-pembayaran/${proof.optString("id")}/status", jsonOf("status" to status)) { result ->
            if (result.ok) {
                toast(if (status == "disetujui") "Bukti disetujui dan iuran dicatat lunas." else "Bukti ditolak.")
                dialog.dismiss()
                load()
            } else {
                toast(result.error ?: "Status bukti gagal diperbarui.")
            }
        }
    }
}
