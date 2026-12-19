package me.onvo.composeApp

import android.app.Application
import com.google.android.gms.ads.MobileAds
import me.onvo.composeApp.di.appModules
import me.onvo.onvo.BuildConfig
import me.onvo.platform.AppContextHolder
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class OnvoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContextHolder.install(this)

        startKoin {
            androidContext(this@OnvoApplication)
            modules(appModules())
        }

        if (!BuildConfig.LOCAL_DEVELOPMENT) {
            initializeAdMob()
        }
    }

    private fun initializeAdMob() {
        runCatching { MobileAds.initialize(this) }
    }
}
