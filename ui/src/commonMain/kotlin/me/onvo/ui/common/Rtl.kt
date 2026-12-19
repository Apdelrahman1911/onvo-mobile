package me.onvo.ui.common

import androidx.compose.ui.text.style.TextAlign

/**
 * RTL helpers for post / reply / message text.
 *
 * RN parity (`components/posts/PostLarge.jsx:13-16`, repeated inline across the
 * post components): body text whose content contains Arabic script is rendered
 * `textAlign:'right'`. RN detects this with the regex
 * `/[؀-ۿݐ-ݿࢠ-ࣿ]/` covering Arabic, Arabic
 * Supplement, and Arabic Extended-A. We test the same code-point ranges
 * directly (no regex) so the check behaves identically on every KMP target.
 *
 * RN flips only the text alignment of the content, NOT the whole layout
 * direction — so [textAlignForContent] returns an alignment, not a
 * `LayoutDirection`.
 */
fun isRtlText(text: String): Boolean = text.any { c ->
    val code = c.code
    code in 0x0600..0x06FF || code in 0x0750..0x077F || code in 0x08A0..0x08FF
}

/**
 * Content alignment for a body string: [TextAlign.Right] for Arabic content,
 * [TextAlign.Start] otherwise (matching RN's `isArabicText(text) && {textAlign:'right'}`).
 */
fun textAlignForContent(text: String): TextAlign = if (isRtlText(text)) TextAlign.Right else TextAlign.Start
