package me.onvo.platform.media

/**
 * Video playback abstraction (subset of audio + a Composable surface).
 * UI binding happens in `:ui` via platform-specific PlatformView interop;
 * this interface is for control only.
 */
interface VideoPlayer {
    suspend fun load(sourceUrl: String)

    fun play()

    fun pause()

    fun release()
}

expect class VideoPlayerFactory() {
    fun create(): VideoPlayer
}
