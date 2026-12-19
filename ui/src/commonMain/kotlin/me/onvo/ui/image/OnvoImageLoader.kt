package me.onvo.ui.image

import androidx.compose.runtime.Composable
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.compose.setSingletonImageLoaderFactory
import coil3.disk.DiskCache
import coil3.request.crossfade
import okio.Path.Companion.toPath

/**
 * Registers the app-wide singleton Coil [ImageLoader] (compose-image-loading): one shared loader
 * with crossfade enabled PLUS an on-disk cache.
 *
 * Coil 3 installs NO `DiskCache` by default on any platform (unlike Coil 2.x on Android), so without
 * this every avatar / post image / story / cover was re-fetched over the network on each cold start.
 * We add a 64 MB disk cache rooted at the platform cache directory ([imageCacheDirPath]). The default
 * in-memory cache and the auto-discovered Ktor network fetcher (coil-network-ktor) are unchanged.
 *
 * Lives in `:ui` because Coil is an `implementation` dependency here and is not exposed to
 * `:composeApp`. Call once at the composition root ([me.onvo.composeApp] `App`) before any
 * `AsyncImage` composes.
 */
@Composable
fun ConfigureOnvoImageLoader() {
    setSingletonImageLoaderFactory { context ->
        val builder =
            ImageLoader
                .Builder(context)
                .crossfade(true)
        imageCacheDirPath(context)?.let { dir ->
            builder.diskCache {
                DiskCache
                    .Builder()
                    .directory(dir.toPath())
                    .maxSizeBytes(DISK_CACHE_BYTES)
                    .build()
            }
        }
        builder.build()
    }
}

private const val DISK_CACHE_BYTES = 64L * 1024 * 1024

/** Absolute path of the platform image-disk-cache directory (null → skip disk caching). */
expect fun imageCacheDirPath(context: PlatformContext): String?
