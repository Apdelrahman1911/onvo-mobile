package me.onvo.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertIs
import me.onvo.domain.feature.messaging.InboxSenderHint
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.messaging.InboxTab

/**
 * Locks the onvo-new-api (`/v3`) inbox contract: `GET /v3/posts/inbox` returns a cursor-paginated
 * `{ data:{ items: MessageDto[], next_cursor, has_more } }` page. Each inbound message maps to a
 * domain [me.onvo.domain.feature.messaging.Conversation] card; anonymous senders carry no `author`
 * block. Raw `sender_vuse` is never displayed; only server-authorized sender hints are surfaced.
 * This guards privacy, mapping, read receipts and opaque-cursor load-more.
 */
class InboxParseTest {
    private fun client(
        cap: Captured,
        responseJson: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): HttpClient {
        val engine =
            MockEngine { request ->
                cap.requests++
                cap.method = request.method.value
                cap.body = (request.body as? TextContent)?.text.orEmpty()
                cap.path = request.url.encodedPath
                cap.query = request.url.encodedQuery
                respond(content = responseJson, status = status, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }
        return HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            defaultRequest {
                url("http://test.local/")
                contentType(ContentType.Application.Json)
            }
        }
    }

    private class Captured {
        var requests = 0
        var method = ""
        var body = ""
        var path: String = ""
        var query: String = ""
    }

    private val page =
        """
        {"data":{"items":[
          {"id":"123","body":"hi there","is_anonymous":false,"is_seen":false,
           "media_type":null,"created_at":"2026-06-18T10:00:00Z",
           "author":{"id":"42818","username":"@alice","display_name":"Alice","avatar_url":"https://cdn.onvo.me/p/a.jpg","is_verified":true}},
          {"id":"124","body":"anon q","is_anonymous":true,"is_seen":true,"sender_vuse":"guest-vuse",
           "created_at":"2026-06-18T09:00:00Z","author":null}
        ],"next_cursor":"CURSOR_OLD","has_more":true}}
        """.trimIndent()

    @Test
    fun parsesInboxPageIntoConversations() = runTest {
        val cap = Captured()
        val repo = MessagingRepositoryImpl(client(cap, page))

        val bucket = (repo.fetchInbox(InboxTab.Inbox, PageCursor.FirstPage) as AppResult.Success).value
        assertTrue(cap.path.endsWith("posts/inbox"), "inbox hits posts/inbox, got ${cap.path}")
        assertEquals(2, bucket.conversations.size)

        val first = bucket.conversations[0]
        assertEquals("123", first.id)
        assertEquals("42818", first.otherUserId)
        assertEquals("alice", first.otherUsername, "leading @ stripped")
        assertEquals("hi there", first.lastMessage?.text)
        assertEquals(1, first.unreadCount, "unseen => unread")
        assertTrue(first.otherIsVerified)

        // Anonymous sender: no raw moderation alias appears in the display identity.
        val second = bucket.conversations[1]
        assertEquals("ONVO Guest", second.otherFullName)
        assertTrue(second.isAnonymous)
        assertNull(second.senderHint, "No hint means no alias-based fallback")
        assertEquals(0, second.unreadCount, "is_seen => no unread")

        assertTrue(bucket.hasMore)
    }

    @Test
    fun loadMoreSendsOpaqueCursor() = runTest {
        val cap = Captured()
        val repo = MessagingRepositoryImpl(client(cap, page))

        val bucket = (repo.fetchInbox(InboxTab.Inbox, PageCursor.FirstPage) as AppResult.Success).value
        assertTrue(cap.query.isEmpty() || !cap.query.contains("cursor="), "first page must NOT send a cursor")
        val cursor = bucket.nextCursor as PageCursor.IdRange
        assertEquals("CURSOR_OLD", cursor.lastId, "opaque next_cursor stashed in IdRange.lastId")

        repo.fetchInbox(InboxTab.Inbox, cursor)
        assertTrue(cap.query.contains("cursor=CURSOR_OLD"), "load-more must send the opaque cursor, got ${cap.query}")
    }

    @Test
    fun sentTabHitsPostsSentAndIsFromMe() = runTest {
        val cap = Captured()
        val repo = MessagingRepositoryImpl(client(cap, page))

        val bucket = (repo.fetchInbox(InboxTab.Sent, PageCursor.FirstPage) as AppResult.Success).value
        assertTrue(cap.path.endsWith("posts/sent"), "Sent tab hits posts/sent, got ${cap.path}")
        val firstSnippet = bucket.conversations.first().lastMessage
        assertTrue(firstSnippet?.isFromMe == true, "Sent tab => isFromMe")
        assertTrue(bucket.conversations.all { it.unreadCount == 0 && it.senderHint == null })
    }

    @Test
    fun emptyPageIsASuccessfulEmptyBucket() = runTest {
        val cap = Captured()
        val repo = MessagingRepositoryImpl(client(cap, """{"data":{"items":[],"next_cursor":null,"has_more":false}}"""))
        val bucket = (repo.fetchInbox(InboxTab.Inbox, PageCursor.FirstPage) as AppResult.Success).value
        assertEquals(0, bucket.conversations.size)
        assertEquals(false, bucket.hasMore)
    }
    @Test
    fun onlyServerAuthorizedRecipientHintIsExposedForAnonymousQuestions() = runTest {
        val json = """{"data":{"items":[
          {"id":"1","is_anonymous":true,"sender_vuse":"private-alias","sender_hint":{"state":"locked"},
           "author":{"id":"secret","username":"private-name","display_name":"Private","avatar_url":"private.jpg","is_verified":true}},
          {"id":"2","is_anonymous":true,"sender_vuse":"different-private-alias",
           "sender_hint":{"state":"revealed","id":"A123","country":"SA","device":"Android"}},
          {"id":"3","is_anonymous":true,"sender_hint":{"state":"unknown","id":"hidden"}},
          {"id":"4","is_anonymous":false,"sender_hint":{"state":"revealed","id":"should-not-show"}}
        ],"has_more":false}}"""
        val repo = MessagingRepositoryImpl(client(Captured(), json))
        val rows = (repo.fetchInbox(InboxTab.Inbox, PageCursor.FirstPage) as AppResult.Success).value.conversations
        assertEquals(InboxSenderHint.Locked, rows[0].senderHint)
        assertEquals("ONVO Guest", rows[0].otherFullName)
        assertEquals("", rows[0].otherUserId)
        assertEquals("", rows[0].otherUsername)
        assertNull(rows[0].otherAvatarUrl)
        assertFalse(rows[0].otherIsVerified)
        assertEquals(InboxSenderHint.Revealed("A123", "SA", "Android"), rows[1].senderHint)
        assertNull(rows[2].senderHint)
        assertNull(rows[3].senderHint)
        val sent = (repo.fetchInbox(InboxTab.Sent, PageCursor.FirstPage) as AppResult.Success).value
        assertTrue(sent.conversations.all { it.senderHint == null && it.unreadCount == 0 })
    }

    @Test
    fun seenReceiptPostsDeduplicatedNumericIdsAndRequiresConfirmation() = runTest {
        val cap = Captured()
        val repo = MessagingRepositoryImpl(client(cap, """{"data":{"affected":2}}"""))
        assertIs<AppResult.Success<Unit>>(repo.markSeen(listOf("123", "124", "123")))
        assertEquals("POST", cap.method)
        assertTrue(cap.path.endsWith("messages/seen"))
        assertEquals("""{"ids":[123,124]}""", cap.body)
        assertEquals(1, cap.requests)
    }

    @Test
    fun rejectedOrMissingSeenConfirmationIsNotSuccess() = runTest {
        for ((json, status) in listOf(
            """{"error":{"code":"unauthorized"}}""" to HttpStatusCode.Unauthorized,
            """{"error":{"code":"rate_limited"}}""" to HttpStatusCode.TooManyRequests,
            """{"data":{"affected":0}}""" to HttpStatusCode.OK,
            """{"data":null}""" to HttpStatusCode.OK,
            "{}" to HttpStatusCode.OK,
            "not json" to HttpStatusCode.OK,
            "" to HttpStatusCode.OK,
        )) {
            val repo = MessagingRepositoryImpl(client(Captured(), json, status))
            assertIs<AppResult.Failure<*>>(repo.markSeen(listOf("123")), "Must keep unread for $status / $json")
        }
    }

    @Test
    fun invalidSeenIdsNeverSendZeroOrAnUnboundedBatch() = runTest {
        val cap = Captured()
        val repo = MessagingRepositoryImpl(client(cap, """{"data":{"affected":1}}"""))
        for (ids in listOf(listOf("oops"), listOf("0"), listOf("-1"), (1..201).map { it.toString() })) {
            assertIs<AppResult.Failure<*>>(repo.markSeen(ids))
        }
        assertIs<AppResult.Success<Unit>>(repo.markSeen(emptyList()))
        assertEquals(0, cap.requests)
    }

}
