package me.onvo.core.text

import kotlinx.serialization.json.Json

/** The JVM source set, which Android uses as well. */
internal actual fun loadStringTable(areas: List<String>): StringTable {
    fun read(name: String): String? =
        Strings::class.java.getResourceAsStream("/onvo/strings/$name")?.use { it.readBytes().decodeToString() }

    val legacyAreas: Map<String, Map<String, String>> by lazy {
        val out = linkedMapOf<String, MutableMap<String, String>>()
        for (area in areas) {
            val texts = read("app/$area.json")?.let { Json.decodeFromString<Map<String, Map<String, String>>>(it) } ?: continue
            for ((key, versions) in texts) {
                for ((language, text) in versions) {
                    out.getOrPut(language) { linkedMapOf() }[key] = text
                }
            }
        }
        out
    }

    fun loadLocale(language: String): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        // 1. Legacy base file (`en.json` / `ar.json`) + `app/<area>.json` (keeps Android-only keys).
        if (language == AppLocale.ENGLISH || language == AppLocale.ARABIC) {
            read("$language.json")?.let { merged.putAll(Json.decodeFromString<Map<String, String>>(it)) }
            legacyAreas[language]?.let { merged.putAll(it) }
        }
        // 2. Upstream 30-language modular tables (`locales/<lang>/<table.json>`). These win.
        for (table in AppLocale.localeTables) {
            read("locales/$language/$table.json")?.let {
                merged.putAll(Json.decodeFromString<Map<String, String>>(it))
            }
        }
        return merged
    }

    val preloaded =
        mapOf(
            AppLocale.ENGLISH to loadLocale(AppLocale.ENGLISH),
            AppLocale.ARABIC to loadLocale(AppLocale.ARABIC),
        )
    return StringTable(preloaded, loader = ::loadLocale)
}
