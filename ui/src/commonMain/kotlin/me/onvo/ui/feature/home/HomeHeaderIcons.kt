package me.onvo.ui.feature.home

import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.DrawableResource

/**
 * Drawable handles for the top [HomeHeader] (RN `components/home/Header.jsx`).
 *
 * Same dependency-direction reason as [PostFooterIcons] /
 * [me.onvo.ui.navigation.DrawerIcons]: generated `Res` lives in `:composeApp`,
 * so `:ui` declares the CompositionLocal here and `:composeApp/App.kt` binds
 * the actual `Res.drawable.logo_word` + `Res.drawable.icon_premium_king`
 * handles. `null` (default) means previews use a text fallback.
 *
 * - [logoWord] — RN `components/global/LogoWord.jsx` SVG, sized 70×100 inside
 *   the centered slot of the 200dp tall header.
 * - [premiumKing] — RN's `assets/icons/id/king-137-1658434754.png`, 24dp tinted
 *   to `mainColor` inside a 35dp tap target at the header's right edge.
 */
data class HomeHeaderIcons(
    val logoWord: DrawableResource,
    val premiumKing: DrawableResource,
)

val LocalHomeHeaderIcons = staticCompositionLocalOf<HomeHeaderIcons?> { null }
