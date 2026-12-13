package id.tugasakhirandi.com

import android.animation.ValueAnimator
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import id.tugasakhirandi.com.databinding.FragmentDashboardBinding
import id.tugasakhirandi.com.databinding.ItemRowBinding
import id.tugasakhirandi.com.databinding.ItemSkeletonBinding
import id.tugasakhirandi.com.databinding.ItemStatBinding
import org.json.JSONObject

/** Mengisi satu baris kartu kaca (dipakai di dashboard & laporan). */
fun inflateRow(inflater: LayoutInflater, parent: ViewGroup, r: Row, onClick: (() -> Unit)?) {
    val b = ItemRowBinding.inflate(inflater, parent, false)
    b.tvAvatar.text = r.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "•"
    b.tvTitle.text = r.title
    b.tvSub.text = r.sub
    b.tvSub.visibility = if (r.sub.isEmpty()) View.GONE else View.VISIBLE
    b.tvRight.text = r.right
    if (r.rightColor != 0) b.tvRight.setTextColor(r.rightColor)
    if (onClick != null) b.root.setOnClickListener { onClick() } else b.root.isClickable = false
    parent.addView(b.root)
}

fun emptyNote(inflater: LayoutInflater, parent: ViewGroup, text: String) {
    val t = TextView(parent.context)
    t.text = text
    t.textSize = 13.5f
    t.setPadding(Dialogs.dp(parent.context, 24), Dialogs.dp(parent.context, 8), Dialogs.dp(parent.context, 24), Dialogs.dp(parent.context, 8))
    t.setTextColor(ContextCompat.getColor(parent.context, R.color.text_secondary))
    parent.addView(t)
}

class DashboardFragment : Fragment() {

    private var vb: FragmentDashboardBinding? = null
    private var mode = "bulanan"
    private var pulse: ValueAnimator? = null
    private var loaded = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b = FragmentDashboardBinding.inflate(inflater, container, false)
        vb = b
        b.chips.setOnCheckedStateChangeListener { _, ids ->
            mode = when (ids.firstOrNull()) {
                R.id.chipHarian -> "harian"
                R.id.chipTahunan -> "tahunan"
                else -> "bulanan"
            }
            muatGrafik()
        }
        b.btnRetry.setOnClickListener { load() }
        return b.root
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onDestroyView() {
        pulse?.cancel()
        pulse = null
        vb = null
        loaded = false
        super.onDestroyView()
    }

    private fun load() {
        val b = vb ?: return
        b.stateBox.visibility = View.GONE
        if (!loaded) {
            b.scroll.visibility = View.INVISIBLE
            if (b.skeletonBox.childCount == 0) repeat(4) { ItemSkeletonBinding.inflate(layoutInflater, b.skeletonBox, true) }
            b.skeletonBox.visibility = View.VISIBLE
            if (pulse == null) pulse = Anim.pulse(b.skeletonBox)
        }
        api("GET", "/api/dashboard") { r ->
            val v = vb ?: return@api
            pulse?.cancel(); pulse = null
            v.skeletonBox.visibility = View.GONE
            if (!r.ok) {
                if (!loaded) {
                    v.tvState.text = r.error ?: "Gagal memuat"
                    v.stateBox.visibility = View.VISIBLE
                } else toast(r.error ?: "Gagal memuat")
                return@api
            }
            tampil(v, r.obj)
            muatGrafik()
            muatRutinitas()
        }
    }

    private fun muatRutinitas() {
        api("GET", "/api/rutinitas/chart") { r ->
            val v = vb ?: return@api
            if (!r.ok) return@api
            val o = r.obj
            val labels = o.optJSONArray("labels")?.strings() ?: emptyList()
            val hadir = o.optJSONArray("hadir")?.let { arr ->
                (0 until arr.length()).map { arr.optInt(it) }
            } ?: emptyList()
            val ganti = o.optJSONArray("ganti")?.let { arr ->
                (0 until arr.length()).map { arr.optInt(it) }
            } ?: emptyList()
            v.routineChart.setData(labels, hadir, ganti)
        }
    }

    private fun muatGrafik() {
        api("GET", "/api/laporan/chart?mode=$mode") { r ->
            val v = vb ?: return@api
            if (!r.ok) return@api
            val o = r.obj
            v.chart.setData(
                o.optJSONArray("labels")?.strings() ?: emptyList(),
                o.optJSONArray("masuk")?.longs() ?: emptyList(),
                o.optJSONArray("keluar")?.longs() ?: emptyList(),
                o.optJSONArray("saldo")?.longs() ?: emptyList()
            )
        }
    }

    private fun stat(b: FragmentDashboardBinding, parent: LinearLayout, label: String, value: String, key: String) {
        val s = ItemStatBinding.inflate(layoutInflater, parent, false)
        s.tvStatLabel.text = label
        s.tvStatValue.text = value
        s.root.setOnClickListener { main()?.navigate(key) }
        Anim.pressable(s.root)
        parent.addView(s.root)
    }

    private fun pair(b: FragmentDashboardBinding, a: Triple<String, String, String>, c: Triple<String, String, String>) {
        val row = LinearLayout(requireContext())
        row.orientation = LinearLayout.HORIZONTAL
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = Dialogs.dp(requireContext(), 10)
        b.statsBox.addView(row, lp)
        stat(b, row, a.first, a.second, a.third)
        stat(b, row, c.first, c.second, c.third)
    }

    private fun aksi(parent: LinearLayout, text: String, primary: Boolean, onClick: () -> Unit) {
        val ctx = requireContext()
        val btn = MaterialButton(ctx)
        btn.text = text
        if (!primary) {
            btn.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.glass_fill))
            btn.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.glass_stroke))
            btn.strokeWidth = Dialogs.dp(ctx, 1)
            btn.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
        }
        btn.setOnClickListener { onClick() }
        Anim.pressable(btn)
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.marginStart = Dialogs.dp(ctx, 4)
        lp.marginEnd = Dialogs.dp(ctx, 4)
        parent.addView(btn, lp)
    }

    private fun tampil(b: FragmentDashboardBinding, o: JSONObject) {
        val ctx = requireContext()
        val rt = o.optString("role") == "rt"
        val pertama = !loaded
        b.scroll.visibility = View.VISIBLE

        b.tvHello.text = "Halo, ${o.optString("nama")}"
        b.tvSubHello.text = if (rt) "Ringkasan kas dan iuran lingkungan" else "Status iuran dan kas lingkungan Anda"
        Anim.count(b.tvSaldo, o.optLong("saldo"))
        Anim.count(b.tvMasuk, o.optLong("masukBulan"))
        Anim.count(b.tvKeluar, o.optLong("keluarBulan"))

        b.statsBox.removeAllViews()
        b.actionsBox.removeAllViews()
        if (rt) {
            pair(b, Triple("Warga terdaftar", "${o.optInt("totalWarga")}", "warga"), Triple("Keluarga", "${o.optInt("totalKeluarga")}", "keluarga"))
            pair(b, Triple("Iuran belum dibayar", Fmt.rupiah(o.optLong("tunggakan")), "iuran"), Triple("Permohonan menunggu", "${o.optInt("permohonanPending")}", "permohonan"))
            aksi(b.actionsBox, "Catat transaksi", true) { startActivity(Intent(ctx, TransaksiFormActivity::class.java)) }
            aksi(b.actionsBox, "Kelola iuran", false) { main()?.navigate("iuran") }
            main()?.setBadge(o.optInt("permohonanPending") > 0)
        } else {
            pair(b, Triple("Tagihan belum dibayar", "${o.optInt("tagihanBelum")}", "iuran"), Triple("Total tagihan", Fmt.rupiah(o.optLong("tunggakan")), "iuran"))
            pair(b, Triple("Jatuh tempo ≤ 3 hari", "${o.optInt("jatuhTempoDekat")}", "iuran"), Triple("Permohonan saya", "${o.optInt("permohonanPending")} menunggu", "permohonan"))
            aksi(b.actionsBox, "Bayar iuran", true) { main()?.navigate("bayar") }
            aksi(b.actionsBox, "Ajukan permohonan", false) { main()?.navigate("permohonan") }
            main()?.setBadge(o.optInt("tagihanBelum") > 0)
        }

        val g = ContextCompat.getColor(ctx, R.color.green)
        val m = ContextCompat.getColor(ctx, R.color.red)
        b.recentBox.removeAllViews()
        val rec = o.optJSONArray("recent")?.objs() ?: emptyList()
        if (rec.isEmpty()) emptyNote(layoutInflater, b.recentBox, "Belum ada transaksi")
        for (t in rec) {
            val masuk = t.optString("tipe") == "MASUK"
            inflateRow(
                layoutInflater, b.recentBox,
                Row(
                    t.optString("id"), "${t.optString("kategori")}: ${t.optString("keterangan")}", Fmt.tanggal(t.optLong("tanggal")),
                    (if (masuk) "+" else "-") + Fmt.rupiah(t.optLong("jumlah")), if (masuk) g else m
                )
            ) { Dialogs.detailTransaksi(ctx, t.optString("id")) }
        }

        b.infoBox.removeAllViews()
        val info = o.optJSONArray("pengumuman")?.objs() ?: emptyList()
        if (info.isEmpty()) emptyNote(layoutInflater, b.infoBox, "Belum ada pengumuman")
        for (p in info) {
            inflateRow(layoutInflater, b.infoBox, Row(p.optString("id"), p.optString("judul"), p.optString("isi").take(60))) {
                Dialogs.info(ctx, p.optString("judul"), p.optString("isi") + "\n\n" + Fmt.tanggal(p.optLong("tanggal")))
            }
        }

        loaded = true
        if (pertama) Anim.enterChildren(b.content)
    }
}
