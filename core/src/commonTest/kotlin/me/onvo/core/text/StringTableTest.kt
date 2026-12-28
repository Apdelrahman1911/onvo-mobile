package me.onvo.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class StringTableTest {
    @Test
    fun `reads both languages and the words of the native apps`() {
        assertEquals("Network error.", Strings.text("toast.networkError", "en"))
        assertEquals(true, Strings.table.has("shell.tab.games", "ar"))
    }

    @Test
    fun `arabic has six forms and two of them share a text`() {
        assertEquals(PluralCategory.Few, PluralCategory.of(5, "ar"))
        assertEquals(PluralCategory.Many, PluralCategory.of(11, "ar"))
        assertEquals(PluralCategory.Other, PluralCategory.of(100, "ar"))
        assertEquals(PluralCategory.Other, PluralCategory.of(2, "en"))
    }

    @Test
    fun `fills each place once and isolates names that run the other way`() {
        assertEquals("Play {b}", StringTable.fill("Play {a}", mapOf("a" to "{b}", "b" to "x"), "en"))
        assertEquals("\u2068مها\u2069 joined", StringTable.fill("{name} joined", mapOf("name" to "مها"), "en"))
        assertEquals("\u2066@maya\u2069 انضم", StringTable.fill("@{name} انضم", mapOf("name" to "maya"), "ar"))
    }

    @Test
    fun `supports all 30 upstream locales, RTL flags, and script font selection`() {
        assertEquals(30, AppLocale.all.size)
        for (rtl in listOf("ar", "fa", "he", "ur")) {
            assertEquals(true, AppLocale.isRtl(rtl), "expected $rtl to be RTL")
        }
        assertEquals(false, AppLocale.isRtl("en"))
        assertEquals(false, AppLocale.isRtl("ja"))
        assertEquals("zh-Hans", AppLocale.normalize("zh_CN"))
        assertEquals("zh-Hant", AppLocale.normalize("zh-TW"))
        assertEquals(true, AppLocale.usesArabicFont("ar"))
        assertEquals(true, AppLocale.usesArabicFont("fa"))
        assertEquals(false, AppLocale.usesArabicFont("en"))
        assertEquals(PluralCategory.Other, PluralCategory.of(5, "ja"))
        assertEquals(PluralCategory.Few, PluralCategory.of(3, "ru"))
        assertEquals(PluralCategory.Many, PluralCategory.of(5, "ru"))
    }
}
