package me.onvo.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/**
 * Mirrors the explicit ONVO app theme onto iOS windows so UIKit chrome (Nativra bars,
 * sheets, alerts, status bar) matches even when the user overrides the system theme.
 *
 * When `dark == null` (`ThemePreference.System`), restores `UIUserInterfaceStyleUnspecified`
 * so `isSystemInDarkTheme()` always reads the genuine OS trait. Transient dark overlays
 * (`isAppTheme == false`) intentionally skip mutating `UIWindow.overrideUserInterfaceStyle`
 * so closing a story/avatar viewer never permanently hijacks the app into Dark Mode.
 */
@Composable
internal actual fun PlatformThemeAppearance(
    dark: Boolean?,
    isAppTheme: Boolean,
) {
    if (!isAppTheme) return
    SideEffect {
        val style =
            when (dark) {
                true -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
                false -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
                null -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            }
        UIApplication.sharedApplication.connectedScenes.forEach { scene ->
            val windowScene = scene as? UIWindowScene ?: return@forEach
            windowScene.windows.forEach { win ->
                (win as? UIWindow)?.overrideUserInterfaceStyle = style
            }
        }
    }
}
