package me.onvo.ui.navigation

import androidx.compose.runtime.Composable

/**
 * Desktop has no OS back button / predictive-back gesture, so there is nothing to
 * intercept. Navigation back is handled by on-screen back affordances and the
 * trackpad swipe-back gesture (see `rememberSwipeBackModifier` in OnvoNavHost).
 */
@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // no-op
}
