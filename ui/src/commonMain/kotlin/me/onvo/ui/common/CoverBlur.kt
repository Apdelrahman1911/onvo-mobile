package me.onvo.ui.common

import androidx.compose.runtime.Composable
import coil3.transform.Transformation

/**
 * How to blur the profile cover on the current platform.
 *
 * - Android (all versions, incl. < 31): a Coil [Transformation] does the blur at decode time
 *   (RenderScript Gaussian blur), so it works where `Modifier.blur` / RenderEffect don't.
 * - iOS / Desktop (Skiko): no transformation; the caller applies `Modifier.blur` instead
 *   ([useModifierBlur] = true).
 */
class CoverBlur(
    val transformations: List<Transformation>,
    val useModifierBlur: Boolean,
    // Decode the cover at this pixel size before blurring (downsampling): a tiny bitmap upscaled by Crop
    // is already soft, so it makes `Modifier.blur` softer + cheaper on Skiko targets. null = full-size
    // decode (Android, where the RenderScript transformation does its own `sampling`).
    val samplingSize: Int? = null,
)

@Composable
expect fun rememberCoverBlur(): CoverBlur
