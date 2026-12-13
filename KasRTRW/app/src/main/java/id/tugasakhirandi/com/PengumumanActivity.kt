package id.tugasakhirandi.com

import android.os.Bundle
import android.widget.ImageView

class PengumumanActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Session.loggedIn(this)) {
            goLogin()
            return
        }

        setContentView(R.layout.activity_pengumuman)
        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.pengumumanContainer, PengumumanFragment())
                .commit()
        }
    }
}
