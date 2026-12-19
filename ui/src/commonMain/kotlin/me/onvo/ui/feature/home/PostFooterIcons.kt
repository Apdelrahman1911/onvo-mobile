package me.onvo.ui.feature.home

import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.DrawableResource

/**
 * Drawable handles for the [PostFooter] action row.
 *
 * Why this lives in `:ui` but the resources live in `:composeApp`: the module
 * dependency direction in CLAUDE.md forbids `:ui` from importing `:composeApp`'s
 * generated `Res` class. Instead, `:composeApp/App.kt` constructs a
 * [PostFooterIcons] and publishes it through [LocalPostFooterIcons]; the
 * footer reads it back at render time. When the local is `null` (default),
 * [PostFooter] falls back to its original emoji glyphs so existing previews
 * and tests keep working without wiring DI.
 */
data class PostFooterIcons(
    val reply: DrawableResource,
    val like: DrawableResource,
    val likeFilled: DrawableResource,
    val repost: DrawableResource,
    val bookmark: DrawableResource,
    val bookmarkFilled: DrawableResource,
    val share: DrawableResource,
    // RN `MoviesLayout` runtime-row glyphs (clock for films, video-slides for series).
    // Optional so existing constructors / previews keep compiling without them.
    val movieRuntime: DrawableResource? = null,
    val movieEpisodes: DrawableResource? = null,
    /** RN `MoviesLayout` TMDB rating logo (`assets/icons/logo/tmdb.svg`, gradient wordmark). */
    val tmdbLogo: DrawableResource? = null,
    /** RN `MediaRender` DrawingLayout "verified art" pen-ruler glyph (tinted white in a dark pill). */
    val drawingVerified: DrawableResource? = null,
    /** RN `MediaRender` MusicLayout play glyph (`loading play-43...png`), tinted white at 24dp. */
    val musicPlay: DrawableResource? = null,
)

/**
 * Composition-scoped pointer to the migrated PostFooter PNGs. `null` means the
 * tree has not been wrapped in a `CompositionLocalProvider` for icons — in
 * that case [PostFooter] degrades to emoji glyphs.
 */
val LocalPostFooterIcons = staticCompositionLocalOf<PostFooterIcons?> { null }
