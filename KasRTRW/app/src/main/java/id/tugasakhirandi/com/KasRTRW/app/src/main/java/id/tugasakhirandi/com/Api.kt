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

    /** Semua permintaan dijawab oleh LocalServer di dalam HP (tanpa internet). Jangan dipanggil dari thread utama. */
    fun request(method: String, path: String, body: JSONObject? = null): Resp {
        val tok = Session.token(app)
        val r = LocalServer.handle(app, method, path, body, tok)
        if (r.code == 401 && tok.isNotEmpty()) {
            main.post { onExpired?.invoke() }
        }
        return r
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
