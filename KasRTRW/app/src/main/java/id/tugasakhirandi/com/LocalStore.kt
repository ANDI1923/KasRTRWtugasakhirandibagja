package id.tugasakhirandi.com

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Local-only data store. Data belongs to this installation and is never synchronized. */
class LocalStore(context: Context) : SQLiteOpenHelper(context, "kas_rtrw_local.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY, payload TEXT NOT NULL)")
        listOf("warga", "jenis", "tagihan", "transaksi", "pengumuman", "permohonan", "pendaftaran", "komunitas", "rutinitas", "absensi").forEach {
            db.execSQL("CREATE TABLE $it (id TEXT PRIMARY KEY, payload TEXT NOT NULL)")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        listOf("pendaftaran", "komunitas", "rutinitas", "absensi").forEach {
            db.execSQL("CREATE TABLE IF NOT EXISTS $it (id TEXT PRIMARY KEY, payload TEXT NOT NULL)")
        }
    }

    @Synchronized
    fun request(method: String, rawPath: String, body: JSONObject?): Resp {
        return try {
            route(method.uppercase(Locale.US), rawPath, body ?: JSONObject())
        } catch (e: IllegalArgumentException) {
            fail(e.message ?: "Data tidak valid")
        } catch (e: Exception) {
            fail("Tidak dapat menyimpan data di perangkat: ${e.message ?: "kesalahan lokal"}")
        }
    }

    private fun route(method: String, rawPath: String, body: JSONObject): Resp {
        val split = rawPath.split("?", limit = 2)
        val path = split[0].trimEnd('/').ifEmpty { "/" }
        val query = split.getOrNull(1).orEmpty().split("&").filter { it.isNotEmpty() }
            .associate {
                val pair = it.split("=", limit = 2)
                decode(pair[0]) to decode(pair.getOrElse(1) { "" })
            }
        val me = currentUser()

        if (path == "/api/ping" && method == "GET") {
            return ok(jsonOf("name" to "KasRTRW", "paymentConfigured" to false))
        }
        if (path == "/api/auth/register" && method == "POST") return register(body)
        if (path == "/api/auth/login" && method == "POST") return login(body)
        if (path == "/api/auth/reset" && method == "POST") return resetPassword(body)
        if (me == null) return fail("Silakan masuk terlebih dahulu", 401)

        if (path == "/api/me" && method == "GET") {
            val warga = rows("warga").firstOrNull { it.optString("email") == me.optString("email") }
            val result = JSONObject(me.toString())
            result.put("warga", warga ?: JSONObject.NULL)
            return ok(result)
        }
        if (path == "/api/warga" || path.startsWith("/api/warga/")) return warga(method, body, path, me)
        if (path == "/api/keluarga" && method == "GET") return ok(families(me))
        if (path == "/api/jenis") return jenis(method, body, path, me)
        if (path.startsWith("/api/jenis/")) return jenis(method, body, path, me)
        if (path == "/api/tagihan") {
            val list = scopedBills(me).filter { query["periode"].isNullOrEmpty() || it.optString("periode") == query["periode"] }
            return ok(array(list))
        }
        if (path == "/api/tagihan/belum" && method == "GET") {
            return ok(array(scopedBills(me).filter { !it.optBoolean("lunas") }.sortedBy { it.optLong("jatuhTempo") }))
        }
        if (path == "/api/tagihan/generate" && method == "POST") return generateBills(body, me)
        if (path.startsWith("/api/tagihan/")) return billAction(path, method, me)
        if (path == "/api/transaksi") return transactions(method, body, query, me)
        if (path.startsWith("/api/transaksi/")) return transactionDetail(path, method, me)
        if (path == "/api/laporan/bulanan" && method == "GET") return monthlyReport(query["periode"])
        if (path == "/api/laporan/chart" && method == "GET") return chart(query["mode"])
        if (path == "/api/pengumuman") return announcements(method, body, path, me)
        if (path.startsWith("/api/pengumuman/")) return announcements(method, body, path, me)
        if (path == "/api/permohonan") return requests(method, body, path, me)
        if (path.startsWith("/api/permohonan/")) return requests(method, body, path, me)
        if (path == "/api/rutinitas/chart" && method == "GET") return routineChart(me)
        if (path == "/api/pendaftaran" || path.startsWith("/api/pendaftaran/")) return registrations(method, body, path, me)
        if (path == "/api/komunitas" || path.startsWith("/api/komunitas/")) return community(method, body, path, me)
        if (path == "/api/rutinitas" || path.startsWith("/api/rutinitas/")) return routines(method, body, path, me)
        if (path.startsWith("/api/rutinitas/")) return routines(method, body, path, me)
        if (path.startsWith("/api/absensi")) return attendance(method, body, path, me)
        if (path == "/api/dashboard" && method == "GET") return dashboard(me)
        if (path == "/api/pembayaran" && method == "GET") return ok(JSONArray())
        if (path.startsWith("/api/pembayaran/")) return paymentProof(method, body, path, me)
        return fail("Fitur tidak tersedia", 404)
    }

    private fun register(body: JSONObject): Resp {
        val email = body.optString("email").trim().lowercase(Locale.US)
        val name = body.optString("nama").trim()
        val role = body.optString("role")
        val password = body.optString("password")
        if (name.length < 2) return fail("Nama wajib diisi")
        if (!email.matches(Regex("^\\S+@\\S+\\.\\S+$"))) return fail("Email tidak valid")
        if (password.length < 6) return fail("Password minimal 6 karakter")
        if (role !in listOf("rt", "warga")) return fail("Peran tidak valid")
        if (role == "rt" && body.optString("kode") != "RTRW2026") return fail("Kode RT salah")
        if (rows("users").any { it.optString("email") == email }) return fail("Email sudah terdaftar", 409)

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val user = jsonOf(
            "id" to UUID.randomUUID().toString(), "nama" to name, "email" to email,
            "role" to role, "salt" to hex(salt),
            "passHash" to passwordHash(password, salt),
            "status" to if (role == "warga") "menunggu" else "aktif"
        )
        put("users", user)
        if (role == "warga") {
            val registration = jsonOf(
                "id" to UUID.randomUUID().toString(), "userId" to user.optString("id"),
                "nama" to name, "email" to email, "nik" to body.optString("nik").trim(),
                "noKk" to body.optString("noKk").trim(), "alamat" to body.optString("alamat").trim(),
                "noHp" to body.optString("noHp").trim(), "status" to "menunggu",
                "tanggal" to System.currentTimeMillis()
            )
            put("pendaftaran", registration)
            return ok(jsonOf("pending" to true, "user" to jsonOf(
                "id" to user.optString("id"), "nama" to name, "email" to email, "role" to role
            ), "pesan" to "Pendaftaran dikirim dan menunggu persetujuan RT"))
        }
        return sessionResponse(user)
    }

    private fun login(body: JSONObject): Resp {
        val email = body.optString("email").trim().lowercase(Locale.US)
        val user = rows("users").firstOrNull { it.optString("email") == email } ?: return fail("Email atau password salah", 401)
        if (user.optString("status") == "menunggu") return fail("Akun masih menunggu persetujuan RT", 403)
        val salt = hexBytes(user.optString("salt")) ?: return fail("Data akun rusak")
        if (passwordHash(body.optString("password"), salt) != user.optString("passHash")) {
            return fail("Email atau password salah", 401)
        }
        return sessionResponse(user)
    }

    private fun resetPassword(body: JSONObject): Resp {
        val email = body.optString("email").trim().lowercase(Locale.US)
        val password = body.optString("password")
        if (!email.matches(Regex("^\\S+@\\S+\\.\\S+$"))) return fail("Email tidak valid")
        if (password.length < 6) return fail("Password minimal 6 karakter")
        val user = rows("users").firstOrNull { it.optString("email") == email } ?: return fail("Email tidak terdaftar", 404)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        user.put("salt", hex(salt))
        user.put("passHash", passwordHash(password, salt))
        put("users", user)
        return ok(jsonOf("pesan" to "Password berhasil diperbarui"))
    }

    private fun registrations(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        if (!isRt(me) && method != "GET") return fail("Hanya RT yang boleh memproses pendaftaran", 403)
        if (method == "GET") {
            val list = rows("pendaftaran").sortedByDescending { it.optLong("tanggal") }
            return ok(array(if (isRt(me)) list else list.filter { it.optString("email") == me.optString("email") }))
        }
        val id = idFromPath(path, "/api/pendaftaran/")
        val item = get("pendaftaran", id) ?: return fail("Pendaftaran tidak ditemukan", 404)
        val status = body.optString("status")
        if (status !in listOf("disetujui", "ditolak")) return fail("Status tidak valid")
        item.put("status", status)
        put("pendaftaran", item)
        val user = rows("users").firstOrNull { it.optString("id") == item.optString("userId") }
        if (status == "disetujui" && user != null) {
            user.put("status", "aktif")
            put("users", user)
            val existing = rows("warga").firstOrNull { it.optString("email") == item.optString("email") }
            val warga = existing ?: jsonOf(
                "id" to UUID.randomUUID().toString(), "nama" to item.optString("nama"),
                "email" to item.optString("email"), "nik" to item.optString("nik"),
                "noKk" to item.optString("noKk"), "hubungan" to "Anggota",
                "alamat" to item.optString("alamat"), "noHp" to item.optString("noHp")
            )
            if (existing != null) {
                warga.put("nik", item.optString("nik")); warga.put("noKk", item.optString("noKk"))
                warga.put("alamat", item.optString("alamat")); warga.put("noHp", item.optString("noHp"))
            }
            put("warga", warga)
        } else if (status == "ditolak" && user != null) {
            user.put("status", "ditolak")
            put("users", user)
        }
        return ok(item)
    }

    private fun community(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        if (method == "GET") return ok(array(rows("komunitas").sortedByDescending { it.optLong("tanggal") }))
        if (method != "POST") return fail("Metode tidak tersedia", 405)
        val text = body.optString("pesan").trim()
        if (text.isEmpty()) return fail("Pesan wajib diisi")
        val item = jsonOf(
            "id" to UUID.randomUUID().toString(), "pesan" to text,
            "nama" to me.optString("nama"), "email" to me.optString("email"),
            "role" to me.optString("role"), "tanggal" to System.currentTimeMillis()
        )
        put("komunitas", item)
        return ok(item)
    }

    private fun routines(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        if (method == "GET") return ok(array(rows("rutinitas").sortedWith(compareBy({ it.optString("hari") }, { it.optString("jam") }))))
        if (method == "POST") {
            if (!isRt(me)) return fail("Hanya RT yang boleh membuat jadwal", 403)
            val nama = body.optString("nama").trim()
            val hari = body.optString("hari").trim()
            val jam = body.optString("jam").trim()
            if (nama.isEmpty() || hari.isEmpty()) return fail("Nama kegiatan dan hari wajib diisi")
            val item = jsonOf(
                "id" to UUID.randomUUID().toString(), "nama" to nama, "jenis" to body.optString("jenis", "Rutinitas"),
                "hari" to hari, "jam" to jam, "lokasi" to body.optString("lokasi").trim(),
                "tanggal" to System.currentTimeMillis()
            )
            put("rutinitas", item)
            return ok(item)
        }
        if (method == "DELETE") {
            if (!isRt(me)) return fail("Hanya RT yang boleh menghapus jadwal", 403)
            val id = idFromPath(path, "/api/rutinitas/")
            delete("rutinitas", id)
            return ok(JSONObject.NULL)
        }
        return fail("Metode tidak tersedia", 405)
    }

    private fun attendance(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        if (method == "GET") {
            val list = rows("absensi").filter { isRt(me) || it.optString("email") == me.optString("email") }
                .sortedByDescending { it.optLong("tanggal") }
            return ok(array(list))
        }
        if (method != "POST") return fail("Metode tidak tersedia", 405)
        val rutinitasId = body.optString("rutinitasId")
        val jenis = body.optString("jenis")
        if (rutinitasId.isEmpty()) return fail("Jadwal wajib dipilih")
        if (jenis !in listOf("hadir", "ganti")) return fail("Jenis absensi tidak valid")
        val item = jsonOf(
            "id" to UUID.randomUUID().toString(), "rutinitasId" to rutinitasId,
            "nama" to me.optString("nama"), "email" to me.optString("email"),
            "jenis" to jenis, "hariGanti" to body.optString("hariGanti").trim(),
            "keterangan" to body.optString("keterangan").trim(), "status" to "menunggu",
            "tanggal" to System.currentTimeMillis()
        )
        put("absensi", item)
        return ok(item)
    }

    private fun routineChart(me: JSONObject): Resp {
        val rutinitas = rows("rutinitas")
        val absensi = rows("absensi")
        val labels = JSONArray(rutinitas.map { it.optString("nama") })
        val hadir = JSONArray(rutinitas.map { r ->
            absensi.count { it.optString("rutinitasId") == r.optString("id") && it.optString("jenis") == "hadir" }
        })
        val ganti = JSONArray(rutinitas.map { r ->
            absensi.count { it.optString("rutinitasId") == r.optString("id") && it.optString("jenis") == "ganti" }
        })
        return ok(jsonOf("labels" to labels, "hadir" to hadir, "ganti" to ganti, "jumlahKegiatan" to rutinitas.size))
    }

    private fun paymentProof(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        if (method != "POST") return fail("Metode tidak tersedia", 405)
        val id = path.removePrefix("/api/pembayaran/").substringBefore('/')
        val bill = get("tagihan", id) ?: return fail("Tagihan tidak ditemukan", 404)
        val foto = body.optString("foto")
        if (foto.isEmpty()) return fail("Foto bukti transfer wajib dilampirkan")
        val wargaEmail = bill.optString("wargaEmail")
        if (!isRt(me) && wargaEmail != me.optString("email")) return fail("Bukti hanya dapat diunggah untuk tagihan sendiri", 403)
        bill.put("buktiFoto", foto)
        bill.put("buktiTanggal", System.currentTimeMillis())
        bill.put("buktiStatus", "menunggu_verifikasi")
        put("tagihan", bill)
        val item = jsonOf(
            "id" to UUID.randomUUID().toString(), "tagihanId" to id,
            "wargaNama" to bill.optString("wargaNama"), "wargaEmail" to wargaEmail,
            "nominal" to bill.optLong("nominal"), "foto" to foto,
            "status" to "menunggu_verifikasi", "tanggal" to System.currentTimeMillis()
        )
        put("permohonan", jsonOf(
            "id" to item.optString("id"), "wargaNama" to item.optString("nama"),
            "wargaEmail" to item.optString("wargaEmail"), "jenis" to "Bukti transfer",
            "isi" to "Tagihan ${bill.optString("jenisNama")} • ${Fmt.rupiah(bill.optLong("nominal"))}",
            "status" to "menunggu", "tanggal" to item.optLong("tanggal"),
            "foto" to item.optString("foto")
        ))
        return ok(item)
    }

    private fun sessionResponse(user: JSONObject): Resp {
        val publicUser = jsonOf(
            "id" to user.optString("id"), "nama" to user.optString("nama"),
            "email" to user.optString("email"), "role" to user.optString("role")
        )
        return ok(jsonOf("token" to "local:${UUID.randomUUID()}", "user" to publicUser))
    }

    private fun passwordHash(password: String, salt: ByteArray): String {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec).encoded.let(::hex)
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun hexBytes(value: String): ByteArray? {
        if (value.length % 2 != 0) return null
        return runCatching { ByteArray(value.length / 2) { i -> value.substring(i * 2, i * 2 + 2).toInt(16).toByte() } }.getOrNull()
    }

    private fun warga(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        return when (method) {
            "GET" -> if (isRt(me)) ok(array(rows("warga").sortedBy { it.optString("nama").lowercase(Locale.US) }))
                else fail("Hanya RT yang boleh melihat data warga", 403)
            "POST", "PUT" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh melakukan ini", 403)
                val id = if (method == "POST") UUID.randomUUID().toString() else idFromPath(path, "/api/warga/")
                val w = jsonOf(
                    "id" to id, "nama" to body.optString("nama").trim(),
                    "nik" to body.optString("nik").trim(),
                    "noKk" to body.optString("noKk").trim(),
                    "hubungan" to body.optString("hubungan").trim().ifEmpty { "Anggota" },
                    "alamat" to body.optString("alamat").trim(), "noHp" to body.optString("noHp").trim(),
                    "email" to body.optString("email").trim().lowercase(Locale.US)
                )
                if (w.optString("nama").isEmpty()) return fail("Nama wajib diisi")
                if (w.optString("email").isNotEmpty() && !w.optString("email").matches(Regex("^\\S+@\\S+\\.\\S+$"))) return fail("Email tidak valid")
                if (method == "PUT" && get("warga", id) == null) return fail("Warga tidak ditemukan", 404)
                put("warga", w)
                ok(w)
            }
            "DELETE" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh melakukan ini", 403)
                val id = idFromPath(path, "/api/warga/")
                delete("warga", id)
                ok(JSONObject.NULL)
            }
            else -> fail("Metode tidak tersedia", 405)
        }
    }

    private fun jenis(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        return when (method) {
            "GET" -> ok(array(rows("jenis").sortedBy { it.optString("nama").lowercase(Locale.US) }))
            "POST", "PUT" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh melakukan ini", 403)
                val id = if (method == "POST") UUID.randomUUID().toString() else idFromPath(path, "/api/jenis/")
                val j = jsonOf(
                    "id" to id, "nama" to body.optString("nama").trim(),
                    "nominal" to body.optLong("nominal"),
                    "jatuhTempo" to body.optInt("jatuhTempo")
                )
                if (j.optString("nama").isEmpty()) return fail("Nama iuran wajib diisi")
                if (j.optLong("nominal") <= 0) return fail("Nominal harus lebih dari 0")
                if (j.optInt("jatuhTempo") !in 1..28) return fail("Tanggal jatuh tempo harus 1 sampai 28")
                if (method == "PUT" && get("jenis", id) == null) return fail("Jenis iuran tidak ditemukan", 404)
                put("jenis", j)
                ok(j)
            }
            "DELETE" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh melakukan ini", 403)
                delete("jenis", idFromPath(path, "/api/jenis/"))
                ok(JSONObject.NULL)
            }
            else -> fail("Metode tidak tersedia", 405)
        }
    }

    private fun families(me: JSONObject): JSONArray {
        val warga = rows("warga")
        val groups = warga.groupBy { it.optString("noKk").ifEmpty { it.optString("id") } }
            .filter { isRt(me) || it.value.any { w -> w.optString("email") == me.optString("email") } }
            .toSortedMap()
        return JSONArray().apply {
            groups.forEach { (key, members) ->
                val head = members.firstOrNull { it.optString("hubungan").contains("kepala", true) } ?: members.first()
                val result = jsonOf(
                    "key" to key, "noKk" to head.optString("noKk"), "kepala" to head.optString("nama"),
                    "alamat" to head.optString("alamat"),
                    "anggota" to JSONArray().apply {
                        members.forEach { put(jsonOf("id" to it.optString("id"), "nama" to it.optString("nama"), "hubungan" to it.optString("hubungan"))) }
                    }
                )
                put(result)
            }
        }
    }

    private fun generateBills(body: JSONObject, me: JSONObject): Resp {
        if (!isRt(me)) return fail("Hanya RT yang boleh melakukan ini", 403)
        val period = body.optString("periode")
        if (!period.matches(Regex("\\d{4}-\\d{2}"))) return fail("Periode tidak valid")
        val families = rows("warga").groupBy { it.optString("noKk").ifEmpty { it.optString("id") } }
        val types = rows("jenis")
        if (families.isEmpty() || types.isEmpty()) return fail("Isi dulu Data Warga dan Jenis Iuran")
        val existing = rows("tagihan").map { it.optString("id") }.toMutableSet()
        var created = 0
        families.forEach { (key, members) ->
            val head = members.firstOrNull { it.optString("hubungan").contains("kepala", true) } ?: members.first()
            val linkedUser = members.firstOrNull { it.optString("hubungan").contains("kepala", true) && it.optString("email").isNotEmpty() }
                ?: members.firstOrNull { it.optString("email").isNotEmpty() }
            types.forEach { type ->
                val rawId = "$period:$key:${type.optString("id")}"
                val id = UUID.nameUUIDFromBytes(rawId.toByteArray(Charsets.UTF_8)).toString()
                if (existing.add(id)) {
                    val due = dueDate(period, type.optInt("jatuhTempo"))
                    put("tagihan", jsonOf(
                        "id" to id, "keluargaKey" to key, "wargaNama" to head.optString("nama"),
                        "wargaEmail" to (linkedUser?.optString("email") ?: ""),
                        "jenisId" to type.optString("id"), "jenisNama" to type.optString("nama"),
                        "nominal" to type.optLong("nominal"), "periode" to period, "jatuhTempo" to due,
                        "lunas" to false, "tanggalBayar" to 0L
                    ))
                    created++
                }
            }
        }
        return ok(jsonOf("dibuat" to created))
    }

    private fun billAction(path: String, method: String, me: JSONObject): Resp {
        if (method != "POST") return fail("Metode tidak tersedia", 405)
        if (!isRt(me)) return fail("Hanya RT yang boleh mencatat pembayaran tunai", 403)
        val id = path.removePrefix("/api/tagihan/").substringBefore('/')
        val bill = get("tagihan", id) ?: return fail("Tagihan tidak ditemukan", 404)
        when {
            path.endsWith("/bayar") -> {
                if (!bill.optBoolean("lunas")) {
                    val now = System.currentTimeMillis()
                    bill.put("lunas", true).put("tanggalBayar", now).put("metode", "Tunai")
                    put("tagihan", bill)
                    val transactionId = "iuran_$id"
                    put("transaksi", jsonOf(
                        "id" to transactionId, "tipe" to "MASUK", "jumlah" to bill.optLong("nominal"),
                        "kategori" to "Iuran ${bill.optString("jenisNama")}",
                        "keterangan" to "${bill.optString("wargaNama")} - ${bill.optString("periode")}",
                        "tanggal" to now, "bulan" to monthKey(now), "foto" to "", "hasFoto" to false,
                        "tagihanId" to id, "dibuatOleh" to me.optString("nama"), "metode" to "Tunai"
                    ))
                }
            }
            path.endsWith("/batal") -> {
                bill.put("lunas", false).put("tanggalBayar", 0).put("metode", "")
                put("tagihan", bill)
                delete("transaksi", "iuran_$id")
            }
            else -> return fail("Fitur tidak tersedia", 404)
        }
        return ok(bill)
    }

    private fun scopedBills(me: JSONObject): List<JSONObject> {
        if (isRt(me)) return rows("tagihan")
        val own = rows("warga").firstOrNull { it.optString("email") == me.optString("email") } ?: return emptyList()
        val family = own.optString("noKk").ifEmpty { own.optString("id") }
        return rows("tagihan").filter { it.optString("keluargaKey") == family }
    }

    private fun transactions(method: String, body: JSONObject, query: Map<String, String>, me: JSONObject): Resp {
        return when (method) {
            "GET" -> {
                val list = rows("transaksi").filter { query["tipe"].isNullOrEmpty() || it.optString("tipe") == query["tipe"] }
                    .sortedByDescending { it.optLong("tanggal") }.map { publicTransaction(it) }
                ok(array(list))
            }
            "POST" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh melakukan ini", 403)
                val tipe = body.optString("tipe")
                val amount = body.optLong("jumlah")
                val category = body.optString("kategori").trim()
                val description = body.optString("keterangan").trim()
                if (tipe !in listOf("MASUK", "KELUAR")) return fail("Jenis transaksi tidak valid")
                if (amount <= 0) return fail("Jumlah harus lebih dari 0")
                if (category.isEmpty()) return fail("Kategori wajib diisi")
                if (description.isEmpty()) return fail("Keterangan wajib diisi")
                val date = body.optLong("tanggal").takeIf { it > 0 } ?: System.currentTimeMillis()
                val row = JSONObject(body.toString()).put("id", UUID.randomUUID().toString())
                    .put("bulan", monthKey(date)).put("tanggal", date).put("foto", body.optString("foto"))
                    .put("tagihanId", "").put("dibuatOleh", me.optString("nama"))
                    .put("hasFoto", body.optString("foto").isNotEmpty())
                put("transaksi", row)
                ok(publicTransaction(row))
            }
            else -> fail("Metode tidak tersedia", 405)
        }
    }

    private fun transactionDetail(path: String, method: String, me: JSONObject): Resp {
        val id = idFromPath(path, "/api/transaksi/")
        val item = get("transaksi", id) ?: return fail("Transaksi tidak ditemukan", 404)
        return when (method) {
            "GET" -> ok(item)
            "DELETE" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh melakukan ini", 403)
                if (item.optString("tagihanId").isNotEmpty()) return fail("Pemasukan dari iuran dibatalkan lewat menu Iuran Warga")
                delete("transaksi", id)
                ok(JSONObject.NULL)
            }
            else -> fail("Metode tidak tersedia", 405)
        }
    }

    private fun publicTransaction(item: JSONObject): JSONObject = JSONObject(item.toString())
        .put("hasFoto", item.optBoolean("hasFoto") || item.optString("foto").isNotEmpty())
        .also { it.remove("foto") }

    private fun monthlyReport(requestedPeriod: String?): Resp {
        val period = requestedPeriod?.takeIf { it.matches(Regex("\\d{4}-\\d{2}")) } ?: monthKey(System.currentTimeMillis())
        val all = rows("transaksi")
        val prior = all.filter { it.optString("bulan") < period }
        val items = all.filter { it.optString("bulan") == period }.sortedBy { it.optLong("tanggal") }
        val opening = prior.sumOf(::net)
        val incoming = items.filter { it.optString("tipe") == "MASUK" }.sumOf { it.optLong("jumlah") }
        val outgoing = items.filter { it.optString("tipe") == "KELUAR" }.sumOf { it.optLong("jumlah") }
        return ok(jsonOf(
            "periode" to period, "saldoAwal" to opening, "masuk" to incoming,
            "keluar" to outgoing, "saldoAkhir" to (opening + incoming - outgoing),
            "items" to array(items.map(::publicTransaction))
        ))
    }

    private fun chart(requestedMode: String?): Resp {
        val mode = requestedMode?.takeIf { it in listOf("harian", "bulanan", "tahunan") } ?: "bulanan"
        val now = Calendar.getInstance()
        val buckets = mutableListOf<Triple<String, Long, Long>>()
        when (mode) {
            "harian" -> for (i in 13 downTo 0) {
                val start = now.clone() as Calendar
                start.add(Calendar.DAY_OF_YEAR, -i)
                start.set(Calendar.HOUR_OF_DAY, 0); start.set(Calendar.MINUTE, 0); start.set(Calendar.SECOND, 0); start.set(Calendar.MILLISECOND, 0)
                val end = start.clone() as Calendar
                end.add(Calendar.DAY_OF_YEAR, 1)
                buckets.add(Triple(
                    "${start.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')}/${(start.get(Calendar.MONTH) + 1).toString().padStart(2, '0')}",
                    start.timeInMillis, end.timeInMillis
                ))
            }
            "tahunan" -> for (i in 4 downTo 0) {
                val year = now.get(Calendar.YEAR) - i
                val start = Calendar.getInstance().apply { set(year, 0, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
                val end = start.clone() as Calendar
                end.add(Calendar.YEAR, 1)
                buckets.add(Triple(year.toString(), start.timeInMillis, end.timeInMillis))
            }
            else -> for (month in 0..11) {
                val start = Calendar.getInstance().apply { set(now.get(Calendar.YEAR), month, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
                val end = start.clone() as Calendar
                end.add(Calendar.MONTH, 1)
                val labels = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
                buckets.add(Triple(labels[month], start.timeInMillis, end.timeInMillis))
            }
        }
        val all = rows("transaksi")
        var running = all.filter { it.optLong("tanggal") < buckets.first().second }.sumOf(::net)
        val labels = JSONArray()
        val incoming = JSONArray()
        val outgoing = JSONArray()
        val balances = JSONArray()
        buckets.forEach { (label, start, end) ->
            val period = all.filter { it.optLong("tanggal") >= start && it.optLong("tanggal") < end }
            val plus = period.filter { it.optString("tipe") == "MASUK" }.sumOf { it.optLong("jumlah") }
            val minus = period.filter { it.optString("tipe") == "KELUAR" }.sumOf { it.optLong("jumlah") }
            running += plus - minus
            labels.put(label); incoming.put(plus); outgoing.put(minus); balances.put(running)
        }
        return ok(jsonOf("mode" to mode, "labels" to labels, "masuk" to incoming, "keluar" to outgoing, "saldo" to balances))
    }

    private fun announcements(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        return when (method) {
            "GET" -> ok(array(rows("pengumuman").sortedByDescending { it.optLong("tanggal") }))
            "POST" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh membuat pengumuman", 403)
                val title = body.optString("judul").trim()
                val text = body.optString("isi").trim()
                if (title.isEmpty() || text.isEmpty()) return fail("Judul dan isi wajib diisi")
                val item = jsonOf("id" to UUID.randomUUID().toString(), "judul" to title, "isi" to text,
                    "tanggal" to System.currentTimeMillis(), "oleh" to me.optString("nama"))
                put("pengumuman", item); ok(item)
            }
            "DELETE" -> {
                if (!isRt(me)) return fail("Hanya RT yang boleh menghapus pengumuman", 403)
                delete("pengumuman", idFromPath(path, "/api/pengumuman/"))
                ok(JSONObject.NULL)
            }
            else -> fail("Metode tidak tersedia", 405)
        }
    }

    private fun requests(method: String, body: JSONObject, path: String, me: JSONObject): Resp {
        return when (method) {
            "GET" -> {
                val list = rows("permohonan").filter { isRt(me) || it.optString("wargaEmail") == me.optString("email") }
                    .sortedByDescending { it.optLong("tanggal") }
                ok(array(list))
            }
            "POST" -> {
                if (isRt(me)) return fail("Permohonan diajukan oleh warga", 403)
                val kind = body.optString("jenis").trim()
                val text = body.optString("isi").trim()
                if (kind.isEmpty() || text.isEmpty()) return fail("Jenis dan isi permohonan wajib diisi")
                val item = jsonOf("id" to UUID.randomUUID().toString(), "wargaNama" to me.optString("nama"),
                    "wargaEmail" to me.optString("email"), "jenis" to kind, "isi" to text,
                    "status" to "menunggu", "tanggal" to System.currentTimeMillis())
                put("permohonan", item); ok(item)
            }
            else -> {
                if (!isRt(me) || !path.endsWith("/status") || method != "POST") return fail("Fitur tidak tersedia", 404)
                val id = path.removePrefix("/api/permohonan/").substringBefore('/')
                val item = get("permohonan", id) ?: return fail("Permohonan tidak ditemukan", 404)
                val status = body.optString("status")
                if (status !in listOf("disetujui", "ditolak")) return fail("Status tidak valid")
                item.put("status", status); put("permohonan", item); ok(item)
            }
        }
    }

    private fun dashboard(me: JSONObject): Resp {
        val allTransactions = rows("transaksi")
        val month = monthKey(System.currentTimeMillis())
        val monthRows = allTransactions.filter { it.optString("bulan") == month }
        val incoming = monthRows.filter { it.optString("tipe") == "MASUK" }.sumOf { it.optLong("jumlah") }
        val outgoing = monthRows.filter { it.optString("tipe") == "KELUAR" }.sumOf { it.optLong("jumlah") }
        val recent = allTransactions.sortedByDescending { it.optLong("tanggal") }.take(5).map(::publicTransaction)
        val posts = rows("pengumuman").sortedByDescending { it.optLong("tanggal") }.take(3)
        val base = jsonOf(
            "role" to me.optString("role"), "nama" to me.optString("nama"),
            "saldo" to allTransactions.sumOf(::net), "masukBulan" to incoming, "keluarBulan" to outgoing,
            "recent" to array(recent), "pengumuman" to array(posts)
        )
        if (isRt(me)) {
            val bills = rows("tagihan").filter { !it.optBoolean("lunas") }
            base.put("totalWarga", rows("warga").size)
            base.put("totalKeluarga", rows("warga").map { it.optString("noKk").ifEmpty { it.optString("id") } }.distinct().size)
            base.put("tunggakan", bills.sumOf { it.optLong("nominal") })
            base.put("tagihanBelum", bills.size)
            base.put("permohonanPending", rows("permohonan").count { it.optString("status") == "menunggu" })
        } else {
            val bills = scopedBills(me).filter { !it.optBoolean("lunas") }
            base.put("profil", rows("warga").firstOrNull { it.optString("email") == me.optString("email") } ?: JSONObject.NULL)
            base.put("tagihanBelum", bills.size)
            base.put("tunggakan", bills.sumOf { it.optLong("nominal") })
            base.put("jatuhTempoDekat", bills.count { it.optLong("jatuhTempo") <= System.currentTimeMillis() + 3L * 86400000 })
            base.put("permohonanPending", rows("permohonan").count {
                it.optString("wargaEmail") == me.optString("email") && it.optString("status") == "menunggu"
            })
        }
        return ok(base)
    }

    private fun currentUser(): JSONObject? {
        val email = appContext.getSharedPreferences("kas_session", Context.MODE_PRIVATE).getString("email", "").orEmpty()
        if (email.isEmpty()) return null
        return rows("users").firstOrNull { it.optString("email") == email }?.let {
            jsonOf("id" to it.optString("id"), "nama" to it.optString("nama"),
                "email" to it.optString("email"), "role" to it.optString("role"))
        }
    }

    private val appContext = context.applicationContext

    private fun isRt(user: JSONObject) = user.optString("role") == "rt"
    private fun net(item: JSONObject) = if (item.optString("tipe") == "MASUK") item.optLong("jumlah") else -item.optLong("jumlah")
    private fun monthKey(ms: Long) = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(ms))

    private fun dueDate(period: String, day: Int): Long {
        val parts = period.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val date = Calendar.getInstance().apply {
            set(year, month - 1, 1, 23, 59, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.DAY_OF_MONTH, day.coerceIn(1, getActualMaximum(Calendar.DAY_OF_MONTH)))
        }
        return date.timeInMillis
    }

    private fun idFromPath(path: String, prefix: String) = decode(path.removePrefix(prefix).substringBefore('/'))
    private fun decode(value: String) = URLDecoder.decode(value, Charsets.UTF_8.name())

    private fun ok(data: Any?) = Resp(true, data, null, 200)
    private fun fail(message: String, code: Int = 400) = Resp(false, null, message, code)
    private fun array(items: List<JSONObject>) = JSONArray().apply { items.forEach { put(it) } }

    private fun rows(table: String): List<JSONObject> {
        val result = mutableListOf<JSONObject>()
        readableDatabase.rawQuery("SELECT payload FROM $table", null).use { cursor ->
            while (cursor.moveToNext()) result.add(JSONObject(cursor.getString(0)))
        }
        return result
    }

    private fun get(table: String, id: String): JSONObject? =
        readableDatabase.rawQuery("SELECT payload FROM $table WHERE id = ?", arrayOf(id)).use { cursor ->
            if (cursor.moveToFirst()) JSONObject(cursor.getString(0)) else null
        }

    private fun put(table: String, item: JSONObject) {
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO $table (id, payload) VALUES (?, ?)",
            arrayOf(item.optString("id"), item.toString())
        )
    }

    private fun delete(table: String, id: String) {
        writableDatabase.delete(table, "id = ?", arrayOf(id))
    }

}
