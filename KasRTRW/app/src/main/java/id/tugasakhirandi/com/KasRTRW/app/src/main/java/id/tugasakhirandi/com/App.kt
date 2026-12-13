package id.tugasakhirandi.com

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Api.app = applicationContext
        AppCompatDelegate.setDefaultNightMode(Session.theme(this))
    }
}
