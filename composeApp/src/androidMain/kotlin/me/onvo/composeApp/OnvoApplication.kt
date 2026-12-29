package me.onvo.composeApp

import android.app.Application
import com.google.android.gms.ads.MobileAds
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import me.onvo.composeApp.di.appModules
import me.onvo.composeApp.di.picturesModule
import me.onvo.core.text.Strings
import me.onvo.data.games.PlayActivityHttp
import me.onvo.design.media.OnvoImages
import me.onvo.design.theme.preloadOnvoFonts
import me.onvo.domain.play.PlayActivityApi
import me.onvo.onvo.BuildConfig
import me.onvo.platform.AppContextHolder
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class OnvoApplication : Application() {
    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppContextHolder.install(this)

        // Start off-main-thread warm-up immediately so first frame does zero APK JSON/font I/O.
        val deviceLang = Locale.getDefault().toLanguageTag()
        startupScope.launch { Strings.preload(deviceLang) }
        startupScope.launch { preloadOnvoFonts(this@OnvoApplication) }

        startKoin {
            androidContext(this@OnvoApplication)
            modules(appModules() + picturesModule)
            if (BuildConfig.PLAY_ACTIVITY) {
                modules(module { single<PlayActivityApi> { PlayActivityHttp(get(), get(), get(), get(), platform = "android") } })
            }
        }

        OnvoImages.install()
        startupScope.launch { OnvoImages.warmUp(this@OnvoApplication) }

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
