@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package me.onvo.core.text

import kotlinx.serialization.json.Json
import platform.Foundation.NSBundle
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

internal actual fun loadStringTable(areas: List<String>): StringTable {
    val resourceRoot = NSBundle.mainBundle.resourcePath.orEmpty()
    val candidatePrefixes =
        listOf(
            "$resourceRoot/compose-resources/composeResources/me.onvo.design.resources/files/onvo/strings",
            "$resourceRoot/composeResources/me.onvo.design.resources/files/onvo/strings",
            "$resourceRoot/onvo/strings",
        )

    fun read(name: String): String? {
        for (prefix in candidatePrefixes) {
            val content = NSString.stringWithContentsOfFile("$prefix/$name", NSUTF8StringEncoding, null)
            if (content != null) return content
        }
        return null
    }

    val words =
        listOf("en", "ar").associateWith { language ->
            read("$language.json")?.let { Json.decodeFromString<Map<String, String>>(it) }.orEmpty().toMutableMap()
        }
    for (area in areas) {
        val texts = read("app/$area.json")?.let { Json.decodeFromString<Map<String, Map<String, String>>>(it) } ?: continue
        for ((key, versions) in texts) {
            for ((language, text) in versions) words[language]?.put(key, text)
        }
    }
    return StringTable(words)
}
