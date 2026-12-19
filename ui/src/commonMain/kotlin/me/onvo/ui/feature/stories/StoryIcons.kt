package me.onvo.ui.feature.stories

import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.DrawableResource

/**
 * Drawable handles for the story viewer, mirrored from the RN icon set (close, heart like/filled,
 * views eye, delete). Published from `:composeApp` via [LocalStoryIcons] — same reason as
 * [me.onvo.ui.feature.home.PostFooterIcons]: `:ui` cannot import the generated `Res`. When the local
 * is `null` (previews / no DI), the story composables fall back to their original text glyphs.
 */
data class StoryIcons(
    val close: DrawableResource,
    val like: DrawableResource,
    val likeFilled: DrawableResource,
    val views: DrawableResource,
    val delete: DrawableResource,
)

val LocalStoryIcons = staticCompositionLocalOf<StoryIcons?> { null }
