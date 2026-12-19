package me.onvo.domain.settings

enum class ThemePreference { System, Light, Dark }

enum class LanguagePreference(
    val code: String,
) {
    System(""),
    English("en"),
    Arabic("ar"),
}
