package me.onvo.ui.feature.media

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import me.onvo.platform.AppContextHolder
import me.onvo.platform.system.AndroidActivityHolder

actual suspend fun preparePostPhoto(localPath: String): ByteArray = withContext(Dispatchers.IO) {
    val context = checkNotNull(AppContextHolder.peek())
    val uri = Uri.parse(localPath)
    val stream = when (uri.scheme) {
        "content" -> context.contentResolver.openInputStream(uri)
        "file", null -> File(uri.path ?: localPath).inputStream()
        else -> throw IllegalArgumentException("A local photo is required")
    }
    val bytes = checkNotNull(stream).use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) { ensureActive(); val count = input.read(buffer); if (count < 0) break; require(out.size() + count <= 10 * 1024 * 1024) { "Photo exceeds 10 MiB" }; out.write(buffer, 0, count) }
        out.toByteArray()
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outMimeType in setOf("image/png", "image/jpeg", "image/webp")) { "Unsupported image" }
    require(bounds.outWidth in 1..50000 && bounds.outHeight in 1..50000 && bounds.outWidth.toLong() * bounds.outHeight <= 200_000_000)
    var bitmap: Bitmap? = null
    try {
        bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                val (width, height) = photoDimensions(info.size.width, info.size.height)
                decoder.setTargetSize(width, height); decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val options = BitmapFactory.Options().apply {
                inSampleSize = 1
                while (bounds.outWidth / inSampleSize > 3200 || bounds.outHeight / inSampleSize > 3200) inSampleSize *= 2
            }
            var decoded = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
            val orientation = runCatching { ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(1)
            val matrix = Matrix().apply {
                when (orientation) { 2 -> setScale(-1f, 1f); 3 -> setRotate(180f); 4 -> setScale(1f, -1f); 5 -> { setRotate(90f); postScale(-1f, 1f) }; 6 -> setRotate(90f); 7 -> { setRotate(-90f); postScale(-1f, 1f) }; 8 -> setRotate(-90f) }
            }
            if (!matrix.isIdentity) { val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true); if (rotated !== decoded) decoded.recycle(); decoded = rotated }
            decoded
        }
        repeat(10) { attempt ->
            ensureActive()
            val current = checkNotNull(bitmap)
            val (width, height) = photoDimensions(current.width, current.height, if (attempt == 0) 1600 else (maxOf(current.width, current.height) * .75).toInt().coerceAtLeast(64))
            if (width != current.width || height != current.height) {
                bitmap = Bitmap.createScaledBitmap(current, width, height, true)
                if (bitmap !== current) current.recycle()
            }
            val encoded = ByteArrayOutputStream().use { output -> check(checkNotNull(bitmap).compress(Bitmap.CompressFormat.PNG, 100, output)); output.toByteArray() }
            if (encoded.size <= 3 * 1024 * 1024) return@withContext encoded
        }
        error("Photo could not be prepared")
    } finally { bitmap?.recycle() }
}

internal actual suspend fun saveMessageImage(bytes: ByteArray, mimeType: String, filename: String, isCurrent: () -> Boolean): Boolean {
    require(bytes.isNotEmpty() && bytes.size <= 10 * 1024 * 1024)
    require(mimeType in setOf("image/png", "image/jpeg", "image/webp", "image/gif", "image/avif"))
    val context = checkNotNull(AppContextHolder.peek())
    if (!isCurrent()) return false
    val safeName = filename.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "ONVO-image" }
    if (Build.VERSION.SDK_INT < 29) {
        val destination = withContext(Dispatchers.Main) {
            val activity = AndroidActivityHolder.current() as? ComponentActivity ?: return@withContext null
            suspendCancellableCoroutine<Uri?> { continuation ->
                var launcher: ActivityResultLauncher<String>? = null
                launcher = activity.activityResultRegistry.register("onvo-image-${UUID.randomUUID()}", ActivityResultContracts.CreateDocument(mimeType)) { uri ->
                    launcher?.unregister(); if (continuation.isActive) continuation.resume(uri)
                }
                continuation.invokeOnCancellation { activity.runOnUiThread { launcher?.unregister() } }
                launcher?.launch(safeName)
            }
        } ?: return false
        return withContext(Dispatchers.IO) {
            var committed = false
            try {
                ensureActive(); if (!isCurrent()) return@withContext false
                checkNotNull(context.contentResolver.openOutputStream(destination)).use { it.write(bytes) }
                ensureActive(); if (!isCurrent()) return@withContext false
                committed = true; true
            } finally { if (!committed) runCatching { context.contentResolver.delete(destination, null, null) } }
        }
    }
    return withContext(Dispatchers.IO) {
        ensureActive(); if (!isCurrent()) return@withContext false
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, safeName); put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ONVO")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        var committed = false
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
            ensureActive(); if (!isCurrent()) return@withContext false
            check(resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) > 0)
            committed = true; true
        } finally { if (!committed) resolver.delete(uri, null, null) }
    }
}
