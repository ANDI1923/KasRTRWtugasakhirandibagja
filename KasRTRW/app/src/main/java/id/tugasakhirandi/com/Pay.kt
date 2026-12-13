package id.tugasakhirandi.com

import org.json.JSONObject

/** Payment history in offline mode; online VA and QRIS are intentionally unavailable. */
class PembayaranFragment : ListFragment() {
    private var bills: List<JSONObject> = emptyList()
    override val emptyText get() = "Belum ada catatan pembayaran."

    override fun load() {
        showLoading()
        api("GET", "/api/tagihan") { result ->
            if (!result.ok) {
                showError(result.error ?: "Gagal memuat catatan")
                return@api
            }
            bills = result.arr.objs()
            val paid = bills.filter { it.optBoolean("lunas") }.sortedByDescending { it.optLong("tanggalBayar") }
            val unpaid = bills.filterNot { it.optBoolean("lunas") }.sortedBy { it.optLong("jatuhTempo") }
            val rows = mutableListOf<Row>()
            rows.add(Row("offline-info", "Mode offline", "Pembayaran dicatat tunai oleh RT. Data tidak disinkronkan antarperangkat.", header = true))
            if (unpaid.isNotEmpty()) {
                rows.add(Row("unpaid-title", if (isRt) "TAGIHAN BELUM LUNAS" else "TAGIHAN ANDA", header = true))
                unpaid.forEach {
                    val title = if (isRt) "${it.optString("wargaNama")} • ${it.optString("jenisNama")}" else it.optString("jenisNama")
                    rows.add(Row("unpaid:${it.optString("id")}", title,
                        "${Fmt.bulanLabel(it.optString("periode"))} • ${Fmt.rupiah(it.optLong("nominal"))}",
                        "BELUM", merah()))
                }
            }
            if (paid.isNotEmpty()) {
                rows.add(Row("paid-title", "PEMBAYARAN TUNAI TERCATAT", header = true))
                paid.forEach {
                    val title = if (isRt) "${it.optString("wargaNama")} • ${it.optString("jenisNama")}" else it.optString("jenisNama")
                    rows.add(Row("paid:${it.optString("id")}", title,
                        "Dibayar ${Fmt.tanggal(it.optLong("tanggalBayar"))} • ${Fmt.rupiah(it.optLong("nominal"))}",
                        "LUNAS", hijau()))
                }
            }
            showRows(rows)
        }
    }

    override fun onRow(row: Row) {
        if (row.id.startsWith("unpaid:") && !isRt) {
            Dialogs.info(requireContext(), "Pembayaran offline",
                "Bayar langsung secara tunai kepada pengurus RT. Minta pengurus mencatat pelunasan di aplikasi pada perangkatnya.")
        }
    }
}
