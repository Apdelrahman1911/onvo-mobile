package me.onvo.ui.feature.auth

import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.DrawableResource

/**
 * Per the `:ui` → `:composeApp` module-graph rule, drawables generated in
 * `composeApp/composeResources/` cannot be referenced from `:ui` directly.
 * Login uses these via [LocalLoginIcons]; the values are provided in
 * `composeApp/App.kt` alongside [me.onvo.ui.feature.home.LocalPostFooterIcons].
 *
 * RN reference: `components/login/MainLogView.jsx` renders:
 *  - `assets/icons/logo/logo_word.svg` as a centered header (≈80dp wide)
 *  - 44dp circular OAuth icon buttons: Google, Apple, X (Twitter)
 */
data class LoginIcons(
    val logoWord: DrawableResource,
    val google: DrawableResource,
    val apple: DrawableResource,
    val twitter: DrawableResource,
    /**
     * Static frame extracted from RN's `assets/videos/final.mp4`. RN loops the
     * video; the desktop port renders it as a static backdrop since Compose
     * Desktop has no native video composable. 70% black overlay applied on top
     * to match `screens/signed-out/MainScreen.jsx:128` `overlay { opacity: 0.7 }`.
     */
    val backdrop: DrawableResource,
    /**
     * RN `assets/icons/login/user-222-...png` — 22dp tinted user glyph
     * positioned 15dp from start inside the identifier pill input
     * (`LoginButtons.jsx:104` + `MainLogView.jsx:39`). Optional because the
     * password step pill (`LoginPasswordRoot.kt`) uses a different glyph
     * (lock/key) that hasn't been wired yet. Audit §16.1 row #3 / task #96.
     */
    val userIcon: DrawableResource? = null,
    /**
     * RN `assets/icons/login/flow right-143-...png` — the right-arrow shown at the far end of the
     * "Continue" button when not loading (`LoginButtons.jsx:56`). Tinted to the button's content
     * color. Optional for back-compat with callers/tests that don't supply it.
     */
    val continueArrow: DrawableResource? = null,
)

val LocalLoginIcons = staticCompositionLocalOf<LoginIcons?> { null }
