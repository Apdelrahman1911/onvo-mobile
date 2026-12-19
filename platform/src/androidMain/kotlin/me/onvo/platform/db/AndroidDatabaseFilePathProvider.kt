package me.onvo.platform.db

import me.onvo.platform.AppContextHolder

actual class DatabaseFilePathProvider {
    actual fun databaseFilePath(name: String): String = AppContextHolder.require().getDatabasePath(name).absolutePath
}
