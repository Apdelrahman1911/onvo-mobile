@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package me.onvo.platform.picture

import kotlin.math.roundToInt
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFBooleanFalse
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.Foundation.create
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithData
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceShouldCache
import platform.ImageIO.kCGImageSourceShouldCacheImmediately
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize
import platform.UIKit.UIColor
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy

private class IosPictureEncoder : PictureEncoder {
    override suspend fun jpeg(
        picture: ByteArray,
        maxPixels: Int,
        maxBytes: Int,
    ): ByteArray? = withContext(Dispatchers.Default) {
        if (picture.isEmpty() || maxPixels <= 0 || maxBytes <= 0) return@withContext null
        val nsData = memScoped { NSData.create(bytes = allocArrayOf(picture), length = picture.size.toULong()) }
        // Downsample directly during decode via ImageIO (matching Swift ImageDecoder) to avoid
        // full-resolution 12-48 MP bitmap spikes in RAM.
        val source = decodeDownsampled(nsData, maxPixels) ?: UIImage.imageWithData(nsData) ?: return@withContext null
        val (srcW, srcH) =
            source.size.useContents {
                (width * source.scale).roundToInt() to (height * source.scale).roundToInt()
            }
        if (srcW <= 0 || srcH <= 0) return@withContext null
        val scale = minOf(1.0, maxPixels.toDouble() / maxOf(srcW, srcH, 1))
        val targetW = maxOf(1, (srcW * scale).roundToInt())
        val targetH = maxOf(1, (srcH * scale).roundToInt())

        val format =
            UIGraphicsImageRendererFormat.defaultFormat().apply {
                this.scale = 1.0
                this.opaque = true
            }
        val rendered =
            UIGraphicsImageRenderer(size = CGSizeMake(targetW.toDouble(), targetH.toDouble()), format = format).imageWithActions { ctx ->
                UIColor.whiteColor.setFill()
                ctx?.fillRect(CGRectMake(0.0, 0.0, targetW.toDouble(), targetH.toDouble()))
                source.drawInRect(CGRectMake(0.0, 0.0, targetW.toDouble(), targetH.toDouble()))
            }

        for (quality in JPEG_QUALITIES) {
            val encoded = UIImageJPEGRepresentation(rendered, quality / 100.0)?.toByteArray() ?: continue
            if (encoded.size <= maxBytes) return@withContext encoded
        }
        null
    }

    private fun decodeDownsampled(
        nsData: NSData,
        maxPixels: Int,
    ): UIImage? {
        val cfData = CFBridgingRetain(nsData) ?: return null
        val sourceOpts = CFDictionaryCreateMutable(null, 1, null, null)
        val thumbOpts = CFDictionaryCreateMutable(null, 4, null, null)
        val maxNum = CFBridgingRetain(NSNumber(int = maxPixels))
        try {
            if (sourceOpts != null) {
                CFDictionaryAddValue(sourceOpts, kCGImageSourceShouldCache, kCFBooleanFalse)
            }
            val imgSource = CGImageSourceCreateWithData(cfData.reinterpret(), sourceOpts) ?: return null
            try {
                if (thumbOpts != null) {
                    CFDictionaryAddValue(thumbOpts, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
                    CFDictionaryAddValue(thumbOpts, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
                    CFDictionaryAddValue(thumbOpts, kCGImageSourceShouldCacheImmediately, kCFBooleanTrue)
                    if (maxNum != null) {
                        CFDictionaryAddValue(thumbOpts, kCGImageSourceThumbnailMaxPixelSize, maxNum)
                    }
                }
                val cgImage = CGImageSourceCreateThumbnailAtIndex(imgSource, 0u, thumbOpts) ?: return null
                try {
                    return UIImage.imageWithCGImage(cgImage, scale = 1.0, orientation = platform.UIKit.UIImageOrientation.UIImageOrientationUp)
                } finally {
                    CFRelease(cgImage)
                }
            } finally {
                CFRelease(imgSource)
            }
        } finally {
            if (maxNum != null) CFRelease(maxNum)
            if (thumbOpts != null) CFRelease(thumbOpts)
            if (sourceOpts != null) CFRelease(sourceOpts)
            CFRelease(cfData)
        }
    }
}

private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len <= 0) return ByteArray(0)
    val out = ByteArray(len)
    out.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length) }
    return out
}

actual fun pictureEncoder(): PictureEncoder = IosPictureEncoder()
