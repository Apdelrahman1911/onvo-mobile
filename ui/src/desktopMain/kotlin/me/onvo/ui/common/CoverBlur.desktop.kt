package me.onvo.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

// Desktop (Skiko): downsample the decode (samplingSize) + blur via Modifier.blur.
@Composable
actual fun rememberCoverBlur(): CoverBlur =
    remember { CoverBlur(transformations = emptyList(), useModifierBlur = true, samplingSize = 100) }
