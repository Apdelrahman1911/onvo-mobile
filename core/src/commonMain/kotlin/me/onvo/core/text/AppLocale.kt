package me.onvo.core.text

/**
 * The 30 languages spoken by ONVO, matching `apps/ios/Sources/Localization/AppLocale.swift`.
 * Every language carries its own native display name, RTL direction, and typeface capability.
 */
data class AppLocaleInfo(
    val code: String,
    val nativeName: String,
    val englishName: String = nativeName,
) {
    val base: String get() = code.substringBefore('-')
    val isRtl: Boolean get() = base in AppLocale.RTL_BASES
    val hasOnvoLetters: Boolean get() = base !in AppLocale.NON_ONVO_LETTER_BASES
    val usesArabicFont: Boolean get() = base in AppLocale.ARABIC_SCRIPT_BASES
}

object AppLocale {
    const val ENGLISH = "en"
    const val ARABIC = "ar"

    val RTL_BASES: Set<String> = setOf("ar", "fa", "he", "ur")
    val ARABIC_SCRIPT_BASES: Set<String> = setOf("ar", "fa", "ur")
    val NON_ONVO_LETTER_BASES: Set<String> =
        setOf("ar", "bn", "el", "fa", "he", "hi", "ja", "ko", "ru", "th", "uk", "ur", "vi", "zh")

    /** Modular JSON tables under `onvo/strings/locales/<lang>/`. */
    val localeTables: List<String> =
        listOf(
            "shared",
            "analytics",
            "build",
            "components",
            "crew",
            "feed",
            "games",
            "inbox",
            "media",
            "membership",
            "player-ui",
            "profile",
            "push",
            "rooms",
            "settings-auth",
            "shell",
            "stories",
            "studio",
        )

    /** English first, then the remaining 29 languages ordered cleanly for the LanguagePicker. */
    val all: List<AppLocaleInfo> =
        listOf(
            AppLocaleInfo("en", "English", "English"),
            AppLocaleInfo("ar", "العربية", "Arabic"),
            AppLocaleInfo("id", "Bahasa Indonesia", "Indonesian"),
            AppLocaleInfo("ms", "Bahasa Melayu", "Malay"),
            AppLocaleInfo("cs", "Čeština", "Czech"),
            AppLocaleInfo("de", "Deutsch", "German"),
            AppLocaleInfo("es", "Español", "Spanish"),
            AppLocaleInfo("fil", "Filipino", "Filipino"),
            AppLocaleInfo("fr", "Français", "French"),
            AppLocaleInfo("it", "Italiano", "Italian"),
            AppLocaleInfo("hu", "Magyar", "Hungarian"),
            AppLocaleInfo("nl", "Nederlands", "Dutch"),
            AppLocaleInfo("pl", "Polski", "Polish"),
            AppLocaleInfo("pt-BR", "Português (Brasil)", "Portuguese (Brazil)"),
            AppLocaleInfo("ro", "Română", "Romanian"),
            AppLocaleInfo("sv", "Svenska", "Swedish"),
            AppLocaleInfo("vi", "Tiếng Việt", "Vietnamese"),
            AppLocaleInfo("tr", "Türkçe", "Turkish"),
            AppLocaleInfo("el", "Ελληνικά", "Greek"),
            AppLocaleInfo("ru", "Русский", "Russian"),
            AppLocaleInfo("uk", "Українська", "Ukrainian"),
            AppLocaleInfo("fa", "فارسی", "Persian"),
            AppLocaleInfo("ur", "اردو", "Urdu"),
            AppLocaleInfo("hi", "हिन्दी", "Hindi"),
            AppLocaleInfo("bn", "বাংলা", "Bengali"),
            AppLocaleInfo("th", "ไทย", "Thai"),
            AppLocaleInfo("ko", "한국어", "Korean"),
            AppLocaleInfo("ja", "日本語", "Japanese"),
            AppLocaleInfo("zh-Hans", "简体中文", "Chinese (Simplified)"),
            AppLocaleInfo("zh-Hant", "繁體中文", "Chinese (Traditional)"),
        )

    private val byCode: Map<String, AppLocaleInfo> = all.associateBy { it.code }
    private val byLower: Map<String, AppLocaleInfo> = all.associateBy { it.code.lowercase() }

    val codes: Set<String> = byCode.keys

    fun of(code: String?): AppLocaleInfo? {
        if (code.isNullOrBlank()) return null
        val clean = code.trim().replace('_', '-')
        byCode[clean]?.let { return it }
        byLower[clean.lowercase()]?.let { return it }
        val lower = clean.lowercase()
        return when {
            lower.startsWith("pt") -> byCode["pt-BR"]
            lower.startsWith("zh-hant") || lower.startsWith("zh-tw") || lower.startsWith("zh-hk") || lower.startsWith("zh-mo") ->
                byCode["zh-Hant"]
            lower.startsWith("zh") -> byCode["zh-Hans"]
            lower == "tl" || lower.startsWith("tl-") -> byCode["fil"]
            else -> byLower[lower.substringBefore('-')]
        }
    }

    fun normalize(code: String?): String = of(code)?.code ?: ENGLISH

    private fun baseOf(code: String?): String {
        val clean = code?.trim()?.replace('_', '-')?.lowercase()
        if (clean.isNullOrEmpty()) return ENGLISH
        return of(clean)?.base ?: clean.substringBefore('-')
    }

    fun isRtl(code: String?): Boolean = baseOf(code) in RTL_BASES

    fun hasOnvoLetters(code: String?): Boolean = baseOf(code) !in NON_ONVO_LETTER_BASES

    fun usesArabicFont(code: String?): Boolean = baseOf(code) in ARABIC_SCRIPT_BASES

    fun nativeName(code: String?): String = of(code)?.nativeName ?: "English"
}
