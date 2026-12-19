package me.onvo.platform.storage

import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.onvo.platform.AppContextHolder

actual class LocalFileReader {
    actual suspend fun readBytes(localUri: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val context = AppContextHolder.peek() ?: return@withContext null
            val uri = Uri.parse(localUri)
            when (uri.scheme) {
                "content" -> context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                "file", null -> {
                    val path = uri.path ?: localUri
                    File(path).takeIf { it.exists() }?.readBytes()
                }
                else -> {
                    // Some pickers return raw paths without a scheme prefix
                    File(localUri).takeIf { it.exists() }?.readBytes()
                }
            }
        } catch (t: Throwable) {
            null
        }
    }
}
