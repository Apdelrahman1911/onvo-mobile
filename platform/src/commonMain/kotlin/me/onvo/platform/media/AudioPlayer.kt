package me.onvo.platform.media

import kotlinx.coroutines.flow.Flow

/**
 * Audio playback abstraction. Per ARCHITECTURE.md table:
 * - Android: ExoPlayer / Media3
 * - iOS: AVPlayer
 * - Desktop: VLCJ (via MediaMP)
 *
 * The `MusicPlayerRepository` in `:data` consumes this; the UI never touches it directly.
 */
interface AudioPlayer {
    suspend fun load(item: AudioItem)

    fun play()

    fun pause()

    fun stop()

    suspend fun seekTo(positionMs: Long)

    fun release()

    fun state(): Flow<PlaybackState>

    fun position(): Flow<Long>
}

data class AudioItem(
    val id: String,
    val sourceUrl: String,
    val title: String,
    val artist: String?,
    val artworkUrl: String?,
    val durationMs: Long?,
)

data class PlaybackState(
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val durationMs: Long,
    val positionMs: Long,
    val error: String?,
)

expect class AudioPlayerFactory() {
    fun create(): AudioPlayer
}
