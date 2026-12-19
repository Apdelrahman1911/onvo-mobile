package me.onvo.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import me.onvo.domain.settings.ThemePreference

class ThemeAppearanceTest {
    @Test fun explicitAppearanceOverridesTheDeviceWhileSystemKeepsFollowingIt() {
        for (systemDark in listOf(false, true)) {
            assertEquals(false, resolveDarkTheme(ThemePreference.Light, systemDark))
            assertEquals(true, resolveDarkTheme(ThemePreference.Dark, systemDark))
            assertEquals(systemDark, resolveDarkTheme(ThemePreference.System, systemDark))
        }
    }

    @Test fun lightTextAndSemanticActionsRemainReadableOnEveryContentSurface() {
        val foregrounds = listOf(
            LightPalette.onSurface, LightPalette.onSurfaceVariant, LightPalette.onSurfaceMuted,
            LightPalette.accent, LightPalette.error, LightPalette.success, LightPalette.warning,
        )
        val backgrounds = listOf(LightPalette.background, LightPalette.surface, LightPalette.surfaceVariant, LightPalette.surfaceElevated)
        for (foreground in foregrounds) for (background in backgrounds) {
            assertTrue(contrast(foreground, background) >= 4.5f, "$foreground is too faint on $background")
        }
        assertTrue(contrast(LightPalette.onPrimary, LightPalette.primary) >= 4.5f)
    }

    @Test fun materialDialogsAndInputsUseTheSameNativePalette() {
        val material = materialLightScheme()
        assertEquals(LightPalette.onSurfaceVariant, material.onSurfaceVariant)
        assertEquals(LightPalette.surfaceVariant, material.surfaceVariant)
        assertEquals(LightPalette.surfaceElevated, material.surfaceContainerHigh)
        assertEquals(LightPalette.onSurface, material.onBackground)
    }

    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }
}
