package me.onvo.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Semantic roles shared by the light and dark appearances. */
@Immutable
data class OnvoColors(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val onSurfaceMuted: Color,
    val border: Color,
    val outline: Color,
    val error: Color,
    val success: Color,
    val warning: Color,
    val verified: Color,
    val premium: Color,
    val storyRing: Color,
    val link: Color,
    val overlay: Color,
    val tap: Color,
    val checkBox: Color,
    val inputBack: Color,
    val headerBack: Color,
    val openedStory: Color,
    val threadBorder: Color,
    val threadLine: Color,
    val mediumBorder: Color,
) {
    /** Solid brand fill scoped to Following controls; the 10% black mix keeps white labels readable. */
    val followingContainer: Color
        get() = Color(red = verified.red * 0.9f, green = verified.green * 0.9f, blue = verified.blue * 0.9f, alpha = verified.alpha)
    val onFollowingContainer: Color get() = Color.White
}

object OnvoDarkColors {
    val Background = Color(0xFF000000) // RN background.dark
    val Surface = Color(0xFF1C1C1E)
    val SurfaceVariant = Color(0xFF2C2C2E)
    val SurfaceElevated = Color(0xFF242426)
    val Primary = Color(0xFFFFFFFF) // RN mainColor.dark
    val OnPrimary = Color(0xFF000000)
    val Accent = Color(0xFF8B6CFF)
    val OnSurface = Color(0xFFFFFFFF) // RN mainColor.dark
    val OnSurfaceVariant = Color(0xFFA1A1AA)
    val OnSurfaceMuted = Color(0xFF909098)
    val Border = Color(0xFF303033)
    val Outline = Color(0xFF48484A)
    val Error = Color(0xFFFF9696) // RN warnText
    val Success = Color(0xFF00E676) // RN true
    val Warning = Color(0xFFFB923C)
    val Verified = Color(0xFF8B6CFF)
    val Premium = Accent
    val StoryRing = Accent
    val Link = Accent
    val Overlay = Color(0xBF121212) // RN posts.overlay #121212 @ 75% alpha

    // Added per task #141 / audit §16.9.
    val Tap = Color(0xFF121212) // RN tap.dark
    val CheckBox = Color(0xFF2A2A2E) // RN checkBox.dark
    val InputBack = Color(0xFF151517) // RN inputBack.dark (null → fallback to surface)
    val HeaderBack = Color(0xFF000000)
    val OpenedStory = Color(0xFF555555) // RN openedStory
    val ThreadBorder = Color(0x1AFFFFFF) // RN posts.threadBorder rgba(255,255,255,0.1)
    val ThreadLine = Color(0xFF48484A)
    val MediumBorder = Color(0x33FFFFFF) // RN mediumBorder rgba(255,255,255,0.2)
}

object OnvoLightColors {
    val Background = Color(0xFFF2F2F7)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceVariant = Color(0xFFEEEEF2)
    val SurfaceElevated = Color(0xFFFFFFFF)
    val Primary = Color(0xFF171717)
    val OnPrimary = Color(0xFFFFFFFF)
    val Accent = Color(0xFF6D3DF5)
    val OnSurface = Color(0xFF171717)
    val OnSurfaceVariant = Color(0xFF61616B)
    val OnSurfaceMuted = Color(0xFF6B6B75)
    val Border = Color(0xFFE0E0E6)
    val Outline = Color(0xFF9898A3)
    val Error = Color(0xFFC53246)
    val Success = Color(0xFF137A39)
    val Warning = Color(0xFF9A5B12)
    val Verified = Accent
    val Premium = Accent
    val StoryRing = Accent
    val Link = Accent
    val Overlay = Color(0xBFFFFFFF)

    // Added per task #141 / audit §16.9.
    val Tap = Color(0xFFECECF1)
    val CheckBox = Color(0xFFD8D8DC) // RN checkBox.light
    val InputBack = Color(0x0D000000) // RN inputBack.light rgba(0,0,0,0.05)
    val HeaderBack = Background
    val OpenedStory = Color(0xFFB8B8C1)
    val ThreadBorder = Color(0x1F000000)
    val ThreadLine = Color(0xFFD4D4DC)
    val MediumBorder = Color(0x33000000) // RN mediumBorder.light rgba(0,0,0,0.2)
}

internal val DarkPalette =
    OnvoColors(
        background = OnvoDarkColors.Background,
        surface = OnvoDarkColors.Surface,
        surfaceVariant = OnvoDarkColors.SurfaceVariant,
        surfaceElevated = OnvoDarkColors.SurfaceElevated,
        primary = OnvoDarkColors.Primary,
        onPrimary = OnvoDarkColors.OnPrimary,
        accent = OnvoDarkColors.Accent,
        onSurface = OnvoDarkColors.OnSurface,
        onSurfaceVariant = OnvoDarkColors.OnSurfaceVariant,
        onSurfaceMuted = OnvoDarkColors.OnSurfaceMuted,
        border = OnvoDarkColors.Border,
        outline = OnvoDarkColors.Outline,
        error = OnvoDarkColors.Error,
        success = OnvoDarkColors.Success,
        warning = OnvoDarkColors.Warning,
        verified = OnvoDarkColors.Verified,
        premium = OnvoDarkColors.Premium,
        storyRing = OnvoDarkColors.StoryRing,
        link = OnvoDarkColors.Link,
        overlay = OnvoDarkColors.Overlay,
        tap = OnvoDarkColors.Tap,
        checkBox = OnvoDarkColors.CheckBox,
        inputBack = OnvoDarkColors.InputBack,
        headerBack = OnvoDarkColors.HeaderBack,
        openedStory = OnvoDarkColors.OpenedStory,
        threadBorder = OnvoDarkColors.ThreadBorder,
        threadLine = OnvoDarkColors.ThreadLine,
        mediumBorder = OnvoDarkColors.MediumBorder,
    )

internal val LightPalette =
    OnvoColors(
        background = OnvoLightColors.Background,
        surface = OnvoLightColors.Surface,
        surfaceVariant = OnvoLightColors.SurfaceVariant,
        surfaceElevated = OnvoLightColors.SurfaceElevated,
        primary = OnvoLightColors.Primary,
        onPrimary = OnvoLightColors.OnPrimary,
        accent = OnvoLightColors.Accent,
        onSurface = OnvoLightColors.OnSurface,
        onSurfaceVariant = OnvoLightColors.OnSurfaceVariant,
        onSurfaceMuted = OnvoLightColors.OnSurfaceMuted,
        border = OnvoLightColors.Border,
        outline = OnvoLightColors.Outline,
        error = OnvoLightColors.Error,
        success = OnvoLightColors.Success,
        warning = OnvoLightColors.Warning,
        verified = OnvoLightColors.Verified,
        premium = OnvoLightColors.Premium,
        storyRing = OnvoLightColors.StoryRing,
        link = OnvoLightColors.Link,
        overlay = OnvoLightColors.Overlay,
        tap = OnvoLightColors.Tap,
        checkBox = OnvoLightColors.CheckBox,
        inputBack = OnvoLightColors.InputBack,
        headerBack = OnvoLightColors.HeaderBack,
        openedStory = OnvoLightColors.OpenedStory,
        threadBorder = OnvoLightColors.ThreadBorder,
        threadLine = OnvoLightColors.ThreadLine,
        mediumBorder = OnvoLightColors.MediumBorder,
    )

val LocalOnvoColors = staticCompositionLocalOf<OnvoColors> { DarkPalette }

internal fun materialDarkScheme() = darkColorScheme(
    primary = OnvoDarkColors.Primary,
    onPrimary = OnvoDarkColors.OnPrimary,
    secondary = OnvoDarkColors.Accent,
    onSecondary = OnvoDarkColors.OnPrimary,
    background = OnvoDarkColors.Background,
    onBackground = OnvoDarkColors.OnSurface,
    surface = OnvoDarkColors.Surface,
    onSurface = OnvoDarkColors.OnSurface,
    surfaceVariant = OnvoDarkColors.SurfaceVariant,
    onSurfaceVariant = OnvoDarkColors.OnSurfaceVariant,
    surfaceContainerLowest = OnvoDarkColors.Background,
    surfaceContainerLow = OnvoDarkColors.Surface,
    surfaceContainer = OnvoDarkColors.SurfaceVariant,
    surfaceContainerHigh = OnvoDarkColors.SurfaceElevated,
    surfaceContainerHighest = OnvoDarkColors.SurfaceElevated,
    error = OnvoDarkColors.Error,
    outline = OnvoDarkColors.Outline,
)

internal fun materialLightScheme() = lightColorScheme(
    primary = OnvoLightColors.Primary,
    onPrimary = OnvoLightColors.OnPrimary,
    secondary = OnvoLightColors.Accent,
    onSecondary = OnvoLightColors.OnPrimary,
    background = OnvoLightColors.Background,
    onBackground = OnvoLightColors.OnSurface,
    surface = OnvoLightColors.Surface,
    onSurface = OnvoLightColors.OnSurface,
    surfaceVariant = OnvoLightColors.SurfaceVariant,
    onSurfaceVariant = OnvoLightColors.OnSurfaceVariant,
    surfaceContainerLowest = OnvoLightColors.Background,
    surfaceContainerLow = OnvoLightColors.Surface,
    surfaceContainer = OnvoLightColors.SurfaceVariant,
    surfaceContainerHigh = OnvoLightColors.SurfaceElevated,
    surfaceContainerHighest = OnvoLightColors.SurfaceVariant,
    error = OnvoLightColors.Error,
    outline = OnvoLightColors.Outline,
)
