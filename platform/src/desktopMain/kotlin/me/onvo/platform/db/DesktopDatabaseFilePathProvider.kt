package me.onvo.platform.db

import java.io.File

actual class DatabaseFilePathProvider {
    actual fun databaseFilePath(name: String): String {
        val dir = File(System.getProperty("user.home"), ".onvo").apply { mkdirs() }
        return File(dir, name).absolutePath
    }
}
