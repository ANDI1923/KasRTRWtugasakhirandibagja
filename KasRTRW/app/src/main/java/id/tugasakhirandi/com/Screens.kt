package id.tugasakhirandi.com

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONObject

private fun s(o: JSONObject, k: String) = o.optString(k, "")

/* ---------------------------------------------------------------- Data Warga (RT) */
class WargaFragment : ListFragment() {
    private var data: List<JSONObject> = emptyList()
    override val fabVisible get() = true
    override val emptyText get() = "Belum ada data warga. Tekan + untuk menambah."

    override fun load() {
        showLoading()
        api("GET", "/api/warga") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            showRows(data.map {
                val sub = listOf(
                    if (s(it, "noKk").isNotEmpty()) "KK ${s(it, "noKk")}" else "", s(it, "hubungan"), s(it, "alamat")
                ).filter { x -> x.isNotEmpty() }.joinToString(" • ")
                Row(s(it, "id"), s(it, "nama"), sub, s(it, "noHp"))
            })
        }
    }

    override fun onRow(r: Row) {
        val w = data.firstOrNull { s(it, "id") == r.id } ?: return
        Dialogs.pilih(requireContext(), s(w, "nama"), arrayOf("Ubah", "Hapus")) { i ->
            if (i == 0) form(w) else Dialogs.confirm(requireContext(), "Hapus warga ${s(w, "nama")}?", "Hapus") {
                api("DELETE", "/api/warga/${s(w, "id")}") { x -> if (x.ok) load() else toast(x.error ?: "Gagal") }
            }
        }
    }

    override fun onFab() = form(null)

    private fun form(w: JSONObject?) {
        Dialogs.form(
            requireContext(), if (w == null) "Tambah warga" else "Ubah warga",
            listOf(
                Dialogs.Field("Nama lengkap", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, w?.let { s(it, "nama") } ?: ""),
                Dialogs.Field("NIK", InputType.TYPE_CLASS_NUMBER, w?.let { s(it, "nik") } ?: ""),
                Dialogs.Field("No. KK (sama untuk satu keluarga)", InputType.TYPE_CLASS_NUMBER, w?.let { s(it, "noKk") } ?: ""),
                Dialogs.Field("Hubungan (Kepala Keluarga/Istri/Anak)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, w?.let { s(it, "hubungan") } ?: ""),
                Dialogs.Field("Alamat / No. rumah", InputType.TYPE_CLASS_TEXT, w?.let { s(it, "alamat") } ?: ""),
                Dialogs.Field("No. HP", InputType.TYPE_CLASS_PHONE, w?.let { s(it, "noHp") } ?: ""),
                Dialogs.Field("Email akun (opsional)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, w?.let { s(it, "email") } ?: "")
            )
        ) { v ->
            when {
                v[0].isEmpty() -> "Nama wajib diisi"
                v[6].isNotEmpty() && !Patterns.EMAIL_ADDRESS.matcher(v[6]).matches() -> "Email tidak valid"
                else -> {
                    val body = jsonOf("nama" to v[0], "nik" to v[1], "noKk" to v[2],
                        "hubungan" to v[3], "alamat" to v[4], "noHp" to v[5], "email" to v[6])
                    val method = if (w == null) "POST" else "PUT"
                    val path = if (w == null) "/api/warga" else "/api/warga/${s(w, "id")}"
                    api(method, path, body) { x -> if (x.ok) load() else toast(x.error ?: "Gagal menyimpan") }
                    null
                }
            }
        }
    }
}

/* ---------------------------------------------------------------- Data Keluarga */
class KeluargaFragment : ListFragment() {
    private var data: List<JSONObject> = emptyList()
    override val emptyText get() = if (isRt) "Belum ada data keluarga." else "Data keluarga Anda belum dihubungkan. Minta RT mengisi email Anda di Data Warga."

    override fun load() {
        showLoading()
        api("GET", "/api/keluarga") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            showRows(data.map {
                val n = it.optJSONArray("anggota")?.length() ?: 0
                val kk = if (s(it, "noKk").isNotEmpty()) "KK ${s(it, "noKk")} • " else ""
                Row(s(it, "key"), "Keluarga ${s(it, "kepala")}", "$kk$n anggota • ${s(it, "alamat")}")
            })
        }
    }

    override fun onRow(r: Row) {
        val k = data.firstOrNull { s(it, "key") == r.id } ?: return
        val ang = k.optJSONArray("anggota")?.objs() ?: emptyList()
        Dialogs.info(requireContext(), "Keluarga ${s(k, "kepala")}", ang.joinToString("\n") { "• ${s(it, "nama")} (${s(it, "hubungan")})" })
    }
}

/* ---------------------------------------------------------------- Kas / Pemasukan / Pengeluaran */
class TransaksiFragment : ListFragment() {
    companion object {
        fun of(tipe: String) = TransaksiFragment().apply { arguments = Bundle().apply { putString("tipe", tipe) } }
    }

    private val tipe get() = arguments?.getString("tipe") ?: ""
    private var data: List<JSONObject> = emptyList()
    override val fabVisible get() = isRt
    override val emptyText get() = "Belum ada transaksi"

    override fun load() {
        showLoading()
        api("GET", "/api/transaksi" + if (tipe.isNotEmpty()) "?tipe=$tipe" else "") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            val g = hijau(); val m = merah()
            showRows(data.map {
                val masuk = s(it, "tipe") == "MASUK"
                Row(
                    s(it, "id"), "${s(it, "kategori")}: ${s(it, "keterangan")}",
                    Fmt.tanggal(it.optLong("tanggal")) + if (it.optBoolean("hasFoto")) " • ada foto nota" else "",
                    (if (masuk) "+" else "-") + Fmt.rupiah(it.optLong("jumlah")), if (masuk) g else m
                )
            })
        }
    }

    override fun onRow(r: Row) = Dialogs.detailTransaksi(requireContext(), r.id)

    override fun onRowLong(r: Row) {
        if (!isRt) return
        val t = data.firstOrNull { s(it, "id") == r.id } ?: return
        if (s(t, "tagihanId").isNotEmpty()) { toast("Pemasukan dari iuran dibatalkan lewat menu Iuran Warga."); return }
        Dialogs.confirm(requireContext(), "Hapus transaksi ${s(t, "kategori")} ${Fmt.rupiah(t.optLong("jumlah"))}?", "Hapus") {
            api("DELETE", "/api/transaksi/${r.id}") { x -> if (x.ok) load() else toast(x.error ?: "Gagal menghapus") }
        }
    }

    override fun onFab() {
        startActivity(Intent(requireContext(), TransaksiFormActivity::class.java).putExtra("tipe", if (tipe == "KELUAR") "KELUAR" else "MASUK"))
    }
}

/* ---------------------------------------------------------------- Iuran (tagihan) */
class IuranFragment : ListFragment() {
    private var periode = Fmt.bulanKey(System.currentTimeMillis())
    private var data: List<JSONObject> = emptyList()
    private var tvBulan: TextView? = null
    private var tvRingkas: TextView? = null
    override val fabVisible get() = isRt
    override val emptyText get() = if (isRt) "Belum ada tagihan bulan ini. Tekan + lalu pilih \"Buat tagihan\"." else "Tidak ada tagihan untuk bulan ini."

    private fun navBtn(text: String, onClick: () -> Unit): TextView {
        val t = TextView(requireContext())
        t.text = text
        t.gravity = Gravity.CENTER
        t.textSize = 24f
        t.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary))
        t.setBackgroundResource(R.drawable.bg_circle_glass)
        t.setOnClickListener { onClick() }
        Anim.pressable(t)
        val d = Dialogs.dp(requireContext(), 44)
        t.layoutParams = LinearLayout.LayoutParams(d, d)
        return t
    }

    override fun buildHeader(): View {
        val ctx = requireContext()
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(Dialogs.dp(ctx, 16), Dialogs.dp(ctx, 4), Dialogs.dp(ctx, 16), Dialogs.dp(ctx, 4))
        val row = LinearLayout(ctx)
        row.gravity = Gravity.CENTER_VERTICAL
        val label = TextView(ctx)
        label.gravity = Gravity.CENTER
        label.textSize = 17f
        label.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        label.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
        label.layoutParams = LinearLayout.LayoutParams(0, ViewGroupWrap, 1f)
        tvBulan = label
        row.addView(navBtn("‹") { periode = Fmt.geser(periode, -1); load() })
        row.addView(label)
        row.addView(navBtn("›") { periode = Fmt.geser(periode, 1); load() })
        box.addView(row)
        val sum = TextView(ctx)
        sum.gravity = Gravity.CENTER
        sum.textSize = 13f
        sum.setPadding(0, Dialogs.dp(ctx, 6), 0, 0)
        sum.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
        tvRingkas = sum
        box.addView(sum)
        return box
    }

    override fun load() {
        showLoading()
        tvBulan?.text = Fmt.bulanLabel(periode)
        val per = periode
        api("GET", "/api/tagihan?periode=$per") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            if (per != periode) return@api
            data = r.arr.objs().sortedWith(compareBy({ s(it, "wargaNama").lowercase() }, { s(it, "jenisNama").lowercase() }))
            val now = System.currentTimeMillis()
            val g = hijau(); val m = merah()
            val lunas = data.count { it.optBoolean("lunas") }
            val sisa = data.filter { !it.optBoolean("lunas") }.sumOf { it.optLong("nominal") }
            tvRingkas?.text = if (data.isEmpty()) "" else "Lunas $lunas dari ${data.size} • Belum dibayar ${Fmt.rupiah(sisa)}"
            showRows(data.map {
                val ok = it.optBoolean("lunas")
                val sub = Fmt.rupiah(it.optLong("nominal")) + " • " +
                    if (ok) "Dibayar ${Fmt.tanggal(it.optLong("tanggalBayar"))}" else "Jatuh tempo ${Fmt.tanggal(it.optLong("jatuhTempo"))}"
                val label = when {
                    ok -> "LUNAS"
                    it.optLong("jatuhTempo") < now -> "TERLAMBAT"
                    else -> "BELUM"
                }
                val title = if (isRt) "${s(it, "wargaNama")} • ${s(it, "jenisNama")}" else s(it, "jenisNama")
                Row(s(it, "id"), title, sub, label, if (ok) g else m)
            })
        }
    }

    override fun onRow(r: Row) {
        val t = data.firstOrNull { s(it, "id") == r.id } ?: return
        val lunas = t.optBoolean("lunas")
        val ctx = requireContext()
        if (isRt) {
            if (!lunas) {
                Dialogs.confirm(ctx, "Tandai LUNAS (tunai):\n${s(t, "wargaNama")} - ${s(t, "jenisNama")} (${Fmt.rupiah(t.optLong("nominal"))})?\nOtomatis tercatat sebagai pemasukan kas.", "Tandai lunas") {
                    api("POST", "/api/tagihan/${r.id}/bayar") { x -> if (x.ok) load() else toast(x.error ?: "Gagal") }
                }
            } else {
                Dialogs.confirm(ctx, "Batalkan pelunasan ${s(t, "wargaNama")} - ${s(t, "jenisNama")}? Catatan pemasukan terkait akan dihapus.", "Batalkan") {
                    api("POST", "/api/tagihan/${r.id}/batal") { x -> if (x.ok) load() else toast(x.error ?: "Gagal") }
                }
            }
        } else if (!lunas) {
            Dialogs.info(ctx, "Pembayaran iuran",
                "Bayar langsung kepada pengurus RT. Lampirkan bukti transfer atau tunai, lalu minta RT mencatat pelunasan agar kas dan laporan diperbarui.")
        }
    }

    override fun onFab() {
        Dialogs.pilih(requireContext(), "Iuran", arrayOf("Buat tagihan ${Fmt.bulanLabel(periode)}", "Kelola jenis iuran")) { i ->
            if (i == 1) main()?.navigate("jenis") else buat()
        }
    }

    private fun buat() {
        api("POST", "/api/tagihan/generate", jsonOf("periode" to periode)) { r ->
            if (r.ok) {
                val n = r.obj.optInt("dibuat")
                toast(if (n > 0) "$n tagihan berhasil dibuat" else "Semua tagihan bulan ini sudah ada")
                load()
            } else toast(r.error ?: "Gagal membuat tagihan")
        }
    }

    override fun onDestroyView() {
        tvBulan = null
        tvRingkas = null
        super.onDestroyView()
    }
}

private const val ViewGroupWrap = android.view.ViewGroup.LayoutParams.WRAP_CONTENT

/* ---------------------------------------------------------------- Jenis iuran (RT) */
class JenisFragment : ListFragment() {
    private var data: List<JSONObject> = emptyList()
    override val fabVisible get() = true
    override val emptyText get() = "Belum ada jenis iuran (keamanan, kebersihan, sosial, dll). Tekan +."

    override fun load() {
        showLoading()
        api("GET", "/api/jenis") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            showRows(data.map { Row(s(it, "id"), s(it, "nama"), "Jatuh tempo tanggal ${it.optInt("jatuhTempo")} tiap bulan", Fmt.rupiah(it.optLong("nominal"))) })
        }
    }

    override fun onRow(r: Row) {
        val j = data.firstOrNull { s(it, "id") == r.id } ?: return
        Dialogs.pilih(requireContext(), s(j, "nama"), arrayOf("Ubah", "Hapus")) { i ->
            if (i == 0) form(j) else Dialogs.confirm(requireContext(), "Hapus jenis iuran ${s(j, "nama")}? Tagihan yang sudah dibuat tidak ikut terhapus.", "Hapus") {
                api("DELETE", "/api/jenis/${r.id}") { x -> if (x.ok) load() else toast(x.error ?: "Gagal") }
            }
        }
    }

    override fun onFab() = form(null)

    private fun form(j: JSONObject?) {
        Dialogs.form(
            requireContext(), if (j == null) "Tambah jenis iuran" else "Ubah jenis iuran",
            listOf(
                Dialogs.Field("Nama iuran (mis. Keamanan)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS, j?.let { s(it, "nama") } ?: ""),
                Dialogs.Field("Nominal per bulan (Rp)", InputType.TYPE_CLASS_NUMBER, j?.optLong("nominal")?.toString() ?: ""),
                Dialogs.Field("Jatuh tempo tanggal (1-28)", InputType.TYPE_CLASS_NUMBER, j?.optInt("jatuhTempo")?.toString() ?: "10")
            )
        ) { v ->
            val nominal = v[1].toLongOrNull() ?: 0L
            val tgl = v[2].toIntOrNull() ?: 0
            when {
                v[0].isEmpty() -> "Nama iuran wajib diisi"
                nominal <= 0L -> "Nominal harus lebih dari 0"
                tgl !in 1..28 -> "Tanggal jatuh tempo harus 1 sampai 28"
                else -> {
                    val body = jsonOf("nama" to v[0], "nominal" to nominal, "jatuhTempo" to tgl)
                    val method = if (j == null) "POST" else "PUT"
                    val path = if (j == null) "/api/jenis" else "/api/jenis/${s(j, "id")}"
                    api(method, path, body) { x -> if (x.ok) load() else toast(x.error ?: "Gagal menyimpan") }
                    null
                }
            }
        }
    }
}

/* ---------------------------------------------------------------- Pengumuman */
class PengumumanFragment : ListFragment() {
    private var data: List<JSONObject> = emptyList()
    override val fabVisible get() = isRt
    override val emptyText get() = "Belum ada pengumuman"

    override fun load() {
        showLoading()
        api("GET", "/api/pengumuman") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            showRows(data.map { Row(s(it, "id"), s(it, "judul"), s(it, "isi").take(70) + " • " + Fmt.tanggal(it.optLong("tanggal"))) })
        }
    }

    override fun onRow(r: Row) {
        val p = data.firstOrNull { s(it, "id") == r.id } ?: return
        Dialogs.info(requireContext(), s(p, "judul"), s(p, "isi") + "\n\n" + Fmt.tanggal(p.optLong("tanggal")) + " • " + s(p, "oleh"))
    }

    override fun onRowLong(r: Row) {
        if (!isRt) return
        Dialogs.confirm(requireContext(), "Hapus pengumuman ini?", "Hapus") {
            api("DELETE", "/api/pengumuman/${r.id}") { x -> if (x.ok) load() else toast(x.error ?: "Gagal") }
        }
    }

    override fun onFab() {
        Dialogs.form(
            requireContext(), "Pengumuman baru",
            listOf(
                Dialogs.Field("Judul", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES),
                Dialogs.Field("Isi pengumuman", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            )
        ) { v ->
            if (v[0].isEmpty() || v[1].isEmpty()) "Judul dan isi wajib diisi" else {
                api("POST", "/api/pengumuman", jsonOf("judul" to v[0], "isi" to v[1])) { x -> if (x.ok) load() else toast(x.error ?: "Gagal") }
                null
            }
        }
    }
}

/* ---------------------------------------------------------------- Permohonan */
class PermohonanFragment : ListFragment() {
    private var data: List<JSONObject> = emptyList()
    override val fabVisible get() = !isRt
    override val emptyText get() = if (isRt) "Belum ada permohonan dari warga." else "Belum ada permohonan. Tekan + untuk mengajukan."

    override fun load() {
        showLoading()
        api("GET", "/api/permohonan") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            val g = hijau(); val m = merah(); val k = kuning()
            showRows(data.map {
                val st = s(it, "status")
                val title = if (isRt) "${s(it, "jenis")} • ${s(it, "wargaNama")}" else s(it, "jenis")
                Row(s(it, "id"), title, s(it, "isi").take(60) + " • " + Fmt.tanggal(it.optLong("tanggal")), st.uppercase(),
                    when (st) { "disetujui" -> g; "ditolak" -> m; else -> k })
            })
        }
    }

    override fun onRow(r: Row) {
        val p = data.firstOrNull { s(it, "id") == r.id } ?: return
        if (isRt && s(p, "status") == "menunggu") {
            Dialogs.pilih(requireContext(), s(p, "jenis"), arrayOf("Lihat isi", "Setujui", "Tolak")) { i ->
                when (i) {
                    0 -> Dialogs.info(requireContext(), s(p, "jenis"), s(p, "isi"))
                    else -> api("POST", "/api/permohonan/${r.id}/status", jsonOf("status" to if (i == 1) "disetujui" else "ditolak")) { x ->
                        if (x.ok) load() else toast(x.error ?: "Gagal")
                    }
                }
            }
        } else {
            Dialogs.info(requireContext(), s(p, "jenis"), s(p, "isi") + "\n\nStatus: " + s(p, "status"))
        }
    }

    override fun onFab() {
        Dialogs.form(
            requireContext(), "Ajukan permohonan",
            listOf(
                Dialogs.Field("Jenis (mis. Surat pengantar, Izin acara)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES),
                Dialogs.Field("Keterangan", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            )
        ) { v ->
            if (v[0].isEmpty() || v[1].isEmpty()) "Jenis dan keterangan wajib diisi" else {
                api("POST", "/api/permohonan", jsonOf("jenis" to v[0], "isi" to v[1])) { x ->
                    if (x.ok) { toast("Permohonan terkirim"); load() } else toast(x.error ?: "Gagal")
                }
                null
            }
        }
    }
}

/* ---------------------------------------------------------------- Riwayat transaksi (iuran yang sudah dibayar) */
class RiwayatFragment : ListFragment() {
    override val emptyText get() = "Belum ada pembayaran iuran"

    override fun load() {
        showLoading()
        api("GET", "/api/tagihan") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            val g = hijau()
            val l = r.arr.objs().filter { it.optBoolean("lunas") }.sortedByDescending { it.optLong("tanggalBayar") }
            showRows(l.map {
                Row(
                    s(it, "id"), "${s(it, "jenisNama")} • ${Fmt.bulanLabel(s(it, "periode"))}",
                    "Dibayar ${Fmt.tanggal(it.optLong("tanggalBayar"))} • ${s(it, "metode").ifEmpty { "Tunai" }}",
                    Fmt.rupiah(it.optLong("nominal")), g
                )
            })
        }
    }
}

/* ---------------------------------------------------------------- Pendaftaran warga */
class PendaftaranFragment : ListFragment() {
    private var data = emptyList<JSONObject>()
    override val emptyText get() = "Belum ada pengajuan pendaftaran warga."

    override fun load() {
        showLoading()
        api("GET", "/api/pendaftaran") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            val g = hijau(); val m = merah(); val k = kuning()
            showRows(data.map {
                Row(s(it, "id"), s(it, "nama"), "NIK ${s(it, "nik")} • ${s(it, "alamat")}",
                    s(it, "status").uppercase(),
                    when (s(it, "status")) { "disetujui" -> g; "ditolak" -> m; else -> k })
            })
        }
    }

    override fun onRow(r: Row) {
        val item = data.firstOrNull { s(it, "id") == r.id } ?: return
        if (!isRt) return
        if (s(item, "status") == "menunggu") {
            Dialogs.pilih(requireContext(), s(item, "nama"), arrayOf("Lihat data", "Setujui", "Tolak")) { i ->
                when (i) {
                    0 -> Dialogs.info(requireContext(), "Data pendaftaran",
                        "Nama: ${s(item, "nama")}\nEmail: ${s(item, "email")}\nNIK: ${s(item, "nik")}\nKK: ${s(item, "noKk")}\nAlamat: ${s(item, "alamat")}\nHP: ${s(item, "noHp")}")
                    1 -> prosesPendaftaran(r.id, "disetujui")
                    2 -> prosesPendaftaran(r.id, "ditolak")
                }
            }
        } else {
            Dialogs.info(requireContext(), s(item, "nama"), "Status pendaftaran: ${s(item, "status")}")
        }
    }

    private fun prosesPendaftaran(id: String, status: String) {
        api("POST", "/api/pendaftaran/$id/status", jsonOf("status" to status)) { r ->
            if (r.ok) load() else toast(r.error ?: "Gagal memproses")
        }
    }
}

/* ---------------------------------------------------------------- Komunitas */
class KomunitasFragment : ListFragment() {
    private var data = emptyList<JSONObject>()
    override val fabVisible get() = true
    override val emptyText get() = "Belum ada pesan komunitas."

    override fun load() {
        showLoading()
        api("GET", "/api/komunitas") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            showRows(data.map {
                Row(s(it, "id"), s(it, "nama"), s(it, "pesan") + " • " + Fmt.tanggal(it.optLong("tanggal")))
            })
        }
    }

    override fun onFab() {
        Dialogs.form(requireContext(), "Pesan komunitas",
            listOf(Dialogs.Field("Pesan", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES))
        ) { v ->
            if (v[0].isEmpty()) "Pesan wajib diisi" else {
                api("POST", "/api/komunitas", jsonOf("pesan" to v[0])) { r ->
                    if (r.ok) load() else toast(r.error ?: "Gagal mengirim")
                }
                null
            }
        }
    }

    override fun onRow(r: Row) {
        val item = data.firstOrNull { s(it, "id") == r.id } ?: return
        Dialogs.info(requireContext(), s(item, "nama"), s(item, "pesan") + "\n\n" + Fmt.tanggal(item.optLong("tanggal")))
    }
}

/* ---------------------------------------------------------------- Rutinitas dan absensi */
class RutinitasFragment : ListFragment() {
    private var data = emptyList<JSONObject>()
    override val fabVisible get() = isRt
    override val emptyText get() = "Belum ada jadwal rutinitas."

    override fun load() {
        showLoading()
        api("GET", "/api/rutinitas") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            data = r.arr.objs()
            showRows(data.map {
                Row(s(it, "id"), s(it, "nama"), "${s(it, "jenis")} • ${s(it, "hari")} ${s(it, "jam")} • ${s(it, "lokasi")}",
                    s(it, "hari").uppercase())
            })
        }
    }

    override fun onFab() {
        Dialogs.form(requireContext(), "Tambah rutinitas",
            listOf(
                Dialogs.Field("Nama kegiatan", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES),
                Dialogs.Field("Jenis (Siskamling/Kerja bakti/Agustusan)", InputType.TYPE_CLASS_TEXT),
                Dialogs.Field("Hari", InputType.TYPE_CLASS_TEXT),
                Dialogs.Field("Jam", InputType.TYPE_CLASS_TEXT),
                Dialogs.Field("Lokasi", InputType.TYPE_CLASS_TEXT)
            )
        ) { v ->
            if (v[0].isEmpty() || v[2].isEmpty()) "Nama kegiatan dan hari wajib diisi" else {
                api("POST", "/api/rutinitas", jsonOf(
                    "nama" to v[0], "jenis" to v[1].ifEmpty { "Rutinitas" },
                    "hari" to v[2], "jam" to v[3], "lokasi" to v[4]
                )) { r -> if (r.ok) load() else toast(r.error ?: "Gagal menyimpan") }
                null
            }
        }
    }

    override fun onRow(r: Row) {
        val item = data.firstOrNull { s(it, "id") == r.id } ?: return
        if (isRt) {
            Dialogs.pilih(requireContext(), s(item, "nama"), arrayOf("Lihat jadwal", "Hapus jadwal")) { i ->
                if (i == 0) Dialogs.info(requireContext(), s(item, "nama"),
                    "${s(item, "jenis")}\n${s(item, "hari")} ${s(item, "jam")}\nLokasi: ${s(item, "lokasi")}")
                else Dialogs.confirm(requireContext(), "Hapus jadwal ${s(item, "nama")}?", "Hapus") {
                    api("DELETE", "/api/rutinitas/${r.id}") { x -> if (x.ok) load() else toast(x.error ?: "Gagal") }
                }
            }
        } else {
            Dialogs.pilih(requireContext(), s(item, "nama"), arrayOf("Konfirmasi hadir", "Ajukan ganti hari")) { i ->
                if (i == 0) kirimAbsensi(r.id, "hadir", "")
                else Dialogs.form(requireContext(), "Ajukan ganti hari",
                    listOf(
                        Dialogs.Field("Hari pengganti", InputType.TYPE_CLASS_TEXT),
                        Dialogs.Field("Alasan", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
                    )
                ) { v ->
                    if (v[0].isEmpty()) "Hari pengganti wajib diisi" else {
                        kirimAbsensi(r.id, "ganti", v[0], v[1]); null
                    }
                }
            }
        }
    }

    private fun kirimAbsensi(rutinitasId: String, jenis: String, hariGanti: String, keterangan: String = "") {
        api("POST", "/api/absensi", jsonOf(
            "rutinitasId" to rutinitasId, "jenis" to jenis,
            "hariGanti" to hariGanti, "keterangan" to keterangan
        )) { r -> if (r.ok) toast("Konfirmasi terkirim") else toast(r.error ?: "Gagal") }
    }
}

/* ---------------------------------------------------------------- Profil & Pengaturan */
class ProfilFragment : ListFragment() {
    override fun load() {
        showLoading()
        api("GET", "/api/me") { r ->
            if (!r.ok) { showError(r.error ?: "Gagal memuat"); return@api }
            val o = r.obj
            val w = o.optJSONObject("warga")
            val rows = mutableListOf(
                Row("1", s(o, "nama"), "Nama"),
                Row("2", s(o, "email"), "Email"),
                Row("3", if (s(o, "role") == "rt") "Pengurus RT" else "Warga", "Peran")
            )
            if (w != null) {
                rows.add(Row("h", "Data kependudukan", header = true))
                rows.add(Row("4", s(w, "noKk").ifEmpty { "-" }, "No. KK"))
                rows.add(Row("5", s(w, "nik").ifEmpty { "-" }, "NIK"))
                rows.add(Row("6", s(w, "hubungan").ifEmpty { "-" }, "Hubungan keluarga"))
                rows.add(Row("7", s(w, "alamat").ifEmpty { "-" }, "Alamat"))
                rows.add(Row("8", s(w, "noHp").ifEmpty { "-" }, "No. HP"))
            } else if (s(o, "role") != "rt") {
                rows.add(Row("h", "Data kependudukan", header = true))
                rows.add(Row("8", "Belum terhubung", "Minta RT mengisi email ini di Data Warga"))
            }
            showRows(rows)
        }
    }
}

class PengaturanFragment : ListFragment() {
    override fun load() {
        val ctx = requireContext()
        val tema = when (Session.theme(ctx)) {
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO -> "Terang"
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES -> "Gelap"
            else -> "Ikuti sistem"
        }
        showRows(
            listOf(
                Row("tema", "Tema tampilan", tema, "Ubah"),
                Row("tentang", "Tentang aplikasi", "Kas RT/RW offline • data tersimpan di perangkat ini")
            )
        )
    }

    override fun onRow(r: Row) {
        val ctx = requireContext()
        when (r.id) {
            "tema" -> Dialogs.pilih(ctx, "Tema tampilan", arrayOf("Ikuti sistem", "Terang", "Gelap")) { i ->
                val mode = when (i) {
                    1 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
                    2 -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                    else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
                Session.setTheme(ctx, mode)
                androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(mode)
            }
            "tentang" -> Dialogs.info(ctx, "Kas RT/RW", "Aplikasi pengelolaan kas dan iuran RT/RW.\n\nBerjalan offline. Data hanya tersimpan di perangkat ini dan tidak disinkronkan.\n\nPackage: id.tugasakhirandi.com")
        }
    }
}
