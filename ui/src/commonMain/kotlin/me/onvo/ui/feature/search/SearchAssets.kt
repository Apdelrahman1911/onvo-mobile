package me.onvo.ui.feature.search

import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.DrawableResource

/**
 * Search-screen icons. Mirrors the `LocalLoginIcons` / `LocalPostFooterIcons`
 * pattern: `:ui` cannot reference the generated `Res` class owned by
 * `:composeApp`, so the magnifier PNG is supplied at the composition root in
 * `composeApp/App.kt`.
 *
 * RN reference: `screens/tabs/SearchScreen.jsx:40-43` renders a 20×20 tinted
 * `Image` absolutely positioned at `marginLeft:-50, marginTop:10` inside the
 * pill input. The PNG is `assets/icons/menu-bottom/search-123-1658435124.png`
 * (migrated as `icon_search_magnifier.png` in `composeResources/drawable/`).
 *
 * `null` (default) means no icon configured — `SearchRoot` falls back to a
 * Unicode magnifier glyph so previews keep working without DI.
 */
data class SearchIcons(
    val magnifier: DrawableResource,
)

val LocalSearchIcons = staticCompositionLocalOf<SearchIcons?> { null }
