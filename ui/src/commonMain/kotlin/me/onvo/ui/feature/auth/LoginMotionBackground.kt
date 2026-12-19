package me.onvo.ui.feature.auth

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Other targets keep the supplied still underneath; Android uses the bundled original video. */
@Composable
expect fun LoginMotionBackground(modifier: Modifier = Modifier)
