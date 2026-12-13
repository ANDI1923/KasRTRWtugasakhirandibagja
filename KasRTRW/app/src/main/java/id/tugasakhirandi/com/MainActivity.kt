package id.tugasakhirandi.com

import android.Manifest
import android.animation.ValueAnimator
import android.content.pm.PackageManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import id.tugasakhirandi.com.databinding.ActivityMainBinding
import id.tugasakhirandi.com.databinding.ItemDrawerBinding
import java.util.concurrent.TimeUnit

class MainActivity : BaseActivity() {

    private class Menu(val key: String, val label: String, val icon: Int)

    private lateinit var b: ActivityMainBinding
    private var current = ""
    private val menuViews = mutableMapOf<String, ItemDrawerBinding>()
    private var menuAnimated = false
    private var badgeAnim: ValueAnimator? = null
    private val izinNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val titles = mapOf(
        "dashboard" to "Dashboard", "warga" to "Data Warga", "keluarga" to "Data Keluarga",
        "kas" to "Kas RT", "masuk" to "Pemasukan", "keluar" to "Pengeluaran",
        "laporan" to "Laporan Keuangan", "iuran" to "Iuran", "jenis" to "Jenis Iuran",
        "bayar" to "Pembayaran",
        "riwayat" to "Riwayat Transaksi", "pengumuman" to "Pengumuman", "permohonan" to "Permohonan",
        "profil" to "Profil Saya", "pengaturan" to "Pengaturan", "pendaftaran" to "Pendaftaran Warga",
        "komunitas" to "Komunitas", "rutinitas" to "Rutinitas"
    )

    private fun menuFor(rt: Boolean): List<Menu> =
        if (rt) listOf(
            Menu("dashboard", "Dashboard", R.drawable.ic_dashboard),
            Menu("warga", "Data Warga", R.drawable.ic_people),
            Menu("keluarga", "Data Keluarga", R.drawable.ic_family),
            Menu("kas", "Kas RT", R.drawable.ic_wallet),
            Menu("masuk", "Pemasukan", R.drawable.ic_in),
            Menu("keluar", "Pengeluaran", R.drawable.ic_out),
            Menu("laporan", "Laporan Keuangan", R.drawable.ic_report),
            Menu("iuran", "Iuran Warga", R.drawable.ic_receipt),
            Menu("pengumuman", "Pengumuman", R.drawable.ic_bell),
            Menu("pendaftaran", "Pendaftaran Warga", R.drawable.ic_people),
            Menu("rutinitas", "Rutinitas", R.drawable.ic_history),
            Menu("komunitas", "Komunitas", R.drawable.ic_chat),
            Menu("pengaturan", "Pengaturan", R.drawable.ic_settings)
        ) else listOf(
            Menu("dashboard", "Dashboard", R.drawable.ic_dashboard),
            Menu("profil", "Profil Saya", R.drawable.ic_user),
            Menu("keluarga", "Data Keluarga", R.drawable.ic_family),
            Menu("iuran", "Iuran Saya", R.drawable.ic_receipt),
            Menu("bayar", "Pembayaran", R.drawable.ic_wallet),
            Menu("riwayat", "Riwayat Transaksi", R.drawable.ic_history),
            Menu("laporan", "Laporan Keuangan", R.drawable.ic_report),
            Menu("pengumuman", "Pengumuman", R.drawable.ic_bell),
            Menu("rutinitas", "Rutinitas", R.drawable.ic_history),
            Menu("komunitas", "Komunitas", R.drawable.ic_chat),
            Menu("pengaturan", "Pengaturan", R.drawable.ic_settings)
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.loggedIn(this)) {
            goLogin()
            return
        }
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        // Minta refresh rate tertinggi yang didukung layar (diabaikan jika tidak ada).
        val lp = window.attributes
        lp.preferredRefreshRate = 120f
        window.attributes = lp

        val rt = Session.isRt(this)
        val nama = Session.nama(this)
        b.tvInitial.text = nama.firstOrNull { it.isLetter() }?.uppercase() ?: "K"
        b.tvName.text = nama
        b.tvRole.text = if (rt) "Pengurus RT" else "Warga"

        bangunMenu(menuFor(rt))
        Anim.pressable(b.btnMenu)
        Anim.pressable(b.btnBell)
        b.btnMenu.setOnClickListener { b.drawer.openDrawer(GravityCompat.START) }
        b.btnBell.setOnClickListener { navigate(if (rt) "permohonan" else "iuran") }
        b.btnLogout.setOnClickListener {
            Dialogs.confirm(this, "Keluar dari akun ini?", "Keluar") {
                Session.clear(this)
                WorkManager.getInstance(this).cancelUniqueWork("reminder_iuran")
                goLogin()
            }
        }

        b.drawer.setScrimColor(Color.TRANSPARENT)
        b.drawer.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerSlide(drawerView: View, slideOffset: Float) {
                b.content.translationX = drawerView.width * slideOffset * 0.35f
                val s = 1f - 0.07f * slideOffset
                b.content.scaleX = s
                b.content.scaleY = s
                b.content.alpha = 1f - 0.3f * slideOffset
                if (slideOffset > 0.05f && !menuAnimated) {
                    menuAnimated = true
                    Anim.enterChildren(b.menuBox, 0L)
                }
            }

            override fun onDrawerClosed(drawerView: View) {
                menuAnimated = false
            }
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    b.drawer.isDrawerOpen(GravityCompat.START) -> b.drawer.closeDrawers()
                    current != "dashboard" -> navigate("dashboard")
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })

        if (savedInstanceState == null) {
            navigate("dashboard")
        } else {
            current = savedInstanceState.getString("current", "dashboard")
            b.tvTitle.text = titles[current] ?: ""
            tandai(current)
        }

        if (!rt) {
            jadwalkanPengingat()
            mintaIzinNotifikasi()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("current", current)
    }

    private fun bangunMenu(list: List<Menu>) {
        b.menuBox.removeAllViews()
        menuViews.clear()
        for (m in list) {
            val it = ItemDrawerBinding.inflate(LayoutInflater.from(this), b.menuBox, false)
            it.icon.setImageResource(m.icon)
            it.label.text = m.label
            it.root.setOnClickListener { navigate(m.key) }
            Anim.pressable(it.root)
            b.menuBox.addView(it.root)
            menuViews[m.key] = it
        }
    }

    private fun tandai(key: String) {
        val aktif = when (key) {
            "jenis" -> "iuran"
            "permohonan" -> "dashboard"
            else -> key
        }
        for ((k, v) in menuViews) {
            val on = k == aktif
            v.root.setBackgroundResource(if (on) R.drawable.bg_menu_active else 0)
            v.icon.setColorFilter(ContextCompat.getColor(this, if (on) R.color.accent else R.color.text_secondary))
            v.bar.visibility = if (on) View.VISIBLE else View.INVISIBLE
        }
    }

    fun navigate(key: String) {
        b.drawer.closeDrawers()
        val activityClass = when (key) {
            "pengumuman" -> PengumumanActivity::class.java
            "warga" -> WargaActivity::class.java
            "laporan" -> LaporanActivity::class.java
            "iuran" -> IuranActivity::class.java
            "riwayat" -> RiwayatActivity::class.java
            else -> null
        }
        if (activityClass != null) {
            current = key
            b.tvTitle.text = titles[key] ?: ""
            tandai(key)
            startActivity(Intent(this, activityClass))
            return
        }
        if (key == current) return
        val f: Fragment = when (key) {
            "dashboard" -> DashboardFragment()
            "keluarga" -> KeluargaFragment()
            "kas" -> TransaksiFragment.of("")
            "masuk" -> TransaksiFragment.of("MASUK")
            "keluar" -> TransaksiFragment.of("KELUAR")
            "jenis" -> JenisFragment()
            "bayar" -> PembayaranFragment()
            "permohonan" -> PermohonanFragment()
            "pendaftaran" -> PendaftaranFragment()
            "komunitas" -> KomunitasFragment()
            "rutinitas" -> RutinitasFragment()
            "profil" -> ProfilFragment()
            "pengaturan" -> PengaturanFragment()
            else -> return
        }
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.page_in, R.anim.page_out)
            .replace(R.id.container, f, key)
            .commitAllowingStateLoss()
        current = key
        b.tvTitle.text = titles[key] ?: ""
        tandai(key)
    }

    /** Titik merah berdenyut di lonceng: ada hal yang perlu perhatian. */
    fun setBadge(on: Boolean) {
        if (!::b.isInitialized) return
        badgeAnim?.cancel()
        badgeAnim = null
        if (on) {
            b.dotBadge.visibility = View.VISIBLE
            badgeAnim = Anim.pulse(b.dotBadge)
        } else {
            b.dotBadge.visibility = View.GONE
        }
    }

    private fun jadwalkanPengingat() {
        val req = PeriodicWorkRequest.Builder(ReminderWorker::class.java, 1, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(this)
            .enqueueUniquePeriodicWork("reminder_iuran", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun mintaIzinNotifikasi() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            izinNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onDestroy() {
        badgeAnim?.cancel()
        super.onDestroy()
    }
}
