package me.onvo.ui.theme

import androidx.compose.runtime.Composable

/**
 * Keeps native chrome legible when the app appearance differs from the OS.
 *
 * @param dark `true` = Dark, `false` = Light, `null` = follow OS (`Unspecified` on iOS).
 * @param isAppTheme `true` when invoked from root [OnvoTheme]; transient dark media viewers pass
 *   `false` so iOS does not override `UIWindow.overrideUserInterfaceStyle` (which would hijack
 *   `isSystemInDarkTheme()` and turn sheets like StoryCommentsSheet dark in Light mode).
 */
@Composable
internal expect fun PlatformThemeAppearance(
    dark: Boolean?,
    isAppTheme: Boolean = false,
)
