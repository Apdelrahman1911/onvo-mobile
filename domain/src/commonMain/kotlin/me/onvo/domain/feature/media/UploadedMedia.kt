package me.onvo.domain.feature.media

/** Saved, server-validated attachment. Retain this value across a failed publish retry. */
data class UploadedMedia(
    val mediaType: String,
    val mediaUrl: String,
    val mediaUploadId: String? = null,
)

/** Bytes obtained by reauthorizing access to a saved message, never from an arbitrary URL. */
data class DownloadedMedia(val bytes: ByteArray, val mimeType: String, val filename: String)
