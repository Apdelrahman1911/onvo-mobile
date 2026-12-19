package me.onvo.ui.feature.messages

import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.DrawableResource

/**
 * Drawable handles for the Messages surface.
 *
 * Mirrors the RN icons referenced by `components/inbox/MessageItem.jsx`
 * (reply forward arrow), `components/input-box/BoxHeader.jsx` (close X),
 * `components/input-box/InputFooter.jsx` (code / image / settings / incognito)
 * and `modals/SendBox.jsx` (anonymous avatar fallback).
 *
 * Why this lives in `:ui` while the resources live in `:composeApp`: the
 * module-dependency direction in CLAUDE.md forbids `:ui` from importing
 * `:composeApp`'s generated `Res` class. `:composeApp/App.kt` constructs
 * a [MessagesIcons] and publishes it through [LocalMessagesIcons]; the
 * messages screens read it back at render time. When the local is `null`
 * (default), the screens fall back to emoji / text glyphs so previews and
 * tests work without DI wiring.
 */
data class MessagesIcons(
    val replyForward: DrawableResource,
    val close: DrawableResource,
    val coder: DrawableResource,
    val image: DrawableResource,
    val settings: DrawableResource,
    val incognito: DrawableResource,
    val removeMedia: DrawableResource,
)

/** CompositionLocal pointer to the Messages PNGs. `null` = use glyph fallback. */
val LocalMessagesIcons = staticCompositionLocalOf<MessagesIcons?> { null }
