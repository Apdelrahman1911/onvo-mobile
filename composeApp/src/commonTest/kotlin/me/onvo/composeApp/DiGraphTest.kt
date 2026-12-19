package me.onvo.composeApp

import androidx.lifecycle.SavedStateHandle
import kotlin.test.Test
import me.onvo.composeApp.di.appModules
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.check.checkModules

/**
 * SPEC.md §13 — Koin DI graph verification. Builds the full production module
 * list and asks Koin to resolve every binding, catching missing/cyclic deps at
 * test time rather than at app launch.
 *
 * A real (empty) [SavedStateHandle] binding is added so the ViewModels that take
 * one resolve it; every other dependency must resolve from the production graph
 * itself (platform actuals are the desktop implementations on
 * `:composeApp:desktopTest`).
 */
class DiGraphTest {
    @Test
    // checkModules() is deprecated in favor of Module.verify(), but verify() is
    // JVM-reflection-only and won't compile in multiplatform commonTest; checkModules
    // is the portable graph-resolution check.
    @Suppress("DEPRECATION")
    fun di_graph_resolves_all_bindings() {
        koinApplication {
            modules(appModules() + module { single { SavedStateHandle() } })
            checkModules()
        }
    }

    /**
     * checkModules() only walks definition bodies — it cannot see a `koinInject<T>()` call inside a
     * @Composable. ProfileEditRoot injected `ImagePickerFactory` (the factory type), which is never
     * registered (the graph binds the created `ImagePicker` instance), so it crashed at runtime with
     * NoDefinitionFoundException while checkModules stayed green. This test resolves the platform
     * service INTERFACES that @Composables actually inject, pinning the "inject the instance, not the
     * factory" contract so the class of bug is caught at test time.
     */
    @Test
    fun all_injected_platform_services_resolve() {
        val app = koinApplication { modules(appModules() + module { single { SavedStateHandle() } }) }
        val koin = app.koin
        koin.get<me.onvo.platform.system.ImagePicker>() // ProfileEditRoot / AddStoryRoot / SendBox
        koin.get<me.onvo.platform.system.ShareSheet>()
        koin.get<me.onvo.platform.system.Clipboard>()
        koin.get<me.onvo.platform.system.GallerySaver>()
        koin.get<me.onvo.platform.system.Haptics>()
        koin.get<me.onvo.platform.system.BiometricAuth>()
        koin.get<me.onvo.platform.system.DeepLinkHandler>()
        koin.get<me.onvo.platform.system.ActivityProvider>()
        koin.get<me.onvo.platform.media.AudioPlayer>()
        koin.get<me.onvo.platform.media.VideoPlayer>()
        app.close()
    }
}
