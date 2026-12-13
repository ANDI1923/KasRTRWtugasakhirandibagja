package id.tugasakhirandi.com

import android.content.ContentValues
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore

object PdfExporter {

    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val KIRI = 40f
    private const val KANAN = 555f

    private class Pager(val doc: PdfDocument) {
        var no = 0
        lateinit var page: PdfDocument.Page
        lateinit var canvas: Canvas
        var y = 0f

        fun next() {
            if (no > 0) doc.finishPage(page)
            no++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, no).create())
            canvas = page.canvas
            y = 50f
        }

        fun finish() {
            doc.finishPage(page)
        }
    }

    /** Membuat PDF dan menyimpannya ke folder Download. Mengembalikan Uri file, atau null jika gagal. */
    fun create(ctx: Context, key: String, saldoAwal: Long, list: List<Tx>, pembuat: String): Uri? {
        val doc = PdfDocument()
        try {
            val normal = Paint().apply { color = Color.BLACK; textSize = 10f; isAntiAlias = true }
            val bold = Paint(normal).apply { typeface = Typeface.DEFAULT_BOLD }
            val judul = Paint(bold).apply { textSize = 16f }
            val kanan = Paint(normal).apply { textAlign = Paint.Align.RIGHT }
            val kananBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT }
            val garis = Paint().apply { color = Color.GRAY; strokeWidth = 0.8f }

            val masuk = list.filter { it.tipe == "MASUK" }.sumOf { it.jumlah }
            val keluar = list.filter { it.tipe == "KELUAR" }.sumOf { it.jumlah }

            val p = Pager(doc)
            p.next()
            p.canvas.drawText("LAPORAN KAS RT/RW", KIRI, p.y, judul); p.y += 20f
            p.canvas.drawText("Periode: ${Fmt.bulanLabel(key)}", KIRI, p.y, normal); p.y += 14f
            p.canvas.drawText("Saldo awal      : ${Fmt.rupiah(saldoAwal)}", KIRI, p.y, normal); p.y += 14f
            p.canvas.drawText("Total pemasukan : ${Fmt.rupiah(masuk)}", KIRI, p.y, normal); p.y += 14f
            p.canvas.drawText("Total pengeluaran: ${Fmt.rupiah(keluar)}", KIRI, p.y, normal); p.y += 14f
            p.canvas.drawText("Saldo akhir     : ${Fmt.rupiah(saldoAwal + masuk - keluar)}", KIRI, p.y, bold); p.y += 22f

            fun header() {
                p.canvas.drawText("Tanggal", KIRI, p.y, bold)
                p.canvas.drawText("Uraian", 110f, p.y, bold)
                p.canvas.drawText("Masuk", 440f, p.y, kananBold)
                p.canvas.drawText("Keluar", KANAN, p.y, kananBold)
                p.y += 5f
                p.canvas.drawLine(KIRI, p.y, KANAN, p.y, garis)
                p.y += 14f
            }
            header()

            if (list.isEmpty()) {
                p.canvas.drawText("Tidak ada transaksi pada bulan ini.", KIRI, p.y, normal)
                p.y += 16f
            }

            for (t in list) {
                if (p.y > 780f) {
                    p.next()
                    header()
                }
                var uraian = "${t.kategori}: ${t.keterangan}"
                val n = normal.breakText(uraian, true, 215f, null)
                if (n < uraian.length) uraian = uraian.take(maxOf(n - 1, 0)) + "…"
                p.canvas.drawText(Fmt.tanggal(t.tanggal), KIRI, p.y, normal)
                p.canvas.drawText(uraian, 110f, p.y, normal)
                if (t.tipe == "MASUK") {
                    p.canvas.drawText(Fmt.rupiah(t.jumlah), 440f, p.y, kanan)
                } else {
                    p.canvas.drawText(Fmt.rupiah(t.jumlah), KANAN, p.y, kanan)
                }
                p.y += 15f
            }

            if (p.y > 740f) p.next()
            p.y += 2f
            p.canvas.drawLine(KIRI, p.y, KANAN, p.y, garis)
            p.y += 14f
            p.canvas.drawText("TOTAL", 110f, p.y, bold)
            p.canvas.drawText(Fmt.rupiah(masuk), 440f, p.y, kananBold)
            p.canvas.drawText(Fmt.rupiah(keluar), KANAN, p.y, kananBold)
            p.y += 30f
            p.canvas.drawText("Dicetak ${Fmt.tanggal(System.currentTimeMillis())} oleh $pembuat", KIRI, p.y, normal)
            p.finish()

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "Laporan_Kas_$key.pdf")
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            val out = ctx.contentResolver.openOutputStream(uri) ?: return null
            out.use { doc.writeTo(it) }
            return uri
        } finally {
            doc.close()
        }
    }
}
