package me.onvo.ui.navigation

import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.DrawableResource

/**
 * Composition-scoped pointer to the ONVO logo PNG used in the drawer header
 * and (optionally) elsewhere. `:composeApp/App.kt` supplies the actual
 * `Res.drawable.logo` resource; `:ui` declares the local because that's
 * where the consuming composables live.
 *
 * `null` (default) means no logo configured — the drawer falls back to the
 * legacy "ONVO" text header so previews keep working without DI.
 */
val LocalAppLogo = staticCompositionLocalOf<DrawableResource?> { null }
