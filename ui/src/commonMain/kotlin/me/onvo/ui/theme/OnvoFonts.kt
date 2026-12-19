package me.onvo.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily

/**
 * Holds the Arabic-glyph fallback FontFamily provided from `:composeApp` (which
 * owns the Compose Resources `Res.font.arabic`).
 *
 * `:ui` cannot import `:composeApp` (would invert the module graph), so the
 * actual `Font(Res.font.arabic)` value is constructed at the composition root
 * and threaded down via this CompositionLocal. When null, [OnvoTypography]
 * falls back to the platform default — useful for previews + tests.
 */
val LocalArabicFontFamily = staticCompositionLocalOf<FontFamily?> { null }
