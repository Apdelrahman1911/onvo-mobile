package me.onvo.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing tokens. RN scale (`utils/globalStyle.js` + inline `StyleSheet` usages
 * across the codebase) uses 2/4/5/8/10/12/15/16/20/22.5/24/32/40/45/50/55/60/
 * 80/100/105/110/120. The named tokens below cover the values KMP needs at
 * call sites; for the few odd one-offs use a literal `.dp` and cite RN.
 *
 * Audit §16.9 (task #143) added [xxsHalf] (10), [rowH] (15), [pillH] (50),
 * [pageHeader] (110), [pageHeaderShort] (55) — RN's universal list-row
 * horizontal pad is 15dp, its pill/input height is 50dp, and Home/Profile
 * headers are 110dp tall (Profile shorter variants 55dp).
 */
@Immutable
data class OnvoSpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 20.dp,
    val xxl: Dp = 24.dp,
    val xxxl: Dp = 32.dp,
    val huge: Dp = 40.dp,
    val giant: Dp = 64.dp,
    /** RN 10dp — used between welcome-screen title lines, list separators. Audit §16.9 / task #143. */
    val xxsHalf: Dp = 10.dp,
    /** RN 15dp — universal list-row horizontal pad (`PostItem.jsx:179`, drawer rows, etc). Audit §16.9 / task #143. */
    val rowH: Dp = 15.dp,
    /** RN 50dp — pill height for inputs + OAuth + primary buttons (`LoginButtons.jsx:193,232`). Audit §16.9 / task #143. */
    val pillH: Dp = 50.dp,
    /** RN 110dp — full Home/Profile sticky-header height. Audit §16.9 / task #143. */
    val pageHeader: Dp = 110.dp,
    /** RN 55dp — short header variant for stack-pushed sub-screens. Audit §16.9 / task #143. */
    val pageHeaderShort: Dp = 55.dp,
)

/**
 * Icon-size tokens. RN scale (component-by-component): 18/20/22/24/26/28/35/
 * 40/45/50/60/100/120. Audit §16.9 (task #143) added [chevron] (18),
 * [social] (22), [verifiedLg] (28), [actionCircle] (45), [avatarHuge] (100),
 * [avatarMega] (120) and resized [avatarXl] from 96→100 to match RN's
 * profile-header avatar exactly (`Header.jsx:172-178`). The new 120dp variant
 * is for the profile-edit avatar surface (`screens/settings/EditProfile.jsx`).
 */
@Immutable
data class OnvoIconSizes(
    val xxs: Dp = 12.dp,
    val xs: Dp = 16.dp,
    val sm: Dp = 20.dp,
    val md: Dp = 24.dp,
    val lg: Dp = 32.dp,
    val xl: Dp = 40.dp,
    val xxl: Dp = 56.dp,
    val avatarSm: Dp = 32.dp,
    val avatarMd: Dp = 40.dp,
    val avatarLg: Dp = 56.dp,
    /** RN 100dp — profile-header avatar (`Header.jsx:172-178`). Audit §16.9 / task #143 (was 96 — wrong). */
    val avatarXl: Dp = 100.dp,
    /** RN 18dp — chevron / settings-row trailing glyph. Audit §16.9 / task #143. */
    val chevron: Dp = 18.dp,
    /** RN 22dp — social brand icons (`SocialIcons.jsx`), login leading user icon (`LoginButtons.jsx:104`). Audit §16.9 / task #143. */
    val social: Dp = 22.dp,
    /** RN 28dp — large verified glyph on profile headers (`Header.jsx:264-270`). Audit §16.9 / task #143. */
    val verifiedLg: Dp = 28.dp,
    /** RN 45dp — circular action button (Share, Settings on profile action row, `Header.jsx:104-130`). Audit §16.9 / task #143. */
    val actionCircle: Dp = 45.dp,
    /** RN 100dp — large avatar fallback / drawer header. Audit §16.9 / task #143. */
    val avatarHuge: Dp = 100.dp,
    /** RN 120dp — profile-edit avatar surface (`screens/settings/EditProfile.jsx`). Audit §16.9 / task #143. */
    val avatarMega: Dp = 120.dp,
)

@Immutable
data class OnvoElevations(
    val none: Dp = 0.dp,
    val low: Dp = 2.dp,
    val medium: Dp = 4.dp,
    val high: Dp = 8.dp,
    val modal: Dp = 16.dp,
)

val LocalOnvoSpacing = staticCompositionLocalOf { OnvoSpacing() }
val LocalOnvoIconSizes = staticCompositionLocalOf { OnvoIconSizes() }
val LocalOnvoElevations = staticCompositionLocalOf { OnvoElevations() }
