package id.tugasakhirandi.com

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Fmt {
    private val loc: Locale = Locale.forLanguageTag("id-ID")

    fun rupiah(n: Long): String {
        val s = String.format(loc, "%,d", Math.abs(n))
        return if (n < 0) "-Rp $s" else "Rp $s"
    }

    fun tanggal(ms: Long): String = SimpleDateFormat("dd MMM yyyy", loc).format(Date(ms))

    fun bulanKey(ms: Long): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(ms))

    private fun parseBulan(key: String): Date =
        SimpleDateFormat("yyyy-MM", Locale.US).parse(key) ?: Date()

    fun bulanLabel(key: String): String =
        SimpleDateFormat("MMMM yyyy", loc).format(parseBulan(key))

    fun geser(key: String, delta: Int): String {
        val c = Calendar.getInstance()
        c.time = parseBulan(key)
        c.add(Calendar.MONTH, delta)
        return bulanKey(c.timeInMillis)
    }

    /** Tanggal terpilih jam 12 siang agar aman dari pergeseran zona waktu. */
    fun tengahHari(year: Int, month: Int, day: Int): Long {
        val c = Calendar.getInstance()
        c.set(year, month, day, 12, 0, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }
}

object Session {
    val DEFAULT_SERVER: String get() = BuildConfig.SERVER_URL

    private fun p(c: Context) = c.applicationContext.getSharedPreferences("kas_session", Context.MODE_PRIVATE)
    private fun s(c: Context) = c.applicationContext.getSharedPreferences("kas_settings", Context.MODE_PRIVATE)

    fun save(c: Context, token: String, nama: String, email: String, role: String) {
        p(c).edit().putString("token", token).putString("nama", nama)
            .putString("email", email.lowercase()).putString("role", role).apply()
    }

    fun token(c: Context): String = p(c).getString("token", "") ?: ""
    fun role(c: Context): String = p(c).getString("role", "") ?: ""
    fun nama(c: Context): String = p(c).getString("nama", "") ?: ""
    fun email(c: Context): String = p(c).getString("email", "") ?: ""
    fun isRt(c: Context): Boolean = role(c) == "rt"
    fun loggedIn(c: Context): Boolean = token(c).isNotEmpty() && role(c).isNotEmpty()
    fun clear(c: Context) {
        p(c).edit().clear().apply()
    }

    fun server(c: Context): String = s(c).getString("server", DEFAULT_SERVER) ?: DEFAULT_SERVER
    fun setServer(c: Context, v: String) {
        s(c).edit().putString("server", v.trim().trimEnd('/')).apply()
    }

    fun theme(c: Context): Int = s(c).getInt("theme", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    fun setTheme(c: Context, mode: Int) {
        s(c).edit().putInt("theme", mode).apply()
    }
}

/** Transaksi untuk laporan/PDF. */
data class Tx(
    val id: String, val tipe: String, val jumlah: Long, val kategori: String,
    val keterangan: String, val tanggal: Long, val hasFoto: Boolean, val dibuatOleh: String
) {
    companion object {
        fun from(o: JSONObject) = Tx(
            o.optString("id"), o.optString("tipe"), o.optLong("jumlah"), o.optString("kategori"),
            o.optString("keterangan"), o.optLong("tanggal"), o.optBoolean("hasFoto"), o.optString("dibuatOleh")
        )
    }
}

fun JSONArray.objs(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONArray.longs(): List<Long> = (0 until length()).map { optLong(it) }
fun JSONArray.strings(): List<String> = (0 until length()).map { optString(it) }
fun jsonOf(vararg pairs: Pair<String, Any?>): JSONObject {
    val o = JSONObject()
    for ((k, v) in pairs) o.put(k, v)
    return o
}
