package id.tugasakhirandi.com

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject

/** Mengecek tagihan warga dan menampilkan notifikasi jika jatuh tempo <= 3 hari atau sudah terlambat. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val c = applicationContext
        if (!Session.loggedIn(c) || Session.isRt(c)) return Result.success()
        Api.app = c
        val r = Api.request("GET", "/api/tagihan/belum")
        if (!r.ok) return Result.success()
        val batas = System.currentTimeMillis() + 3L * 24 * 3600 * 1000
        val list = r.arr.objs().filter { it.optLong("jatuhTempo") <= batas }
        if (list.isNotEmpty()) tampilkan(list)
        return Result.success()
    }

    private fun tampilkan(list: List<JSONObject>) {
        val ctx = applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Pengingat Iuran", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val now = System.currentTimeMillis()
        val baris = list.take(5).joinToString("\n") {
            val jt = it.optLong("jatuhTempo")
            val ket = if (jt < now) "terlambat" else "jatuh tempo ${Fmt.tanggal(jt)}"
            "${it.optString("jenisNama")} ${Fmt.bulanLabel(it.optString("periode"))}: ${Fmt.rupiah(it.optLong("nominal"))} ($ket)"
        }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Pengingat Iuran RT/RW")
            .setContentText("Ada ${list.size} iuran yang perlu dibayar")
            .setStyle(NotificationCompat.BigTextStyle().bigText(baris))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(1001, n)
    }

    companion object {
        private const val CHANNEL = "pengingat_iuran"
    }
}
