package me.onvo.composeApp.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.intl.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.onvo.composeApp.device.DeviceChoices
import me.onvo.core.text.AppLocale
import me.onvo.core.text.Strings
import me.onvo.design.theme.OnvoTheme
import me.onvo.design.theme.rememberSystemAppearance
import me.onvo.domain.repository.LanguageRepository
import me.onvo.domain.repository.ThemeRepository
import me.onvo.domain.settings.LanguagePreference
import me.onvo.domain.settings.ThemePreference
import org.koin.compose.koinInject

/** The app with the look and the language the person chose. */
@Composable
fun OnvoRoot(shell: ShellViewModel) {
    val themes = koinInject<ThemeRepository>()
    val languages = koinInject<LanguageRepository>()
    val theme by themes.current.collectAsStateWithLifecycle(ThemePreference.System)
    val language =
        languages.current
            .collectAsStateWithLifecycle(LanguagePreference.System)
            .value
            .resolved(Locale.current.toLanguageTag())
    val system = rememberSystemAppearance()
    LaunchedEffect(language) { Strings.setLanguage(language) }
    OnvoTheme(
        isDark =
            when (theme) {
                ThemePreference.System -> system.isDark
                ThemePreference.Light -> false
                ThemePreference.Dark -> true
            },
        language = language,
        highContrast = system.highContrast,
        reduceMotion = system.reduceMotion,
    ) { DeviceChoices { OnvoApp(shell) } }
}

/** Resolves explicit choice or matches the device locale across all 30 supported languages. */
internal fun LanguagePreference.resolved(device: String): String =
    if (this == LanguagePreference.System) AppLocale.normalize(device) else code
