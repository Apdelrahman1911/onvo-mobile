package me.onvo.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class OnvoTypography(
    // RN-aligned typography (Task 21). RN uses a tighter scale than the original tokens: the profile
    // name is 20sp/bold/lh24 (`Header.jsx:273-275`), and body text uses ~14/16 with lineHeights ~2sp
    // tighter than Material defaults. Sizes/line-heights below match RN; colours, spacing, shapes etc.
    // remain frozen. (postHeaderName 15/bold, tab labels 15sp, message text 15sp already matched RN.)
    val displayLarge: TextStyle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp),
    val displayMedium: TextStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp),
    val displaySmall: TextStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
    // RN `headerName` (profile/section title): 20sp, bold, lineHeight 24.
    val titleLarge: TextStyle = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp),
    val titleMedium: TextStyle = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    val titleSmall: TextStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    val bodyLarge: TextStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    val bodyMedium: TextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
    val bodySmall: TextStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),
    val labelLarge: TextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    val labelMedium: TextStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    val labelSmall: TextStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp),
    val username: TextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    val fullName: TextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    /** RN parity (`components/posts/PostHeader.jsx:215-221`): post header display name is `15sp bold` (NOT 16sp semiBold). */
    val postHeaderName: TextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp),
    /** Handles are distinct from smaller time/status metadata. */
    val headerHandle: TextStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    val inboxHandle: TextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    val timestamp: TextStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    val button: TextStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    val caption: TextStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Normal),
)

/**
 * Returns a copy of [base] with every TextStyle's `fontFamily` set to [family].
 *
 * RN parity (`contexts/Fonts.js:6-9`): the RN Android build loads `arabic.ttf`
 * under the family name `'main'` and applies it everywhere via the inline
 * `style={{ fontFamily: 'main' }}` pattern. The previous KMP `OnvoTypography`
 * had `LocalArabicFontFamily` defined but never bound — Arabic text fell back
 * to the system default. Audit §16.9 / task #142: rebuild typography with the
 * provided FontFamily so OnvoTheme can apply it before publishing the local.
 */
internal fun OnvoTypography.applyFontFamily(family: FontFamily): OnvoTypography = copy(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
    username = username.copy(fontFamily = family),
    fullName = fullName.copy(fontFamily = family),
    postHeaderName = postHeaderName.copy(fontFamily = family),
    headerHandle = headerHandle.copy(fontFamily = family),
    inboxHandle = inboxHandle.copy(fontFamily = family),
    timestamp = timestamp.copy(fontFamily = family),
    button = button.copy(fontFamily = family),
    caption = caption.copy(fontFamily = family),
)

val LocalOnvoTypography = staticCompositionLocalOf { OnvoTypography() }

internal fun materialTypography(onvo: OnvoTypography = OnvoTypography()): Typography = Typography(
    displayLarge = onvo.displayLarge,
    displayMedium = onvo.displayMedium,
    displaySmall = onvo.displaySmall,
    titleLarge = onvo.titleLarge,
    titleMedium = onvo.titleMedium,
    titleSmall = onvo.titleSmall,
    bodyLarge = onvo.bodyLarge,
    bodyMedium = onvo.bodyMedium,
    bodySmall = onvo.bodySmall,
    labelLarge = onvo.labelLarge,
    labelMedium = onvo.labelMedium,
    labelSmall = onvo.labelSmall,
)
