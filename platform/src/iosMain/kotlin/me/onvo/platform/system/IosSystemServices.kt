package me.onvo.platform.system

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIImage
import platform.UIKit.UIImageWriteToSavedPhotosAlbum
import platform.UIKit.UIPasteboard

class IosHaptics : Haptics {
    override fun light() = Unit

    override fun medium() = Unit

    override fun heavy() = Unit

    override fun selection() = Unit

    override fun success() = Unit

    override fun warning() = Unit

    override fun error() = Unit
}

class IosClipboard : Clipboard {
    override fun copy(text: String) {
        UIPasteboard.generalPasteboard.string = text
    }

    override fun paste(): String? = UIPasteboard.generalPasteboard.string
}

class IosShareSheet : ShareSheet {
    override suspend fun shareText(
        text: String,
        subject: String?,
    ): Boolean = false

    override suspend fun shareUrl(
        url: String,
        subject: String?,
    ): Boolean = false

    override suspend fun shareImage(
        imagePath: String,
        mimeType: String,
    ): Boolean = false
}

class IosImagePicker : ImagePicker {
    override suspend fun pickFromGallery(): String? = null

    override suspend fun pickFromCamera(): String? = null
}

class IosBiometricAuth : BiometricAuth {
    override suspend fun canAuthenticate(): Boolean = false

    override suspend fun authenticate(reason: String): BiometricResult = BiometricResult.NotAvailable
}

class IosDeepLinkHandler : DeepLinkHandler {
    override fun isEnabled(): Boolean = false
}

actual class HapticsFactory {
    actual fun create(): Haptics = IosHaptics()
}

actual class ClipboardFactory {
    actual fun create(): Clipboard = IosClipboard()
}

actual class ShareSheetFactory {
    actual fun create(): ShareSheet = IosShareSheet()
}

actual class ImagePickerFactory {
    actual fun create(): ImagePicker = IosImagePicker()
}

actual class BiometricAuthFactory {
    actual fun create(): BiometricAuth = IosBiometricAuth()
}

actual class DeepLinkHandlerFactory {
    actual fun create(): DeepLinkHandler = IosDeepLinkHandler()
}

class IosGallerySaver : GallerySaver {
    @OptIn(ExperimentalForeignApi::class)
    override suspend fun savePng(
        bytes: ByteArray,
        fileName: String,
    ): String? {
        if (bytes.isEmpty()) return null
        val data =
            memScoped {
                NSData.create(bytes = allocArrayOf(bytes), length = bytes.size.toULong())
            }
        val image = UIImage.imageWithData(data) ?: return null
        // Writes to the Photos library; requires NSPhotoLibraryAddUsageDescription + permission.
        UIImageWriteToSavedPhotosAlbum(image, null, null, null)
        return fileName
    }
}

actual class GallerySaverFactory {
    actual fun create(): GallerySaver = IosGallerySaver()
}
