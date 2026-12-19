package me.onvo.composeApp

import androidx.compose.ui.window.ComposeUIViewController
import me.onvo.composeApp.di.appModules
import org.koin.core.context.startKoin

/** Entry point consumed by iosApp/iOSApp.swift. */
fun MainViewController() = ComposeUIViewController(
    configure = {
        // Configurations like onFocusBehavior, opaque, etc., go here.
    },
) {
    App()
}

/** Bootstraps Koin from Swift via `KoinKt.initializeKoin()`. */
fun initializeKoin() {
    startKoin { modules(appModules()) }
}
