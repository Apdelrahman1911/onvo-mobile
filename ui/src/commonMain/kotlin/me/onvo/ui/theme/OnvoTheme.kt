package me.onvo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import me.onvo.domain.settings.ThemePreference

@Composable
fun OnvoTheme(
    themePreference: ThemePreference = ThemePreference.System,
    content: @Composable () -> Unit,
) {
    val useDark = resolveDarkTheme(themePreference, isSystemInDarkTheme())
    val colors = if (useDark) DarkPalette else LightPalette
    val materialScheme = if (useDark) materialDarkScheme() else materialLightScheme()
    PlatformThemeAppearance(useDark)
    // RN parity (`contexts/Fonts.js:6-9`): the brand font (Onvo's Arabic-supporting
    // `arabic.ttf` loaded under family name `'main'` in RN) is applied app-wide.
    // OnvoTheme reads the family from LocalArabicFontFamily — provided by `composeApp`
    // via `Font(Res.font.arabic).toFontFamily()` — and binds it into every TextStyle.
    // When the local is null (tests/previews) the base typography is used so text
    // still renders with the system default. Task #142 / audit §16.9.
    val arabicFamily = LocalArabicFontFamily.current
    val typography =
        OnvoTypography().let { base ->
            if (arabicFamily != null) base.applyFontFamily(arabicFamily) else base
        }

    CompositionLocalProvider(
        LocalOnvoColors provides colors,
        LocalOnvoSpacing provides OnvoSpacing(),
        LocalOnvoIconSizes provides OnvoIconSizes(),
        LocalOnvoElevations provides OnvoElevations(),
        LocalOnvoShapes provides OnvoShapes(),
        LocalOnvoTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = materialTypography(typography),
            content = content,
        )
    }
}

internal fun resolveDarkTheme(preference: ThemePreference, systemDark: Boolean): Boolean =
    when (preference) {
        ThemePreference.System -> systemDark
        ThemePreference.Light -> false
        ThemePreference.Dark -> true
    }

/** Type-safe theme accessor — preferred over [MaterialTheme] throughout the app. */
object OnvoTheme {
    val colors: OnvoColors @Composable get() =
        androidx.compose.runtime
            .remember(LocalOnvoColors) { LocalOnvoColors }
            .let { it.current }
    val spacing: OnvoSpacing @Composable get() = LocalOnvoSpacing.current
    val iconSizes: OnvoIconSizes @Composable get() = LocalOnvoIconSizes.current
    val elevations: OnvoElevations @Composable get() = LocalOnvoElevations.current
    val shapes: OnvoShapes @Composable get() = LocalOnvoShapes.current
    val typography: OnvoTypography @Composable get() = LocalOnvoTypography.current
}
