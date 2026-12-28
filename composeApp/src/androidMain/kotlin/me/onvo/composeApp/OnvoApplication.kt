package me.onvo.composeApp

import android.app.Application
import com.google.android.gms.ads.MobileAds
import me.onvo.composeApp.di.appModules
import me.onvo.composeApp.di.picturesModule
import me.onvo.data.games.PlayActivityHttp
import me.onvo.design.media.OnvoImages
import me.onvo.domain.play.PlayActivityApi
import me.onvo.onvo.BuildConfig
import me.onvo.platform.AppContextHolder
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class OnvoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContextHolder.install(this)

        startKoin {
            androidContext(this@OnvoApplication)
            modules(appModules() + picturesModule)
            if (BuildConfig.PLAY_ACTIVITY) {
                modules(module { single<PlayActivityApi> { PlayActivityHttp(get(), get(), get(), get(), platform = "android") } })
            }
        }

        OnvoImages.install()

        if (!BuildConfig.LOCAL_DEVELOPMENT) {
            initializeAdMob()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Nobody sees the pictures now, and a running game needs the memory more.
        if (level >= TRIM_MEMORY_UI_HIDDEN) OnvoImages.trimMemory(this)
    }

    private fun initializeAdMob() {
        runCatching { MobileAds.initialize(this) }
    }
}
