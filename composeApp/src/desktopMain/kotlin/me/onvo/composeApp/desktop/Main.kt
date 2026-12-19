package me.onvo.composeApp.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import me.onvo.composeApp.App
import me.onvo.composeApp.di.appModules
import org.koin.core.context.startKoin

fun main() {
    // Surface any uncaught throwable on the UI thread to stderr so the user can
    // paste it for diagnosis. Compose's Window swallows render-time exceptions
    // and leaves a blank window otherwise.
    Thread.setDefaultUncaughtExceptionHandler { thread, t ->
        System.err.println("[ONVO] Uncaught exception on thread ${thread.name}:")
        t.printStackTrace(System.err)
    }
    startKoin { modules(appModules()) }
    application {
        Window(onCloseRequest = ::exitApplication, title = "ONVO") {
            App()
        }
    }
}
