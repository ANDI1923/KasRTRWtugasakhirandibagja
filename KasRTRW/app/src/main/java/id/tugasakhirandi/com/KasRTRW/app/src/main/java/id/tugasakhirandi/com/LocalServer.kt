package id.tugasakhirandi.com

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Calendar
import java.util.UUID

/**
 * Pengganti server Node.js: semua logika (akun, warga, iuran, kas, laporan) berjalan di dalam HP
 * dan data disimpan di file JSON milik aplikasi. Tidak butuh internet atau server.
 * Bentuk respons sama dengan server lama sehingga tampilan aplikasi tidak perlu diubah.
 */
object LocalServer {
    private const val KODE_RT = "RTRW2026"
    private val KOLEKSI = listOf(
        "users", "warga", "jenis", "tagihan", "transaksi", "pengumuman", "permohonan", "pembayaran"
    )
    private val EMAIL_RE = Regex("^\\S+@\\S+\\.\\S+$")

    private class Fail(val code: Int, msg: String) : Exception(msg)

    private fun fail(code: Int, msg: String): Nothing = throw Fail(code, msg)

    private var db: JSONObject? = null

    // ---------------------------------------------------------------- penyimpanan

    private fun file(ctx: Context) = File(ctx.filesDir, "kas_data.json")

    private fun load(ctx: Context): JSONObject {
        db?.let { return it }
        val d = try {
            JSONObject(file(ctx).readText(Charsets.UTF_8))
        } catch (e: Exception) {
            JSONObject()
        }
        for (k in KOLEKSI) if (!d.has(k)) d.put(k, JSONArray())
        db = d
        return d
    }

    private fun save(ctx: Context) {
        val d = db ?: return
        val f = file(ctx)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(d.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            f.writeText(d.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun list(name: String): List<JSONObject> {
        val a = db!!.getJSONArray(name)
        val out = ArrayList<JSONObject>(a.length())
        for (i in 0 until a.length()) out.add(a.getJSONObject(i))
        return out
    }

    private fun setList(name: String, items: List<JSONObject>) {
        db!!.put(name, arr(items))
    }

    private fun add(name: String, row: JSONObject) {
        db!!.getJSONArray(name).put(row)
    }

    private fun arr(items: List<JSONObject>): JSONArray {
        val a = JSONArray()
        for (x in items) a.put(x)
        return a
    }

    // ---------------------------------------------------------------- helper

    private fun uuid() = UUID.randomUUID().toString()

    private fun str(v: Any?, max: Int = 200): String {
        val s = if (v == null || v == JSONObject.NULL) "" else v.toString()
        return s.trim().take(max)
    }

    private fun num(b: JSONObject, key: String): Long {
        val d = b.optDouble(key, Double.NaN)
        return if (d.isNaN()) 0L else Math.round(d)
    }

    private fun pad(n: Int) = n.toString().padStart(2, '0')

    private fun bulanKey(ms: Long): String {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return c.get(Calendar.YEAR).toString() + "-" + pad(c.get(Calendar.MONTH) + 1)
    }

    private fun tgl(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(y, m, d, h, min, 0)
        return c.timeInMillis
    }

    private fun jatuhTempo(periode: String, hari: Int): Long {
        val p = periode.split("-")
        val y = p[0].toInt()
        val m = p[1].toInt()
        val c = Calendar.getInstance()
        c.clear()
        c.set(y, m - 1, 1)
        val maks = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        return tgl(y, m - 1, minOf(maxOf(hari, 1), maks), 23, 59)
    }

    private fun net(t: JSONObject): Long =
        if (t.optString("tipe") == "MASUK") t.optLong("jumlah") else -t.optLong("jumlah")

    private fun saldoAll(): Long = list("transaksi").sumOf { net(it) }

    private fun byNama(l: List<JSONObject>) = l.sortedBy { it.optString("nama").lowercase() }

    private fun pub(t: JSONObject): JSONObject {
        val r = JSONObject()
        for (k in t.keys()) if (k != "foto") r.put(k, t.get(k))
        r.put("hasFoto", t.optString("foto", "").isNotEmpty())
        return r
    }

    private fun keyOf(w: JSONObject): String {
        val k = w.optString("noKk", "")
        return if (k.isNotEmpty()) k else w.optString("id")
    }

    private fun sha(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun query(q: String): Map<String, String> {
        val m = HashMap<String, String>()
        if (q.isEmpty()) return m
        for (part in q.split("&")) {
            val i = part.indexOf('=')
            if (i <= 0) continue
            m[URLDecoder.decode(part.substring(0, i), "UTF-8")] =
                URLDecoder.decode(part.substring(i + 1), "UTF-8")
        }
        return m
    }

    // ---------------------------------------------------------------- akun & hak akses

    private fun authUser(token: String): JSONObject {
        if (!token.startsWith("local:")) fail(401, "Sesi berakhir, silakan login ulang")
        val id = token.removePrefix("local:")
        return list("users").firstOrNull { it.optString("id") == id }
            ?: fail(401, "Sesi tidak valid, silakan login ulang")
    }

    private fun needRt(u: JSONObject) {
        if (u.optString("role") != "rt") fail(403, "Hanya RT yang boleh melakukan ini")
    }

    private fun isRt(u: JSONObject) = u.optString("role") == "rt"

    private fun myWarga(u: JSONObject): JSONObject? {
        val em = u.optString("email")
        if (em.isEmpty()) return null
        return list("warga").firstOrNull { it.optString("email") == em }
    }

    private fun myKey(u: JSONObject): String {
        val w = myWarga(u) ?: return ""
        return keyOf(w)
    }

    private fun sessionOf(u: JSONObject): JSONObject {
        val user = JSONObject()
            .put("id", u.optString("id"))
            .put("nama", u.optString("nama"))
            .put("email", u.optString("email"))
            .put("role", u.optString("role"))
        return JSONObject().put("token", "local:" + u.optString("id")).put("user", user)
    }

    // ---------------------------------------------------------------- keluarga

    private class Grup(val key: String, val list: List<JSONObject>, val kepala: JSONObject, val email: String)

    private fun groups(): List<Grup> {
        val m = LinkedHashMap<String, MutableList<JSONObject>>()
        for (w in list("warga")) m.getOrPut(keyOf(w)) { ArrayList() }.add(w)
        val out = ArrayList<Grup>()
        for ((key, l) in m) {
            val kepala = l.firstOrNull { it.optString("hubungan").contains("kepala", true) } ?: l[0]
            val akun = l.firstOrNull {
                it.optString("hubungan").contains("kepala", true) && it.optString("email").isNotEmpty()
            } ?: l.firstOrNull { it.optString("email").isNotEmpty() }
            out.add(Grup(key, l, kepala, akun?.optString("email") ?: ""))
        }
        return out
    }

    // ---------------------------------------------------------------- tagihan

    private fun lunasi(t: JSONObject, metode: String, oleh: String) {
        if (t.optBoolean("lunas")) return
        val now = System.currentTimeMillis()
        t.put("lunas", true).put("tanggalBayar", now).put("metode", metode)
        val tid = "iuran_" + t.optString("id")
        setList("transaksi", list("transaksi").filter { it.optString("id") != tid })
        add(
            "transaksi",
            JSONObject()
                .put("id", tid).put("tipe", "MASUK").put("jumlah", t.optLong("nominal"))
                .put("kategori", "Iuran " + t.optString("jenisNama"))
                .put("keterangan", t.optString("wargaNama") + " - " + t.optString("periode"))
                .put("tanggal", now).put("bulan", bulanKey(now)).put("foto", "")
                .put("tagihanId", t.optString("id")).put("dibuatOleh", oleh).put("metode", metode)
        )
    }

    private fun tagihanScope(u: JSONObject): List<JSONObject> {
        if (isRt(u)) return list("tagihan")
        val k = myKey(u)
        return if (k.isEmpty()) emptyList() else list("tagihan").filter { it.optString("keluargaKey") == k }
    }

    // ---------------------------------------------------------------- laporan

    private class Bucket(val label: String, val s: Long, val e: Long)

    private fun buckets(mode: String): List<Bucket> {
        val now = Calendar.getInstance()
        val y = now.get(Calendar.YEAR)
        val mo = now.get(Calendar.MONTH)
        val d = now.get(Calendar.DAY_OF_MONTH)
        val out = ArrayList<Bucket>()
        val nm = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        if (mode == "harian") {
            for (i in 13 downTo 0) {
                val s = tgl(y, mo, d - i)
                val e = tgl(y, mo, d - i + 1)
                val c = Calendar.getInstance()
                c.timeInMillis = s
                out.add(Bucket(pad(c.get(Calendar.DAY_OF_MONTH)) + "/" + pad(c.get(Calendar.MONTH) + 1), s, e))
            }
        } else if (mode == "tahunan") {
            for (i in 4 downTo 0) {
                val yy = y - i
                out.add(Bucket(yy.toString(), tgl(yy, 0, 1), tgl(yy + 1, 0, 1)))
            }
        } else {
            for (m in 0..11) out.add(Bucket(nm[m], tgl(y, m, 1), tgl(y, m + 1, 1)))
        }
        return out
    }

    // ---------------------------------------------------------------- pintu masuk

    @Synchronized
    fun handle(ctx: Context, method: String, rawPath: String, body: JSONObject?, token: String): Resp {
        return try {
            load(ctx)
            val qi = rawPath.indexOf('?')
            val path = if (qi >= 0) rawPath.substring(0, qi) else rawPath
            val q = query(if (qi >= 0) rawPath.substring(qi + 1) else "")
            val seg = path.removePrefix("/api").trim('/').split("/").filter { it.isNotEmpty() }
            val data = route(method.uppercase(), seg, q, body ?: JSONObject(), token)
            save(ctx)
            Resp(true, data, null, 200)
        } catch (f: Fail) {
            Resp(false, null, f.message ?: "Terjadi kesalahan", f.code)
        } catch (e: Exception) {
            Resp(false, null, "Terjadi kesalahan: " + (e.message ?: e.javaClass.simpleName), 500)
        }
    }

    private fun route(m: String, seg: List<String>, q: Map<String, String>, b: JSONObject, token: String): Any? {
        val a = seg.getOrElse(0) { "" }
        val id = seg.getOrElse(1) { "" }
        val sub = seg.getOrElse(2) { "" }
        val n = seg.size

        if (a == "ping" && m == "GET") {
            return JSONObject().put("name", "KasRTRW").put("paymentConfigured", false)
        }
        if (a == "auth" && m == "POST" && id == "register") return register(b)
        if (a == "auth" && m == "POST" && id == "login") return login(b)

        val u = authUser(token)

        return when (a) {
            "me" -> JSONObject()
                .put("id", u.optString("id")).put("nama", u.optString("nama"))
                .put("email", u.optString("email")).put("role", u.optString("role"))
                .put("warga", myWarga(u) ?: JSONObject.NULL)

            "warga" -> when {
                n == 1 && m == "GET" -> { needRt(u); arr(byNama(list("warga"))) }
                n == 1 && m == "POST" -> {
                    needRt(u)
                    val w = wargaFrom(b)
                    validWarga(w)
                    w.put("id", uuid())
                    add("warga", w)
                    w
                }
                n == 2 && m == "PUT" -> {
                    needRt(u)
                    val old = list("warga").firstOrNull { it.optString("id") == id }
                        ?: fail(404, "Warga tidak ditemukan")
                    val w = wargaFrom(b)
                    validWarga(w)
                    for (k in w.keys()) old.put(k, w.get(k))
                    old
                }
                n == 2 && m == "DELETE" -> {
                    needRt(u)
                    setList("warga", list("warga").filter { it.optString("id") != id })
                    true
                }
                else -> fail(404, "Endpoint tidak ditemukan")
            }

            "keluarga" -> {
                var g = groups()
                if (!isRt(u)) {
                    val k = myKey(u)
                    g = g.filter { it.key == k }
                }
                val rows = g.map { x ->
                    val anggota = JSONArray()
                    for (w in x.list) {
                        anggota.put(
                            JSONObject().put("id", w.optString("id")).put("nama", w.optString("nama"))
                                .put("hubungan", w.optString("hubungan"))
                        )
                    }
                    JSONObject()
                        .put("key", x.key).put("noKk", x.kepala.optString("noKk"))
                        .put("kepala", x.kepala.optString("nama")).put("alamat", x.kepala.optString("alamat"))
                        .put("anggota", anggota)
                }
                arr(rows.sortedBy { it.optString("kepala") })
            }

            "jenis" -> when {
                n == 1 && m == "GET" -> arr(byNama(list("jenis")))
                n == 1 && m == "POST" -> {
                    needRt(u)
                    val j = jenisFrom(b)
                    validJenis(j)
                    j.put("id", uuid())
                    add("jenis", j)
                    j
                }
                n == 2 && m == "PUT" -> {
                    needRt(u)
                    val old = list("jenis").firstOrNull { it.optString("id") == id }
                        ?: fail(404, "Jenis iuran tidak ditemukan")
                    val j = jenisFrom(b)
                    validJenis(j)
                    for (k in j.keys()) old.put(k, j.get(k))
                    old
                }
                n == 2 && m == "DELETE" -> {
                    needRt(u)
                    setList("jenis", list("jenis").filter { it.optString("id") != id })
                    true
                }
                else -> fail(404, "Endpoint tidak ditemukan")
            }

            "tagihan" -> when {
                n == 1 && m == "GET" -> {
                    val p = str(q["periode"], 7)
                    arr(tagihanScope(u).filter { p.isEmpty() || it.optString("periode") == p })
                }
                n == 2 && id == "belum" && m == "GET" ->
                    arr(tagihanScope(u).filter { !it.optBoolean("lunas") }.sortedBy { it.optLong("jatuhTempo") })
                n == 2 && id == "generate" && m == "POST" -> {
                    needRt(u)
                    generate(str(b.opt("periode"), 7))
                }
                n == 3 && sub == "bayar" && m == "POST" -> {
                    needRt(u)
                    val t = list("tagihan").firstOrNull { it.optString("id") == id }
                        ?: fail(404, "Tagihan tidak ditemukan")
                    lunasi(t, "Tunai", u.optString("nama"))
                    t
                }
                n == 3 && sub == "batal" && m == "POST" -> {
                    needRt(u)
                    val t = list("tagihan").firstOrNull { it.optString("id") == id }
                        ?: fail(404, "Tagihan tidak ditemukan")
                    t.put("lunas", false).put("tanggalBayar", 0).put("metode", "")
                    setList("transaksi", list("transaksi").filter { it.optString("tagihanId") != id })
                    t
                }
                else -> fail(404, "Endpoint tidak ditemukan")
            }

            "transaksi" -> when {
                n == 1 && m == "GET" -> {
                    val tipe = str(q["tipe"], 6)
                    arr(
                        list("transaksi").filter { tipe.isEmpty() || it.optString("tipe") == tipe }
                            .sortedByDescending { it.optLong("tanggal") }.map { pub(it) }
                    )
                }
                n == 2 && m == "GET" ->
                    list("transaksi").firstOrNull { it.optString("id") == id }
                        ?: fail(404, "Transaksi tidak ditemukan")
                n == 1 && m == "POST" -> {
                    needRt(u)
                    tambahTransaksi(b, u)
                }
                n == 2 && m == "DELETE" -> {
                    needRt(u)
                    val t = list("transaksi").firstOrNull { it.optString("id") == id }
                        ?: fail(404, "Transaksi tidak ditemukan")
                    if (t.optString("tagihanId").isNotEmpty()) {
                        fail(400, "Pemasukan dari iuran dibatalkan lewat menu Iuran Warga")
                    }
                    setList("transaksi", list("transaksi").filter { it.optString("id") != id })
                    true
                }
                else -> fail(404, "Endpoint tidak ditemukan")
            }

            "laporan" -> when {
                id == "bulanan" && m == "GET" -> laporanBulanan(q)
                id == "chart" && m == "GET" -> laporanChart(q)
                else -> fail(404, "Endpoint tidak ditemukan")
            }

            "pengumuman" -> when {
                n == 1 && m == "GET" -> arr(list("pengumuman").sortedByDescending { it.optLong("tanggal") })
                n == 1 && m == "POST" -> {
                    needRt(u)
                    if (str(b.opt("judul"), 100).isEmpty() || str(b.opt("isi"), 1000).isEmpty()) {
                        fail(400, "Judul dan isi wajib diisi")
                    }
                    val row = JSONObject().put("id", uuid()).put("judul", str(b.opt("judul"), 100))
                        .put("isi", str(b.opt("isi"), 1000)).put("tanggal", System.currentTimeMillis())
                        .put("oleh", u.optString("nama"))
                    add("pengumuman", row)
                    row
                }
                n == 2 && m == "DELETE" -> {
                    needRt(u)
                    setList("pengumuman", list("pengumuman").filter { it.optString("id") != id })
                    true
                }
                else -> fail(404, "Endpoint tidak ditemukan")
            }

            "permohonan" -> when {
                n == 1 && m == "GET" -> {
                    var l = list("permohonan")
                    if (!isRt(u)) l = l.filter { it.optString("wargaEmail") == u.optString("email") }
                    arr(l.sortedByDescending { it.optLong("tanggal") })
                }
                n == 1 && m == "POST" -> {
                    if (isRt(u)) fail(403, "Permohonan diajukan oleh warga")
                    if (str(b.opt("jenis"), 60).isEmpty() || str(b.opt("isi"), 1000).isEmpty()) {
                        fail(400, "Jenis dan isi permohonan wajib diisi")
                    }
                    val row = JSONObject().put("id", uuid()).put("wargaNama", u.optString("nama"))
                        .put("wargaEmail", u.optString("email")).put("jenis", str(b.opt("jenis"), 60))
                        .put("isi", str(b.opt("isi"), 1000)).put("status", "menunggu")
                        .put("tanggal", System.currentTimeMillis())
                    add("permohonan", row)
                    row
                }
                n == 3 && sub == "status" && m == "POST" -> {
                    needRt(u)
                    val p = list("permohonan").firstOrNull { it.optString("id") == id }
                        ?: fail(404, "Permohonan tidak ditemukan")
                    val st = b.optString("status")
                    if (st != "disetujui" && st != "ditolak") fail(400, "Status tidak valid")
                    p.put("status", st)
                    p
                }
                else -> fail(404, "Endpoint tidak ditemukan")
            }

            "dashboard" -> dashboard(u)

            "pembayaran" -> when {
                n == 1 && m == "GET" -> JSONArray()
                n == 1 && m == "POST" ->
                    fail(501, "Pembayaran online (VA/QRIS) tidak tersedia di versi offline. Catat pembayaran tunai lewat RT.")
                else -> fail(404, "Pembayaran tidak ditemukan")
            }

            else -> fail(404, "Endpoint tidak ditemukan")
        }
    }

    // ---------------------------------------------------------------- aksi

    private fun register(b: JSONObject): JSONObject {
        val em = str(b.opt("email"), 100).lowercase()
        val role = b.optString("role")
        if (str(b.opt("nama"), 100).length < 2) fail(400, "Nama wajib diisi")
        if (!EMAIL_RE.matches(em)) fail(400, "Email tidak valid")
        if (b.optString("password").length < 6) fail(400, "Password minimal 6 karakter")
        if (role != "rt" && role != "warga") fail(400, "Peran tidak valid")
        if (role == "rt" && b.optString("kode") != KODE_RT) fail(403, "Kode RT salah")
        if (list("users").any { it.optString("email") == em }) fail(409, "Email sudah terdaftar")
        val salt = uuid()
        val u = JSONObject().put("id", uuid()).put("nama", str(b.opt("nama"), 100)).put("email", em)
            .put("role", role).put("salt", salt).put("passHash", sha(salt + b.optString("password")))
            .put("createdAt", System.currentTimeMillis())
        add("users", u)
        return sessionOf(u)
    }

    private fun login(b: JSONObject): JSONObject {
        val em = str(b.opt("email"), 100).lowercase()
        val u = list("users").firstOrNull { it.optString("email") == em }
        if (u == null || sha(u.optString("salt") + b.optString("password")) != u.optString("passHash")) {
            fail(401, "Email atau password salah")
        }
        return sessionOf(u)
    }

    private fun wargaFrom(b: JSONObject): JSONObject {
        val h = str(b.opt("hubungan"), 30)
        return JSONObject()
            .put("nama", str(b.opt("nama"), 100)).put("noKk", str(b.opt("noKk"), 30))
            .put("hubungan", if (h.isEmpty()) "Anggota" else h)
            .put("alamat", str(b.opt("alamat"), 200)).put("noHp", str(b.opt("noHp"), 30))
            .put("email", str(b.opt("email"), 100).lowercase())
    }

    private fun validWarga(w: JSONObject) {
        if (w.optString("nama").isEmpty()) fail(400, "Nama wajib diisi")
        val em = w.optString("email")
        if (em.isNotEmpty() && !EMAIL_RE.matches(em)) fail(400, "Email tidak valid")
    }

    private fun jenisFrom(b: JSONObject): JSONObject =
        JSONObject().put("nama", str(b.opt("nama"), 60)).put("nominal", num(b, "nominal"))
            .put("jatuhTempo", num(b, "jatuhTempo"))

    private fun validJenis(j: JSONObject) {
        if (j.optString("nama").isEmpty()) fail(400, "Nama iuran wajib diisi")
        if (j.optLong("nominal") <= 0) fail(400, "Nominal harus lebih dari 0")
        val t = j.optLong("jatuhTempo")
        if (t < 1 || t > 28) fail(400, "Tanggal jatuh tempo harus 1 sampai 28")
    }

    private fun generate(periode: String): JSONObject {
        if (!Regex("^\\d{4}-\\d{2}$").matches(periode)) fail(400, "Periode tidak valid")
        val g = groups()
        val jenis = list("jenis")
        if (g.isEmpty() || jenis.isEmpty()) fail(400, "Isi dulu Data Warga dan Jenis Iuran")
        val ada = HashSet<String>()
        for (t in list("tagihan")) ada.add(t.optString("id"))
        var n = 0
        for (f in g) {
            for (j in jenis) {
                val id = periode + "_" + f.key + "_" + j.optString("id")
                if (ada.contains(id)) continue
                add(
                    "tagihan",
                    JSONObject()
                        .put("id", id).put("keluargaKey", f.key).put("wargaNama", f.kepala.optString("nama"))
                        .put("wargaEmail", f.email).put("jenisId", j.optString("id"))
                        .put("jenisNama", j.optString("nama")).put("nominal", j.optLong("nominal"))
                        .put("periode", periode)
                        .put("jatuhTempo", jatuhTempo(periode, j.optInt("jatuhTempo")))
                        .put("lunas", false).put("tanggalBayar", 0)
                )
                n++
            }
        }
        return JSONObject().put("dibuat", n)
    }

    private fun tambahTransaksi(b: JSONObject, u: JSONObject): JSONObject {
        val jumlah = num(b, "jumlah")
        val tipe = b.optString("tipe")
        if (tipe != "MASUK" && tipe != "KELUAR") fail(400, "Jenis transaksi tidak valid")
        if (jumlah <= 0) fail(400, "Jumlah harus lebih dari 0")
        if (str(b.opt("kategori"), 60).isEmpty()) fail(400, "Kategori wajib diisi")
        var tanggal = b.optLong("tanggal", 0L)
        if (tanggal <= 0L) tanggal = System.currentTimeMillis()
        val foto = b.optString("foto", "")
        if (foto.length > 1500000) fail(413, "Foto terlalu besar")
        val row = JSONObject()
            .put("id", uuid()).put("tipe", tipe).put("jumlah", jumlah)
            .put("kategori", str(b.opt("kategori"), 60)).put("keterangan", str(b.opt("keterangan"), 200))
            .put("tanggal", tanggal).put("bulan", bulanKey(tanggal)).put("foto", foto)
            .put("tagihanId", "").put("dibuatOleh", u.optString("nama"))
        add("transaksi", row)
        return pub(row)
    }

    private fun laporanBulanan(q: Map<String, String>): JSONObject {
        val p = str(q["periode"], 7)
        val periode = if (Regex("^\\d{4}-\\d{2}$").matches(p)) p else bulanKey(System.currentTimeMillis())
        val all = list("transaksi")
        val saldoAwal = all.filter { it.optString("bulan") < periode }.sumOf { net(it) }
        val items = all.filter { it.optString("bulan") == periode }.sortedBy { it.optLong("tanggal") }
        val masuk = items.filter { it.optString("tipe") == "MASUK" }.sumOf { it.optLong("jumlah") }
        val keluar = items.filter { it.optString("tipe") == "KELUAR" }.sumOf { it.optLong("jumlah") }
        return JSONObject().put("periode", periode).put("saldoAwal", saldoAwal).put("masuk", masuk)
            .put("keluar", keluar).put("saldoAkhir", saldoAwal + masuk - keluar)
            .put("items", arr(items.map { pub(it) }))
    }

    private fun laporanChart(q: Map<String, String>): JSONObject {
        val req = q["mode"] ?: ""
        val mode = if (req == "harian" || req == "tahunan") req else "bulanan"
        val bs = buckets(mode)
        val all = list("transaksi")
        var run = all.filter { it.optLong("tanggal") < bs[0].s }.sumOf { net(it) }
        val labels = JSONArray()
        val masuk = JSONArray()
        val keluar = JSONArray()
        val saldo = JSONArray()
        for (bk in bs) {
            var mm = 0L
            var kk = 0L
            for (t in all) {
                val tg = t.optLong("tanggal")
                if (tg >= bk.s && tg < bk.e) {
                    if (t.optString("tipe") == "MASUK") mm += t.optLong("jumlah") else kk += t.optLong("jumlah")
                }
            }
            run += mm - kk
            labels.put(bk.label)
            masuk.put(mm)
            keluar.put(kk)
            saldo.put(run)
        }
        return JSONObject().put("mode", mode).put("labels", labels).put("masuk", masuk)
            .put("keluar", keluar).put("saldo", saldo)
    }

    private fun dashboard(u: JSONObject): JSONObject {
        val now = System.currentTimeMillis()
        val bln = bulanKey(now)
        val all = list("transaksi")
        val bulanIni = all.filter { it.optString("bulan") == bln }
        val masukBulan = bulanIni.filter { it.optString("tipe") == "MASUK" }.sumOf { it.optLong("jumlah") }
        val keluarBulan = bulanIni.filter { it.optString("tipe") == "KELUAR" }.sumOf { it.optLong("jumlah") }
        val recent = all.sortedByDescending { it.optLong("tanggal") }.take(5).map { pub(it) }
        val pengumuman = list("pengumuman").sortedByDescending { it.optLong("tanggal") }.take(3)
        val r = JSONObject()
            .put("role", u.optString("role")).put("nama", u.optString("nama")).put("saldo", saldoAll())
            .put("masukBulan", masukBulan).put("keluarBulan", keluarBulan)
            .put("recent", arr(recent)).put("pengumuman", arr(pengumuman))
        if (isRt(u)) {
            val belum = list("tagihan").filter { !it.optBoolean("lunas") }
            r.put("totalWarga", list("warga").size).put("totalKeluarga", groups().size)
                .put("tunggakan", belum.sumOf { it.optLong("nominal") }).put("tagihanBelum", belum.size)
                .put("permohonanPending", list("permohonan").count { it.optString("status") == "menunggu" })
        } else {
            val belum = tagihanScope(u).filter { !it.optBoolean("lunas") }
            r.put("profil", myWarga(u) ?: JSONObject.NULL)
                .put("tagihanBelum", belum.size).put("tunggakan", belum.sumOf { it.optLong("nominal") })
                .put("jatuhTempoDekat", belum.count { it.optLong("jatuhTempo") <= now + 3 * 86400000L })
                .put(
                    "permohonanPending",
                    list("permohonan").count {
                        it.optString("wargaEmail") == u.optString("email") && it.optString("status") == "menunggu"
                    }
                )
        }
        return r
    }
}
