package id.tugasakhirandi.com

import android.content.Intent
import org.json.JSONObject

/** Payment history and proof-submission entry point for offline mode. */
class PembayaranFragment : ListFragment() {
    private var bills: List<JSONObject> = emptyList()
    private var proofsByBill: Map<String, JSONObject> = emptyMap()
    override val emptyText get() = "Belum ada catatan pembayaran."

    override fun load() {
        showLoading()
        api("GET", "/api/tagihan") { result ->
            if (!result.ok) {
                showError(result.error ?: "Gagal memuat catatan")
                return@api
            }
            bills = result.arr.objs()
            if (isRt) {
                proofsByBill = emptyMap()
                tampilkanTagihan()
                return@api
            }
            api("GET", "/api/bukti-pembayaran") proof@{ proofResult ->
                if (!proofResult.ok) {
                    showError(proofResult.error ?: "Gagal memuat status bukti pembayaran")
                    return@proof
                }
                proofsByBill = proofResult.arr.objs()
                    .groupBy { it.optString("tagihanId") }
                    .mapValues { (_, items) -> items.maxByOrNull { it.optLong("tanggal") }!! }
                bills.forEach { bill ->
                    bill.put("buktiStatus", proofsByBill[bill.optString("id")]?.optString("status").orEmpty())
                }
                tampilkanTagihan()
            }
        }
    }

    override fun onRow(row: Row) {
        val bill = bills.firstOrNull { it.optString("id") == row.id } ?: return
        val proof = proofsByBill[row.id]
        if (proof?.optString("status") == "menunggu") {
            Dialogs.info(requireContext(), "Bukti sedang diperiksa",
                "Bukti pembayaran untuk tagihan ini sudah dikirim dan masih menunggu pemeriksaan Ketua RT di perangkat ini.")
            return
        }
        startActivity(
            Intent(requireContext(), BuktiPembayaranActivity::class.java)
                .putExtra("tagihanId", row.id)
                .putExtra("jenisNama", bill.optString("jenisNama"))
                .putExtra("periode", bill.optString("periode"))
                .putExtra("nominal", bill.optLong("nominal"))
        )
    }

    private fun tampilkanTagihan() {
        val paid = bills.filter { it.optBoolean("lunas") }.sortedByDescending { it.optLong("tanggalBayar") }
        val unpaid = bills.filterNot { it.optBoolean("lunas") }.sortedBy { it.optLong("jatuhTempo") }
        val rows = mutableListOf<Row>()
        rows.add(Row(
            "offline-info",
            "Mode lokal",
            "Bukti dan data hanya tersedia di perangkat ini; Ketua RT perlu memeriksanya di perangkat yang sama.",
            header = true
        ))
        if (unpaid.isNotEmpty()) {
            rows.add(Row("unpaid-title", if (isRt) "TAGIHAN BELUM LUNAS" else "TAGIHAN ANDA", header = true))
            unpaid.forEach { bill ->
                val proofStatus = bill.optString("buktiStatus")
                val badge = when (proofStatus) {
                    "menunggu" -> "MENUNGGU"
                    "ditolak" -> "KIRIM ULANG"
                    else -> "KIRIM BUKTI"
                }
                val color = when (proofStatus) {
                    "menunggu" -> kuning()
                    "ditolak" -> merah()
                    else -> hijau()
                }
                val sub = "${Fmt.bulanLabel(bill.optString("periode"))} • ${Fmt.rupiah(bill.optLong("nominal"))}"
                rows.add(Row(bill.optString("id"), bill.optString("jenisNama"), sub, badge, color))
            }
        }
        if (paid.isNotEmpty()) {
            rows.add(Row("paid-title", "PEMBAYARAN TERCATAT", header = true))
            paid.forEach { bill ->
                val title = if (isRt) "${bill.optString("wargaNama")} • ${bill.optString("jenisNama")}" else bill.optString("jenisNama")
                rows.add(Row(
                    "paid:${bill.optString("id")}",
                    title,
                    "Dibayar ${Fmt.tanggal(bill.optLong("tanggalBayar"))} • ${Fmt.rupiah(bill.optLong("nominal"))}",
                    "LUNAS",
                    hijau()
                ))
            }
        }
        showRows(rows)
    }
}
