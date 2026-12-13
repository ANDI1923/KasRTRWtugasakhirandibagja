package id.tugasakhirandi.com

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.util.Patterns
import android.view.View
import androidx.core.content.ContextCompat
import id.tugasakhirandi.com.databinding.ActivityLoginBinding

class LoginActivity : BaseActivity() {

    private lateinit var b: ActivityLoginBinding
    private lateinit var tabs: PillTabs
    private var daftar = false
    private var lihat = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Session.loggedIn(this)) {
            openMain()
            return
        }
        b = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(b.root)

        tabs = PillTabs(b.tabBox, b.indicator, listOf(b.tabRt, b.tabWarga)) { refresh(); sembunyiError() }
        refresh()
        Anim.pressable(b.btnSubmit)

        b.btnEye.alpha = 0.6f
        b.btnEye.setOnClickListener {
            lihat = !lihat
            val v = if (lihat) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
            b.etPassword.inputType = InputType.TYPE_CLASS_TEXT or v
            b.etPassword.typeface = Typeface.DEFAULT
            b.etPassword.setSelection(b.etPassword.text.length)
            b.btnEye.alpha = if (lihat) 1f else 0.6f
        }
        b.tvToggle.setOnClickListener {
            daftar = !daftar
            refresh()
            sembunyiError()
        }
        b.tvLupaPassword.setOnClickListener { lupaPassword() }
        b.btnSubmit.setOnClickListener { kirim() }
        Anim.enter(listOf(b.tvBrand, b.tvTagline, b.formCard, b.tvToggle), 80L, 90L)
    }

    private fun refresh() {
        TransitionManager.beginDelayedTransition(b.formCard, AutoTransition())
        val rt = tabs.index == 0
        b.tabRt.text = if (daftar) "Daftar RT" else "Login sebagai RT"
        b.tabWarga.text = if (daftar) "Daftar Warga" else "Login sebagai Warga"
        b.etNama.visibility = if (daftar) View.VISIBLE else View.GONE
        b.etKode.visibility = if (daftar && rt) View.VISIBLE else View.GONE
        b.etNik.visibility = if (daftar && !rt) View.VISIBLE else View.GONE
        b.etNoKk.visibility = if (daftar && !rt) View.VISIBLE else View.GONE
        b.etAlamat.visibility = if (daftar && !rt) View.VISIBLE else View.GONE
        b.btnSubmit.text = if (daftar) "Buat akun" else "Masuk"
        b.tvToggle.text = if (daftar) "Sudah punya akun? Masuk" else "Belum punya akun? Daftar"
        b.tvLupaPassword.visibility = if (daftar) View.GONE else View.VISIBLE
    }

    private fun tampilError(msg: String) {
        b.tvError.text = msg
        b.tvError.visibility = View.VISIBLE
        b.tvError.alpha = 0f
        b.tvError.animate().alpha(1f).setDuration(250).start()
        Anim.shake(b.formCard)
    }

    private fun sembunyiError() {
        b.tvError.visibility = View.GONE
    }

    private fun loading(on: Boolean) {
        b.progress.visibility = if (on) View.VISIBLE else View.GONE
        b.btnSubmit.isEnabled = !on
        b.btnSubmit.text = if (on) "" else if (daftar) "Buat akun" else "Masuk"
    }

    private fun lupaPassword() {
        Dialogs.form(
            this, "Pulihkan password lewat email",
            listOf(
                Dialogs.Field("Email", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS),
                Dialogs.Field("Password baru", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            )
        ) { v ->
            val email = v[0].trim().lowercase()
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) "Format email tidak valid"
            else if (v[1].length < 6) "Password minimal 6 karakter"
            else {
                loading(true)
                Api.call("POST", "/api/auth/reset", jsonOf("email" to email, "password" to v[1])) { r ->
                    loading(false)
                    if (r.ok) tampilError("Password berhasil diperbarui. Silakan masuk.")
                    else tampilError(r.error ?: "Pemulihan gagal")
                }
                null
            }
        }
    }

    private fun kirim() {
        sembunyiError()
        val role = if (tabs.index == 0) "rt" else "warga"
        val nama = b.etNama.text.toString().trim()
        val email = b.etEmail.text.toString().trim().lowercase()
        val pass = b.etPassword.text.toString()
        if (daftar && nama.length < 2) { tampilError("Nama wajib diisi"); return }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { tampilError("Format email tidak valid"); return }
        if (pass.length < 6) { tampilError("Password minimal 6 karakter"); return }
        val kode = b.etKode.text.toString().trim()
        if (daftar && role == "rt" && kode.isEmpty()) { tampilError("Kode RT wajib diisi"); return }
        if (daftar && role == "warga") {
            if (b.etNik.text.length < 16) { tampilError("NIK harus 16 digit"); return }
            if (b.etNoKk.text.length < 16) { tampilError("Nomor KK harus 16 digit"); return }
            if (b.etAlamat.text.isBlank()) { tampilError("Alamat wajib diisi"); return }
        }

        loading(true)
        val body = jsonOf("email" to email, "password" to pass)
        if (daftar) {
            body.put("nama", nama)
            body.put("role", role)
            body.put("kode", kode)
            if (role == "warga") {
                body.put("nik", b.etNik.text.toString().trim())
                body.put("noKk", b.etNoKk.text.toString().trim())
                body.put("alamat", b.etAlamat.text.toString().trim())
            }
        }
        Api.call("POST", if (daftar) "/api/auth/register" else "/api/auth/login", body) { r ->
            loading(false)
            if (!r.ok) {
                tampilError(r.error ?: "Gagal masuk")
                return@call
            }
            if (r.obj.optBoolean("pending")) {
                tampilError(r.obj.optString("pesan"))
                return@call
            }
            val o = r.obj
            val u = o.optJSONObject("user")
            if (u == null) {
                tampilError("Respons server tidak lengkap")
                return@call
            }
            val aktual = u.optString("role")
            if (!daftar && aktual != role) {
                val nm = if (aktual == "rt") "RT" else "Warga"
                tampilError("Akun ini terdaftar sebagai $nm. Pilih tab \"$nm\" lalu masuk lagi.")
                return@call
            }
            Session.save(this, o.optString("token"), u.optString("nama"), u.optString("email"), aktual)
            b.btnSubmit.text = "Berhasil ✓"
            b.btnSubmit.backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.green))
            b.btnSubmit.postDelayed({ openMain() }, 550)
        }
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
