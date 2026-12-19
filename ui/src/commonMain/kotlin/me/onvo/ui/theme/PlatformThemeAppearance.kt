package me.onvo.ui.theme

import androidx.compose.runtime.Composable

/** Keeps native chrome legible when the app appearance differs from the OS. */
@Composable
internal expect fun PlatformThemeAppearance(dark: Boolean)
