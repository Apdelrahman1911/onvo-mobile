package me.onvo.data.preferences

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.onvo.data.settings.KvKeys
import me.onvo.data.settings.KvStore
import me.onvo.domain.repository.LanguageRepository
import me.onvo.domain.repository.ThemeRepository
import me.onvo.domain.settings.LanguagePreference
import me.onvo.domain.settings.ThemePreference

/** DECISIONS.md B.5 — persist language across launches. */
class LanguageRepositoryImpl(
    private val store: KvStore,
) : LanguageRepository {
    private val _current = MutableStateFlow(load())
    override val current: Flow<LanguagePreference> = _current.asStateFlow()

    override suspend fun set(language: LanguagePreference) {
        store.putString(KvKeys.LANGUAGE, language.code.ifEmpty { "system" })
        _current.value = language
    }

    private fun load(): LanguagePreference = when (store.getString(KvKeys.LANGUAGE)) {
        "en" -> LanguagePreference.English
        "ar" -> LanguagePreference.Arabic
        "system", null, "" -> LanguagePreference.System
        else -> LanguagePreference.System
    }
}

/** DECISIONS.md B.4 — light + dark theme. */
class ThemeRepositoryImpl(
    private val store: KvStore,
) : ThemeRepository {
    private val _current = MutableStateFlow(load())
    override val current: Flow<ThemePreference> = _current.asStateFlow()

    override suspend fun set(theme: ThemePreference) {
        store.putString(KvKeys.THEME, theme.name.lowercase())
        _current.value = theme
    }

    private fun load(): ThemePreference = when (store.getString(KvKeys.THEME)) {
        "light" -> ThemePreference.Light
        "dark" -> ThemePreference.Dark
        "system", null, "" -> ThemePreference.System
        else -> ThemePreference.System
    }
}
