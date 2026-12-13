package id.tugasakhirandi.com

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class Resp(val ok: Boolean, val data: Any?, val error: String?, val code: Int = 0) {
    val obj: JSONObject get() = data as? JSONObject ?: JSONObject()
    val arr: JSONArray get() = data as? JSONArray ?: JSONArray()
}

/** Keeps the existing screen API while handling every request in the on-device database. */
object Api {
    lateinit var app: Context
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val stores = mutableMapOf<String, LocalStore>()

    fun call(method: String, path: String, body: JSONObject? = null, cb: (Resp) -> Unit) {
        pool.execute {
            val result = request(method, path, body)
            main.post { cb(result) }
        }
    }

    /** Synchronous local database request; safe for the background worker and API pool. */
    fun request(method: String, path: String, body: JSONObject? = null): Resp {
        val context = app.applicationContext
        val store = synchronized(stores) {
            stores.getOrPut(context.packageName) { LocalStore(context) }
        }
        return store.request(method, path, body)
    }
}
