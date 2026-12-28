@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package me.onvo.feature.player

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import me.onvo.core.result.AppResult
import me.onvo.domain.games.Game
import me.onvo.feature.player.host.GameDocument
import me.onvo.feature.player.host.GameHost
import me.onvo.feature.player.host.GameHostFactory
import me.onvo.feature.player.host.IosGameDocument
import me.onvo.feature.player.host.IosWebGameHost
import me.onvo.feature.player.service.PlaySystem
import me.onvo.feature.player.service.QuietPlaySystem
import me.onvo.feature.player.session.AppState
import me.onvo.feature.player.session.PlayAccount
import me.onvo.feature.player.session.PlayCatalog
import me.onvo.feature.player.session.PlayEngine
import me.onvo.feature.player.session.PlayFailure
import me.onvo.feature.player.session.PlayFailureException
import me.onvo.feature.player.session.PlayLaunch
import me.onvo.feature.player.session.PlayLauncher
import me.onvo.feature.player.session.PlayParts
import me.onvo.feature.player.session.PlayPreferences
import me.onvo.feature.player.session.toPlayGame
import me.onvo.feature.player.voice.UnavailableVoiceTransport
import me.onvo.play.contract.DocumentMeta
import me.onvo.play.contract.DocumentStore
import me.onvo.play.contract.PlayError
import me.onvo.play.contract.PlayGame
import me.onvo.play.contract.PlayService
import me.onvo.play.contract.SoloSaveStore
import me.onvo.play.contract.StoredDocument
import me.onvo.play.json.RawJSON
import me.onvo.play.network.HTTPRequest
import me.onvo.play.network.HTTPResponse
import me.onvo.play.network.PlayClient
import me.onvo.play.network.PlayEnvironment
import me.onvo.play.network.PlaySocket
import me.onvo.play.network.PlaySocketDialer
import me.onvo.play.network.PlayTransport
import me.onvo.play.network.SocketEvent
import me.onvo.play.session.GameSession
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionWebSocketCloseCodeNormalClosure
import platform.Foundation.NSURLSessionWebSocketMessage
import platform.Foundation.NSURLSessionWebSocketMessageTypeData
import platform.Foundation.NSURLSessionWebSocketMessageTypeString
import platform.Foundation.NSURLSessionWebSocketTask
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.dataUsingEncoding
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.posix.memcpy

internal actual val playerSystemModule: Module =
    module {
        single<PlaySystem> { QuietPlaySystem().apply { appState.value = AppState.Active } }
        single {
            val services = IosPlayServices(addresses = get(), account = get())
            PlayParts(
                launcher = IosPlayLauncher(catalog = get(), service = services::service),
                hosts =
                    object : GameHostFactory {
                        override fun create(session: GameSession): GameHost = IosWebGameHost(session)
                    },
                account = get(),
                catalog = get(),
                system = get(),
                haptics = get(),
                preferences = IosPlayPreferences(),
                activity = getOrNull(),
                transport = { UnavailableVoiceTransport() },
            )
        }
    }

private class IosPlayPreferences : PlayPreferences {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun get(key: String): String? = defaults.stringForKey("onvo.play.$key")

    override fun set(
        key: String,
        value: String?,
    ) {
        if (value == null) {
            defaults.removeObjectForKey("onvo.play.$key")
        } else {
            defaults.setObject(value, forKey = "onvo.play.$key")
        }
    }
}

private class IosPlayLauncher(
    private val catalog: PlayCatalog,
    private val service: (PlayGame, String?) -> PlayService,
) : PlayLauncher {
    private val cache = mutableMapOf<String, ByteArray>()

    override suspend fun launch(
        gameId: String,
        previewVersion: Int?,
        card: Game?,
        needsCurrent: Boolean,
        isSignedIn: Boolean,
        onResolved: (Game) -> Unit,
        progress: (Double) -> Unit,
    ): PlayLaunch {
        val resolved =
            when {
                previewVersion != null -> {
                    when (val r = catalog.preview(gameId, previewVersion)) {
                        is AppResult.Success -> r.value
                        is AppResult.Failure -> throw PlayFailureException(PlayFailure.of(r.error))
                    }
                }
                card != null && !needsCurrent -> card
                else -> {
                    when (val r = catalog.card(gameId, fresh = needsCurrent)) {
                        is AppResult.Success -> r.value
                        is AppResult.Failure -> card ?: throw PlayFailureException(PlayFailure.of(r.error))
                    }
                }
            }
        val isPreview = previewVersion != null
        if (!isSignedIn && (isPreview || !resolved.allowsGuests)) throw PlayFailureException(PlayFailure.SignIn)
        onResolved(resolved)
        progress(0.3)
        val doc = downloadAndVerify(resolved, isPreview = previewVersion != null)
        progress(1.0)
        return PlayLaunch(game = resolved, document = doc, isOffline = false)
    }

    override suspend fun document(
        game: Game,
        isPreview: Boolean,
    ): GameDocument = downloadAndVerify(game, isPreview = isPreview)

    override fun engine(
        game: Game,
        isPreview: Boolean,
        sessionID: String?,
        accountID: String?,
    ): PlayEngine {
        val playGame = game.toPlayGame(isPreview = isPreview)
        val deviceDocs = MemoryDocumentStore()
        val solo = MemorySoloSaveStore()
        val playService = service(playGame, sessionID)
        val session = GameSession(playGame, playService, deviceDocs, solo)
        return PlayEngine(game = playGame, session = session, service = playService)
    }

    override suspend fun prefetch(game: Game) {
        runCatching { downloadAndVerify(game, isPreview = false) }
    }

    override suspend fun size(game: Game): Long? = cache[cacheKey(game)]?.size?.toLong()

    override suspend fun remove(game: Game): Boolean = cache.remove(cacheKey(game)) != null

    private fun cacheKey(game: Game): String = "${game.id}@${game.version}"

    private suspend fun downloadAndVerify(
        game: Game,
        isPreview: Boolean,
    ): IosGameDocument {
        val key = cacheKey(game)
        val cached = cache[key]
        if (cached != null) {
            return IosGameDocument(html = cached.decodeToString(), title = game.title)
        }
        val pageUrl = game.pageUrl?.takeIf(String::isNotBlank)
        if (pageUrl != null) {
            val url = NSURL.URLWithString(pageUrl)
            val data = url?.let { NSData.dataWithContentsOfURL(it) }
            if (data != null && data.length.toInt() > 0) {
                val bytes = data.toByteArray()
                val expectedSha = game.sha256.trim().lowercase()
                if (expectedSha.isNotEmpty() && expectedSha.length == 64) {
                    val actual = sha256Hex(bytes)
                    if (actual != expectedSha) {
                        throw PlayFailureException(PlayFailure.Service)
                    }
                }
                cache[key] = bytes
                return IosGameDocument(html = bytes.decodeToString(), title = game.title)
            }
        }
        throw PlayFailureException(PlayFailure.Service)
    }
}

private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len <= 0) return ByteArray(0)
    val out = ByteArray(len)
    out.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length) }
    return out
}

private fun sha256Hex(bytes: ByteArray): String {
    val digest = ByteArray(CC_SHA256_DIGEST_LENGTH)
    bytes.usePinned { inPinned ->
        digest.usePinned { outPinned ->
            CC_SHA256(
                if (bytes.isEmpty()) null else inPinned.addressOf(0),
                bytes.size.toUInt(),
                outPinned.addressOf(0).reinterpret(),
            )
        }
    }
    return buildString(digest.size * 2) {
        for (b in digest) {
            val v = b.toInt() and 0xFF
            append("0123456789abcdef"[v ushr 4])
            append("0123456789abcdef"[v and 0x0F])
        }
    }
}

private class MemorySoloSaveStore : SoloSaveStore {
    private var saved: RawJSON? = null

    override suspend fun load(): RawJSON? = saved

    override suspend fun store(save: RawJSON) {
        saved = save
    }

    override suspend fun clear() {
        saved = null
    }
}

private class MemoryDocumentStore : DocumentStore {
    private val map = linkedMapOf<String, StoredDocument>()
    private var revCounter = 0

    override suspend fun list(): List<DocumentMeta> = map.values.map { it.meta }

    override suspend fun get(key: String): StoredDocument? = map[key]

    override suspend fun set(
        key: String,
        value: RawJSON,
        revision: String?,
    ): DocumentMeta {
        val current = map[key]
        if (current != null && current.meta.revision != revision) {
            throw PlayError("conflict")
        }
        revCounter += 1
        val meta =
            DocumentMeta(
                key = key,
                revision = revCounter.toString(),
                bytes = value.toString().encodeToByteArray().size,
                updatedAt = NSISO8601DateFormatter().stringFromDate(NSDate()),
            )
        map[key] = StoredDocument(meta, value)
        return meta
    }

    override suspend fun delete(
        key: String,
        revision: String,
    ) {
        val current = map[key] ?: return
        if (current.meta.revision != revision) throw PlayError("conflict")
        map.remove(key)
    }
}

private class IosPlayServices(
    private val addresses: PlayAddresses,
    private val account: PlayAccount,
) {
    private val session: NSURLSession by lazy {
        val config =
            NSURLSessionConfiguration.ephemeralSessionConfiguration().apply {
                HTTPShouldSetCookies = false
                URLCache = null
                timeoutIntervalForRequest = 8.0
                timeoutIntervalForResource = 8.0
            }
        NSURLSession.sessionWithConfiguration(config)
    }

    private val environment by lazy {
        PlayEnvironment(
            transport = IosPlayTransport(session),
            dialer = IosPlaySocketDialer(session),
        )
    }

    fun service(
        game: PlayGame,
        sessionID: String?,
    ): PlayService = PlayClient(game, addresses.api, sessionID, account, environment)
}

private class IosPlayTransport(
    private val session: NSURLSession,
) : PlayTransport {
    override suspend fun send(request: HTTPRequest): HTTPResponse =
        suspendCancellableCoroutine { cont ->
            val url =
                NSURL.URLWithString(request.url)
                    ?: run {
                        cont.resumeWithException(PlayError("invalid_endpoint"))
                        return@suspendCancellableCoroutine
                    }
            val req =
                NSMutableURLRequest.requestWithURL(
                    URL = url,
                    cachePolicy = NSURLRequestReloadIgnoringLocalCacheData,
                    timeoutInterval = 8.0,
                ).apply {
                    setHTTPMethod(request.method)
                    request.headers.forEach { (k, v) -> setValue(v, forHTTPHeaderField = k) }
                    request.body?.let { bodyText ->
                        val bodyData = NSString.create(string = bodyText).dataUsingEncoding(NSUTF8StringEncoding)
                        setHTTPBody(bodyData)
                    }
                }
            val task =
                session.dataTaskWithRequest(req) { data, response, error ->
                    if (!cont.isActive) return@dataTaskWithRequest
                    if (error != null) {
                        val code = error.code
                        val mapped = if (code == -1001L) PlayError.timeout else PlayError.offline
                        cont.resumeWithException(mapped)
                        return@dataTaskWithRequest
                    }
                    val http = response as? NSHTTPURLResponse
                    if (http == null) {
                        cont.resumeWithException(PlayError.serviceUnavailable)
                        return@dataTaskWithRequest
                    }
                    val bytes = data?.toByteArray() ?: ByteArray(0)
                    val setCookie =
                        http.allHeaderFields.entries
                            .firstOrNull { (it.key as? String)?.equals("Set-Cookie", ignoreCase = true) == true }
                            ?.value as? String
                    cont.resume(
                        HTTPResponse(
                            status = http.statusCode.toInt(),
                            body = bytes.decodeToString(),
                            setCookie = setCookie?.takeIf(String::isNotEmpty),
                        ),
                    )
                }
            cont.invokeOnCancellation { task.cancel() }
            task.resume()
        }
}

private class IosPlaySocketDialer(
    private val session: NSURLSession,
) : PlaySocketDialer {
    override fun dial(
        url: String,
        subprotocol: String?,
    ): PlaySocket {
        val nsUrl = NSURL.URLWithString(url) ?: return ClosedPlaySocket()
        val req =
            NSMutableURLRequest.requestWithURL(nsUrl).apply {
                if (!subprotocol.isNullOrBlank()) {
                    setValue(subprotocol, forHTTPHeaderField = "Sec-WebSocket-Protocol")
                }
            }
        val task = session.webSocketTaskWithRequest(req)
        return IosPlaySocket(task)
    }
}

private class ClosedPlaySocket : PlaySocket {
    private val channel =
        Channel<SocketEvent>(Channel.BUFFERED).apply {
            trySend(SocketEvent.Closed(1006, "invalid_url"))
            close()
        }

    override val events: ReceiveChannel<SocketEvent> = channel
    override val bufferedBytes: Int = 0

    override fun send(text: String) = Unit

    override fun send(bytes: ByteArray) = Unit

    override fun ping(answer: (Boolean) -> Unit) = answer(false)

    override fun close(
        code: Int,
        reason: String,
    ) = Unit
}

private class IosPlaySocket(
    private val task: NSURLSessionWebSocketTask,
) : PlaySocket {
    private val channel = Channel<SocketEvent>(Channel.UNLIMITED)
    private var closed = false
    override val events: ReceiveChannel<SocketEvent> = channel
    override val bufferedBytes: Int = 0

    init {
        task.resume()
        channel.trySend(SocketEvent.Opened)
        receiveNext()
    }

    private fun receiveNext() {
        if (closed) return
        task.receiveMessageWithCompletionHandler { message, error ->
            if (closed) return@receiveMessageWithCompletionHandler
            if (error != null) {
                finish(1006, error.localizedDescription)
                return@receiveMessageWithCompletionHandler
            }
            if (message != null) {
                when (message.type) {
                    NSURLSessionWebSocketMessageTypeString ->
                        message.string?.let { channel.trySend(SocketEvent.Text(it)) }
                    NSURLSessionWebSocketMessageTypeData ->
                        message.data?.toByteArray()?.let { channel.trySend(SocketEvent.Binary(it)) }
                    else -> Unit
                }
            }
            receiveNext()
        }
    }

    override fun send(text: String) {
        if (closed) return
        task.sendMessage(NSURLSessionWebSocketMessage(string = text)) { error ->
            if (error != null) finish(1006, error.localizedDescription)
        }
    }

    override fun send(bytes: ByteArray) {
        if (closed) return
        val data =
            bytes.usePinned { pinned ->
                NSData.create(
                    bytes = if (bytes.isEmpty()) null else pinned.addressOf(0),
                    length = bytes.size.toULong(),
                )
            }
        task.sendMessage(NSURLSessionWebSocketMessage(data = data)) { error ->
            if (error != null) finish(1006, error.localizedDescription)
        }
    }

    override fun ping(answer: (Boolean) -> Unit) {
        if (closed) {
            answer(false)
            return
        }
        task.sendPingWithPongReceiveHandler { error ->
            answer(error == null && !closed)
        }
    }

    override fun close(
        code: Int,
        reason: String,
    ) {
        if (closed) return
        closed = true
        val reasonData = reason.takeIf(String::isNotEmpty)?.let { NSString.create(string = it).dataUsingEncoding(NSUTF8StringEncoding) }
        task.cancelWithCloseCode(
            closeCode = if (code == 1000) NSURLSessionWebSocketCloseCodeNormalClosure else code.toLong(),
            reason = reasonData,
        )
        channel.close()
    }

    private fun finish(
        code: Int,
        reason: String,
    ) {
        if (closed) return
        closed = true
        channel.trySend(SocketEvent.Closed(code, reason))
        channel.close()
    }
}
