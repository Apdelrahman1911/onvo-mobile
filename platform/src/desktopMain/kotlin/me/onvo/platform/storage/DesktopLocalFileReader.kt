package me.onvo.platform.storage

import java.io.File
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual class LocalFileReader {
    actual suspend fun readBytes(localUri: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val file =
                when {
                    localUri.startsWith("file:") -> File(URI(localUri))
                    else -> File(localUri)
                }
            if (file.exists()) file.readBytes() else null
        } catch (t: Throwable) {
            null
        }
    }
}
