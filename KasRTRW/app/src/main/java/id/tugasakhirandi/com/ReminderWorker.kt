package id.tugasakhirandi.com

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Mengecek tagihan lokal warga dan menampilkan notifikasi jika segera jatuh tempo. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val c = applicationContext
        if (!Session.loggedIn(c)) return Result.success()
        Api.app = c
        if (Session.isRt(c)) {
            val r = Api.request("GET", "/api/bukti-pembayaran")
            if (!r.ok) return Result.success()
            val pending = r.arr.objs().filter { it.optString("status") == "menunggu" }
            if (pending.isNotEmpty()) {
                tampilkan(
                    "Ada ${pending.size} bukti pembayaran menunggu pemeriksaan.",
                    pending.take(4).joinToString("\n") { "${it.optString("wargaNama")} • ${it.optString("jenisNama")}" },
                    "bukti"
                )
            }
        } else {
            val r = Api.request("GET", "/api/tagihan/belum")
            if (!r.ok) return Result.success()
            val batas = System.currentTimeMillis() + 3L * 24 * 3600 * 1000
            val list = r.arr.objs().filter { it.optLong("jatuhTempo") <= batas }
            if (list.isNotEmpty()) {
                tampilkan(
                    "Ada ${list.size} iuran yang perlu dibayar.",
                    list.take(5).joinToString("\n") {
                        val jt = it.optLong("jatuhTempo")
                        val ket = if (jt < System.currentTimeMillis()) "terlambat" else "jatuh tempo ${Fmt.tanggal(jt)}"
                        "${it.optString("jenisNama")} ${Fmt.bulanLabel(it.optString("periode"))}: ${Fmt.rupiah(it.optLong("nominal"))} ($ket)"
                    },
                    "iuran"
                )
            }
        }
        return Result.success()
    }

    private fun tampilkan(ringkas: String, detail: String, layar: String) {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Aktivitas Kas RT/RW", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val pi = PendingIntent.getActivity(
            ctx, layar.hashCode(), Intent(ctx, MainActivity::class.java).putExtra("screen", layar),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (layar == "bukti") "Bukti pembayaran baru" else "Pengingat Iuran RT/RW")
            .setContentText(ringkas)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(1001, n)
    }

    companion object {
        private const val CHANNEL = "pengingat_iuran"
    }
}
