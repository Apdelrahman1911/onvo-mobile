package me.onvo.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

@Composable
internal actual fun PlatformThemeAppearance(
    dark: Boolean?,
    isAppTheme: Boolean,
) {
    val resolvedDark = dark ?: androidx.compose.foundation.isSystemInDarkTheme()
    val view = LocalView.current
    val window = remember(view) { (view.parent as? DialogWindowProvider)?.window ?: view.context.activity()?.window } ?: return
    val claim = remember(window) { AppearanceClaim(resolvedDark) }
    DisposableEffect(window, claim) {
        val appearance = appearances.getOrPut(window) { WindowAppearance(window) }
        appearance.claims.add(claim)
        appearance.apply()
        onDispose {
            appearance.claims.remove(claim)
            appearance.apply()
            if (appearance.claims.isEmpty()) appearances.remove(window)
        }
    }
    SideEffect {
        claim.dark = resolvedDark
        appearances[window]?.apply()
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext !== this) baseContext.activity() else null
    else -> null
}

private class AppearanceClaim(var dark: Boolean)
private val appearances = mutableMapOf<Window, WindowAppearance>()

/** A cinematic screen can temporarily override the app without losing its preference. */
@Suppress("DEPRECATION")
private class WindowAppearance(private val window: Window) {
    private val controller = WindowCompat.getInsetsController(window, window.decorView)
    private val initialStatus = controller.isAppearanceLightStatusBars
    private val initialNavigation = controller.isAppearanceLightNavigationBars
    private val initialNavigationColor = window.navigationBarColor
    val claims = mutableListOf<AppearanceClaim>()

    fun apply() {
        val dark = claims.lastOrNull()?.dark
        controller.isAppearanceLightStatusBars = dark?.not() ?: initialStatus
        controller.isAppearanceLightNavigationBars = dark?.not() ?: initialNavigation
        if (Build.VERSION.SDK_INT < 29) {
            // Older Android draws an opaque navigation bar; API24–25 only
            // support light navigation icons, so retain a dark backing there.
            window.navigationBarColor = when {
                dark == null -> initialNavigationColor
                dark || Build.VERSION.SDK_INT < 26 -> android.graphics.Color.BLACK
                else -> android.graphics.Color.WHITE
            }
        }
    }
}
