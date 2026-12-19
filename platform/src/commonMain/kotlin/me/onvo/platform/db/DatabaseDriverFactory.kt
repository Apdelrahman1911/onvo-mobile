package me.onvo.platform.db

/**
 * Bridges Room KMP `BundledSQLiteDriver` builder per platform. The actual
 * Room database builder lives in `:data` (it owns the schema); this provides
 * the per-platform file path / context where needed.
 */
expect class DatabaseFilePathProvider() {
    /** Absolute path where the Room DB file should live. */
    fun databaseFilePath(name: String): String
}
