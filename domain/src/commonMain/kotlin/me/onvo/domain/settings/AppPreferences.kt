package me.onvo.domain.settings

import me.onvo.core.text.AppLocale

enum class ThemePreference { System, Light, Dark }

enum class LanguagePreference(
    val code: String,
) {
    System(""),
    English("en"),
    Arabic("ar"),
    Bengali("bn"),
    Czech("cs"),
    German("de"),
    Greek("el"),
    Spanish("es"),
    Persian("fa"),
    Filipino("fil"),
    French("fr"),
    Hindi("hi"),
    Hungarian("hu"),
    Indonesian("id"),
    Italian("it"),
    Japanese("ja"),
    Korean("ko"),
    Malay("ms"),
    Dutch("nl"),
    Polish("pl"),
    PortugueseBrazil("pt-BR"),
    Romanian("ro"),
    Russian("ru"),
    Swedish("sv"),
    Thai("th"),
    Turkish("tr"),
    Ukrainian("uk"),
    Urdu("ur"),
    Vietnamese("vi"),
    ChineseSimplified("zh-Hans"),
    ChineseTraditional("zh-Hant"),
    ;

    companion object {
        fun ofCode(raw: String?): LanguagePreference {
            if (raw.isNullOrBlank() || raw.equals("system", ignoreCase = true)) return System
            val normalized = AppLocale.of(raw)?.code ?: return System
            return entries.firstOrNull { it.code == normalized } ?: System
        }

        /** All explicit selectable languages (excluding [System]), in `AppLocale.all` display order. */
        val selectable: List<LanguagePreference> by lazy {
            AppLocale.all.mapNotNull { info -> entries.firstOrNull { it.code == info.code } }
        }
    }
}
