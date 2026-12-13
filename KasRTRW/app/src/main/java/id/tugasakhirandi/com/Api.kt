package id.tugasakhirandi.com

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class Resp(val ok: Boolean, val data: Any?, val error: String?, val code: Int = 0) {
    val obj: JSONObject get() = data as? JSONObject ?: JSONObject()
    val arr: JSONArray get() = data as? JSONArray ?: JSONArray()
}

/** Klien HTTP ke backend Node.js. Semua respons server berbentuk {ok, data | error}. */
object Api {
    lateinit var app: Context
    var onExpired: (() -> Unit)? = null

    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    fun call(method: String, path: String, body: JSONObject? = null, cb: (Resp) -> Unit) {
        pool.execute {
            val r = request(method, path, body)
            main.post { cb(r) }
        }
    }

    /** Sinkron: jangan dipanggil dari thread utama. */
    fun request(method: String, path: String, body: JSONObject? = null): Resp {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(Session.server(app).trimEnd('/') + path)
            conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = method
            conn.connectTimeout = 8000
            conn.readTimeout = 25000
            conn.setRequestProperty("Accept", "application/json")
            val tok = Session.token(app)
            if (tok.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $tok")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val j = try { JSONObject(text) } catch (e: Exception) { null }
                ?: return Resp(false, null, "Respons server tidak valid (HTTP $code)", code)
            if (code == 401 && tok.isNotEmpty()) {
                main.post { onExpired?.invoke() }
            }
            return if (j.optBoolean("ok")) Resp(true, j.opt("data"), null, code)
            else Resp(false, null, j.optString("error", "Terjadi kesalahan"), code)
        } catch (e: Exception) {
            return Resp(
                false, null,
                "Tidak dapat terhubung ke server. Pastikan server Node.js berjalan (start.bat) dan HP tercolok USB.", 0
            )
        } finally {
            conn?.disconnect()
        }
    }

    /** Unduh gambar (untuk QRIS dari penyedia pembayaran). */
    fun downloadBitmap(url: String, cb: (android.graphics.Bitmap?) -> Unit) {
        pool.execute {
            val bmp = try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 15000
                c.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                null
            }
            main.post { cb(bmp) }
        }
    }
}
