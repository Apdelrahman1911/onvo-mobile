package me.onvo.ui.theme

import androidx.compose.runtime.Composable

// The native iOS application owns its window appearance; KMP content uses OnvoTheme.
@Composable
internal actual fun PlatformThemeAppearance(dark: Boolean) = Unit
