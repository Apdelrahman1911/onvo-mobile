package me.onvo.ui.navigation

import androidx.compose.runtime.Composable

/**
 * iOS has no hardware back button; back navigation uses the interactive
 * swipe-back gesture (see `rememberSwipeBackModifier` in OnvoNavHost). The
 * common BackHandler package is not on this module's classpath, so this is a
 * no-op — matching the desktop actual.
 */
@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // no-op
}
