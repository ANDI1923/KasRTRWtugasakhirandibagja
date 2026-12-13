package id.tugasakhirandi.com

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import id.tugasakhirandi.com.databinding.FragmentLaporanBinding

class LaporanFragment : Fragment() {

    private var vb: FragmentLaporanBinding? = null
    private var mode = "bulanan"
    private var periode = Fmt.bulanKey(System.currentTimeMillis())
    private var saldoAwal = 0L
    private var items: List<Tx> = emptyList()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b = FragmentLaporanBinding.inflate(inflater, container, false)
        vb = b
        b.chips.setOnCheckedStateChangeListener { _, ids ->
            mode = when (ids.firstOrNull()) {
                R.id.chipHarian -> "harian"
                R.id.chipTahunan -> "tahunan"
                else -> "bulanan"
            }
            muatGrafik()
        }
        b.btnPrev.setOnClickListener { periode = Fmt.geser(periode, -1); muatBulan() }
        b.btnNext.setOnClickListener { periode = Fmt.geser(periode, 1); muatBulan() }
        Anim.pressable(b.btnPrev)
        Anim.pressable(b.btnNext)
        Anim.pressable(b.btnPdf)
        b.btnPdf.setOnClickListener { unduhPdf() }
        Anim.enterChildren(b.content)
        return b.root
    }

    override fun onResume() {
        super.onResume()
        muatGrafik()
        muatBulan()
    }

    override fun onDestroyView() {
        vb = null
        super.onDestroyView()
    }

    private fun muatGrafik() {
        api("GET", "/api/laporan/chart?mode=$mode") { r ->
            val v = vb ?: return@api
            if (!r.ok) { toast(r.error ?: "Gagal memuat grafik"); return@api }
            val o = r.obj
            v.chart.setData(
                o.optJSONArray("labels")?.strings() ?: emptyList(),
                o.optJSONArray("masuk")?.longs() ?: emptyList(),
                o.optJSONArray("keluar")?.longs() ?: emptyList(),
                o.optJSONArray("saldo")?.longs() ?: emptyList()
            )
        }
    }

    private fun muatBulan() {
        val b = vb ?: return
        b.tvBulan.text = Fmt.bulanLabel(periode)
        val per = periode
        api("GET", "/api/laporan/bulanan?periode=$per") { r ->
            val v = vb ?: return@api
            if (!r.ok) { toast(r.error ?: "Gagal memuat laporan"); return@api }
            if (per != periode) return@api
            val o = r.obj
            saldoAwal = o.optLong("saldoAwal")
            items = (o.optJSONArray("items")?.objs() ?: emptyList()).map { Tx.from(it) }
            v.tvAwal.text = "Saldo awal: " + Fmt.rupiah(saldoAwal)
            v.tvMasuk.text = "Total pemasukan: " + Fmt.rupiah(o.optLong("masuk"))
            v.tvKeluar.text = "Total pengeluaran: " + Fmt.rupiah(o.optLong("keluar"))
            Anim.count(v.tvAkhir, o.optLong("saldoAkhir")) { "Saldo akhir: " + Fmt.rupiah(it) }
            v.itemsBox.removeAllViews()
            val g = ContextCompat.getColor(requireContext(), R.color.green)
            val m = ContextCompat.getColor(requireContext(), R.color.red)
            for (t in items) {
                val masuk = t.tipe == "MASUK"
                inflateRow(
                    layoutInflater, v.itemsBox,
                    Row(t.id, "${t.kategori}: ${t.keterangan}", Fmt.tanggal(t.tanggal), (if (masuk) "+" else "-") + Fmt.rupiah(t.jumlah), if (masuk) g else m)
                ) { Dialogs.detailTransaksi(requireContext(), t.id) }
            }
            v.tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun unduhPdf() {
        val ctx = requireContext()
        try {
            val uri = PdfExporter.create(ctx, periode, saldoAwal, items, Session.nama(ctx))
            if (uri == null) { toast("Gagal membuat PDF"); return }
            toast("PDF disimpan di folder Download")
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/pdf")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            } catch (e: ActivityNotFoundException) {
                toast("PDF tersimpan di folder Download (tidak ada aplikasi pembuka PDF).")
            }
        } catch (e: Exception) {
            toast("Gagal membuat PDF: ${e.message}")
        }
    }
}
