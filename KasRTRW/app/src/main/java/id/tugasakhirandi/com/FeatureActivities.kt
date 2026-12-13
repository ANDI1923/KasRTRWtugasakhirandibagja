package id.tugasakhirandi.com

import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.Fragment

abstract class FeatureActivity : BaseActivity() {
    protected abstract val screenTitle: String
    protected abstract fun createScreen(): Fragment
    protected open val rtOnly = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.loggedIn(this)) {
            goLogin()
            return
        }
        if (rtOnly && !Session.isRt(this)) {
            finish()
            return
        }

        setContentView(R.layout.activity_feature_host)
        findViewById<TextView>(R.id.tvFeatureTitle).text = screenTitle
        findViewById<ImageView>(R.id.btnFeatureBack).setOnClickListener { finish() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.featureContainer, createScreen())
                .commit()
        }
    }
}

class WargaActivity : FeatureActivity() {
    override val screenTitle = "Data Warga"
    override val rtOnly = true
    override fun createScreen() = WargaFragment()
}

class LaporanActivity : FeatureActivity() {
    override val screenTitle = "Laporan Keuangan"
    override fun createScreen() = LaporanFragment()
}

class IuranActivity : FeatureActivity() {
    override val screenTitle = "Iuran Warga"
    override fun createScreen() = IuranFragment()
}

class RiwayatActivity : FeatureActivity() {
    override val screenTitle = "Riwayat Transaksi"
    override fun createScreen() = RiwayatFragment()
}
