package me.onvo.ui.navigation

import androidx.compose.runtime.Composable

/**
 * Multiplatform system-back handler.
 *
 * Android/iOS map this to Compose's `androidx.compose.ui.backhandler.BackHandler`
 * (system back button / predictive-back gesture). Desktop has no system back
 * affordance, so its actual is a no-op — desktop navigates via on-screen back
 * buttons and the trackpad swipe-back gesture instead.
 *
 * When [enabled] is false the platform default runs (on Android: the activity is
 * finished / app exits).
 */
@Composable
expect fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
)
