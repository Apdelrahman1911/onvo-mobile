package me.onvo.platform.storage

/**
 * Reads the bytes of a local file/URI picked via [me.onvo.platform.system.ImagePicker].
 * - Android: resolves content:// URIs via ContentResolver, file:// paths via File.
 * - iOS: NSData(contentsOfURL=).
 * - Desktop: java.io.File.
 *
 * Returns null on failure so callers can surface a friendly error without try/catch.
 */
expect class LocalFileReader() {
    suspend fun readBytes(localUri: String): ByteArray?
}
