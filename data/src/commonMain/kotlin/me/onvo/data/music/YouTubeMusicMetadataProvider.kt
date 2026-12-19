package me.onvo.data.music

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import me.onvo.domain.feature.music.MediaTrack
import me.onvo.domain.feature.music.MusicMetadataProvider
import me.onvo.domain.feature.music.RelatedAndLyrics
import me.onvo.domain.feature.music.TrackSource

/**
 * Best-effort port of the RN `@hydralerne/youtube-api` library that the source
 * app uses for music search + stream resolution. Talks to the YouTube Music
 * (clientName="WEB_REMIX") and YouTube (clientName="WEB") internal
 * `youtubei/v1/...` endpoints — the same public surface hydralerne scrapes.
 *
 * Per CLAUDE.md, ALL backend URLs live here in `:data` only. This provider is
 * INTENTIONALLY isolated to its own [HttpClient] so it never carries an
 * `Authorization: Bearer …` header for `api.onvo.me` (different origin) and so
 * the ONVO auth interceptors / retry policies don't run against YouTube.
 *
 * Scope / known limitations (deferred):
 *  - `search()` parses the WEB_REMIX `youtubei/v1/search` response with a
 *    permissive walker. YouTube changes the response shape periodically; the
 *    walker is defensive (every field optional, every missing branch returns
 *    empty) so a breaking-shape change degrades to empty results rather than a
 *    crash. A full re-implementation of hydralerne's heuristics is out of scope.
 *  - `getTrack()` returns null. Resolving the actual audio stream URL requires
 *    the cipher-decryption / n-param flow YouTube uses for adaptive formats —
 *    that is a large reverse-engineering effort and is the single hardest piece
 *    of `@hydralerne/youtube-api`. Leaving this as a follow-up; UI surfaces
 *    that depend on it should fall back to the `streamUrl` baked into the
 *    search result (which is the YouTube watch URL, not a direct media URL).
 *  - `getRelatedAndLyrics()` returns an empty payload. RN derives both from
 *    YouTube's `youtubei/v1/next` panel structure; the parsing is similarly
 *    brittle and is out of scope here.
 *
 * For now this is wired into Koin in place of [StubMusicMetadataProvider] so
 * that `MusicSearchRoot` returns real search results instead of an empty list.
 * Auto-advance via related-tracks (RN `PlayerContext.playNext` falls back to
 * `getRelatedAndLyrics`) still degrades — that pathway needs the full impl.
 */
class YouTubeMusicMetadataProvider(
    engineFactory: HttpClientEngineFactory<*>,
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        },
) : MusicMetadataProvider {
    /** Public WEB API key embedded in YouTube's own web client — same value hydralerne hard-codes. */
    private val webApiKey = "" // removed: legacy key must never be committed to the public repo

    private val client: HttpClient =
        HttpClient(engineFactory) {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 20_000
            }
            install(ContentNegotiation) { json(this@YouTubeMusicMetadataProvider.json) }
        }

    override suspend fun search(
        query: String,
        limit: Int,
    ): ImmutableList<MediaTrack> {
        if (query.isBlank()) return persistentListOf()
        return try {
            val response =
                client.post {
                    url("https://music.youtube.com/youtubei/v1/search")
                    parameter("key", webApiKey)
                    parameter("prettyPrint", "false")
                    contentType(ContentType.Application.Json)
                    header(HttpHeaders.Origin, "https://music.youtube.com")
                    header(HttpHeaders.Referrer, "https://music.youtube.com/")
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    setBody(buildSearchBody(query))
                }
            if (response.status.value !in 200..299) return persistentListOf()
            val payload = response.body<JsonElement>()
            parseSearchResults(payload).take(limit).toPersistentList()
        } catch (t: Throwable) {
            // Don't swallow cancellation — a cancelled search must not degrade to "no results".
            if (t is kotlin.coroutines.cancellation.CancellationException) throw t
            // Network / parse errors degrade silently — UI keeps showing the
            // previous list (the contract is "best-effort scraper").
            persistentListOf()
        }
    }

    override suspend fun getTrack(videoId: String): MediaTrack? {
        // Deferred: see class kdoc. Returning null preserves the previous
        // (stub) behaviour so the player UI doesn't crash on missing data.
        return null
    }

    override suspend fun getRelatedAndLyrics(track: MediaTrack): RelatedAndLyrics? {
        // Deferred: see class kdoc.
        return RelatedAndLyrics(related = persistentListOf(), lyrics = null)
    }

    private fun buildSearchBody(query: String): JsonObject = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", "WEB_REMIX")
                put("clientVersion", "1.20240101.01.00")
                put("hl", "en")
                put("gl", "US")
            }
        }
        put("query", query)
        // params="EgWKAQIIAWoKEAoQAxAEEAkQBQ%3D%3D" filters to "songs". Hydralerne
        // accepts a `filter` arg; we hard-code "songs" because the player only
        // streams audio.
        put("params", "EgWKAQIIAWoKEAoQAxAEEAkQBQ%3D%3D")
    }

    /**
     * Walks the (deeply nested, undocumented) WEB_REMIX search response,
     * collecting song-shaped entries. The shape is approximately:
     *
     * `contents → tabbedSearchResultsRenderer → tabs[0] → tabRenderer → content
     *   → sectionListRenderer → contents[*] → musicShelfRenderer → contents[*]
     *   → musicResponsiveListItemRenderer → flexColumns / playlistItemData`.
     *
     * We accept any `musicResponsiveListItemRenderer` we find anywhere in the
     * tree (defensive: shape mutations don't tank the search). Each entry
     * yields a [MediaTrack] when it has at least a videoId + title.
     */
    private fun parseSearchResults(root: JsonElement): List<MediaTrack> {
        val out = mutableListOf<MediaTrack>()
        walkForRenderers(root, "musicResponsiveListItemRenderer") { renderer ->
            extractTrack(renderer)?.let(out::add)
        }
        return out
    }

    private fun walkForRenderers(
        node: JsonElement,
        rendererKey: String,
        sink: (JsonObject) -> Unit,
    ) {
        when (node) {
            is JsonObject -> {
                node[rendererKey]?.let { match ->
                    if (match is JsonObject) sink(match)
                }
                node.values.forEach { walkForRenderers(it, rendererKey, sink) }
            }
            is kotlinx.serialization.json.JsonArray -> {
                node.jsonArray.forEach { walkForRenderers(it, rendererKey, sink) }
            }
            else -> Unit
        }
    }

    private fun extractTrack(renderer: JsonObject): MediaTrack? {
        val videoId =
            renderer["playlistItemData"]
                ?.let { it as? JsonObject }
                ?.get("videoId")
                ?.jsonPrimitive
                ?.contentOrNull
                ?: findFirstString(renderer, "videoId")
                ?: return null

        val flexColumns = renderer["flexColumns"]?.jsonArrayOrNull() ?: return null

        val title = flexColumnText(flexColumns.getOrNull(0)) ?: return null
        val artist = flexColumnText(flexColumns.getOrNull(1)) ?: "Unknown"

        val artworkUrl =
            renderer["thumbnail"]
                ?.let { it as? JsonObject }
                ?.get("musicThumbnailRenderer")
                ?.let { it as? JsonObject }
                ?.get("thumbnail")
                ?.let { it as? JsonObject }
                ?.get("thumbnails")
                ?.jsonArrayOrNull()
                ?.lastOrNull()
                ?.let { it as? JsonObject }
                ?.get("url")
                ?.jsonPrimitive
                ?.contentOrNull

        return MediaTrack(
            id = videoId,
            title = title,
            artist = artist,
            artworkUrl = artworkUrl,
            // No direct-stream URL until getTrack() is implemented — fall back
            // to the watch URL so callers have *something* identifying.
            streamUrl = "https://music.youtube.com/watch?v=$videoId",
            durationMs = 0L,
            source = TrackSource.YouTube,
        )
    }

    private fun flexColumnText(column: JsonElement?): String? {
        val obj = column as? JsonObject ?: return null
        val renderer = obj["musicResponsiveListItemFlexColumnRenderer"] as? JsonObject ?: return null
        val text = renderer["text"] as? JsonObject ?: return null
        val runs = text["runs"]?.jsonArrayOrNull() ?: return null
        val first = runs.firstOrNull() as? JsonObject ?: return null
        return first["text"]?.jsonPrimitive?.contentOrNull
    }

    private fun findFirstString(
        node: JsonElement,
        key: String,
    ): String? {
        when (node) {
            is JsonObject -> {
                node[key]?.jsonPrimitive?.contentOrNull?.let { return it }
                node.values.forEach { child ->
                    findFirstString(child, key)?.let { return it }
                }
            }
            is kotlinx.serialization.json.JsonArray -> {
                node.jsonArray.forEach { child ->
                    findFirstString(child, key)?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    private fun JsonElement.jsonArrayOrNull(): kotlinx.serialization.json.JsonArray? = runCatching { jsonArray }.getOrNull()

    private companion object {
        // Chrome-on-macOS UA — YouTube blocks "obviously a bot" UAs.
        const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}
