package me.onvo.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.onvo.core.result.AppResult
import me.onvo.data.config.LocalBackend
import me.onvo.data.config.StaticBaseUrlProvider
import me.onvo.domain.common.FeedSource
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.feed.PostVisibility
import me.onvo.domain.feature.media.UploadedMedia
import me.onvo.platform.storage.LocalFileReader

class V3ParityTest {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private fun client(handler: suspend io.ktor.client.engine.mock.MockRequestHandleScope.(io.ktor.client.request.HttpRequestData) -> io.ktor.client.request.HttpResponseData) =
        HttpClient(MockEngine(handler)) { install(ContentNegotiation) { json(json) }; defaultRequest { url("https://api.test/v3/"); contentType(ContentType.Application.Json) } }
    private fun row(id: String, extras: String = "") = """{"id":"$id","post_id":"10","body":"body","author":{"id":"2","username":"you"}$extras}"""
    private val root get() = row("20", """, "counts":{"views":0},"visibility":"private"""")

    @Test fun private_conversations_use_dm_endpoints_and_never_publish_questions() = runTest {
        val message = """{"id":"31","sender_id":"2","recipient_id":"1","body":"hello","is_seen":false}"""
        val http = client { req ->
            val response = when (req.url.encodedPath) {
                "/v3/dms" -> if (req.method.value == "GET") {
                    """{"items":[{"peer":{"id":"2","username":"sam","display_name":"Sam Smith"},"last_message":$message}],"has_more":true,"next_cursor":"older"}"""
                } else {
                    val body = json.parseToJsonElement((req.body as TextContent).text).jsonObject
                    assertEquals("2",body["recipient_id"].toString())
                    assertEquals("private",body["body"]!!.jsonPrimitive.content)
                    """{"id":"32"}"""
                }
                "/v3/dms/2" -> """{"items":[$message]}"""
                "/v3/dms/2/read" -> """{"read":1}"""
                else -> error("Unexpected route")
            }
            respond("""{"data":$response}""", headers = headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val repo = MessagingRepositoryImpl(http)
        val page = (repo.conversations(PageCursor.FirstPage) as AppResult.Success).value
        assertEquals("Sam Smith",page.items.single().displayName)
        assertTrue(page.items.single().unread)
        assertEquals(PageCursor.IdRange(lastId = "older"), page.nextCursor)
        val rows = (repo.fetchConversation("2", PageCursor.FirstPage) as AppResult.Success).value.items
        assertFalse(rows.single().isFromMe)
        assertIs<AppResult.Success<*>>(repo.readConversation("2"))
        assertEquals("32",(repo.sendPrivateMessage("2","private") as AppResult.Success).value)
        assertIs<AppResult.Failure<*>>(repo.sendPrivateMessage("bad","text"))
        http.close()
    }

    @Test fun explicit_root_marker_takes_priority_over_counts_and_message_order() = runTest {
        val comment = row("21", """, "is_root":false, "counts":{"views":0}""")
        val post = row("20", """, "is_root":true""")
        val http = client { respond("""{"data":[$comment,$post]}""", headers = headersOf(HttpHeaders.ContentType,"application/json")) }
        val thread = assertIs<AppResult.Success<*>>(FeedRepositoryImpl(http).fetchThread("21", "10")).value as me.onvo.domain.feature.feed.PostThread
        assertEquals("20", thread.root.id)
        assertEquals(null, thread.root.question)
        assertEquals("21", thread.replies.single().id)
        http.close()
    }

    @Test fun canonical_thread_never_promotes_parentless_comment_or_named_question() = runTest {
        val question = row("19", """, "is_reply":false""")
        val rootWithQuestion = row("20", """, "counts":{"views":3},"parent_message_id":"19","question":{"id":"19","body":"question","author":{"id":"4","username":"named"}}""")
        val orphanComment = row("21", """, "parent_message_id":null""")
        val http = client { respond("""{"data":[$question,$rootWithQuestion,$orphanComment]}""", headers = headersOf(HttpHeaders.ContentType,"application/json")) }
        val thread = assertIs<AppResult.Success<*>>(FeedRepositoryImpl(http).fetchThread("21", "10")).value as me.onvo.domain.feature.feed.PostThread
        assertEquals("20", thread.root.id)
        assertEquals("19", thread.root.question?.id)
        assertEquals(listOf("21"), thread.replies.map { it.id })
        assertFalse(thread.replies.single().isRoot)
        assertEquals(3, thread.root.engagement.viewCount)
        http.close()
    }

    @Test fun feed_preserves_audience_repost_activity_quote_image_and_server_context() = runTest {
        val item = row("20", """, "counts":{"views":0},"visibility":"private","reposted_by":{"id":"7","username":"reposter"},"reposted_at":"2026-09-01T00:00:00Z","quote_message_id":"11","quote":{"id":"11","post_id":"8","body":"photo","media_type":"image/jpeg","media_url":"https://picsum.photos/1","author":{"id":"9","username":"source"}}""")
        val http = client { request ->
            assertEquals("true", request.url.parameters["refresh"])
            respond("""{"data":{"items":[$item],"next_cursor":"opaque","has_more":true,"feed_source":"trending","has_following":true}}""", headers = headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val page = assertIs<AppResult.Success<me.onvo.domain.common.PagedResult<me.onvo.domain.feature.feed.Post>>>(FeedRepositoryImpl(http).fetchTimeline(PageCursor.FirstPage, true)).value
        assertEquals(FeedSource.Trending, page.feedSource); assertEquals(true, page.hasFollowing)
        val post = page.items.single()
        assertTrue(post.isRoot); assertEquals(PostVisibility.Private,post.visibility)
        assertEquals("7",post.repostedBy?.id); assertNotNull(post.repostedAt)
        val source = assertIs<PostContent.Repost>(post.content).originalPost
        assertEquals("8",source.threadId)
        assertEquals("https://picsum.photos/1",assertIs<PostContent.Media>(source.content).media.single().url)
        http.close()
    }

    @Test fun inaccessible_quote_does_not_reconstruct_original_content() = runTest {
        val post = json.decodeFromString(MessageDtoV3.serializer(),row("20",""", "counts":{"views":0},"quote_message_id":"11","quote":null""")).toPost()!!
        assertIs<PostContent.Text>(post.content)
    }

    @Test fun image_only_private_publish_preserves_upload_id_and_committed_success_when_read_fails() = runTest {
        var writes = 0
        val http = client { req ->
            if (req.method.value == "POST") {
                writes++
                val body = Json.parseToJsonElement((req.body as TextContent).text).jsonObject
                assertEquals("private",body["visibility"]?.jsonPrimitive?.content)
                assertEquals("image/png",body["media_type"]?.jsonPrimitive?.content)
                assertEquals("saved-image",body["media_upload_id"]?.jsonPrimitive?.content)
                respond("""{"data":{"post_id":"10","message_id":"20"}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
            } else respond("""{"error":{"code":"service_unavailable"}}""",HttpStatusCode.ServiceUnavailable,headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val created = assertIs<AppResult.Success<me.onvo.domain.feature.feed.Post>>(FeedRepositoryImpl(http).createPost(PostContent.Text(""),PostVisibility.Private,UploadedMedia("image/png","https://cdn.test/image.png","saved-image"))).value
        assertEquals(1,writes);assertEquals("20",created.id);assertEquals("10",created.threadId);assertEquals(PostVisibility.Private,created.visibility)
        http.close()
    }

    @Test fun comment_drawing_nested_anonymous_request_and_response_keep_media() = runTest {
        val http = client { req ->
            assertEquals("/v3/posts/10/replies",req.url.encodedPath)
            val body = Json.parseToJsonElement((req.body as TextContent).text).jsonObject
            assertEquals("20",body["parent_message_id"]?.jsonPrimitive?.content)
            assertEquals("true",body["is_anonymous"]?.jsonPrimitive?.content)
            assertEquals("draw",body["media_type"]?.jsonPrimitive?.content)
            assertEquals("upload1",body["media_upload_id"]?.jsonPrimitive?.content)
            respond("""{"data":${row("21",""", "parent_message_id":"20","is_anonymous":true,"media_type":"draw","media_url":"https://cdn.test/d.png"""")}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val saved = assertIs<AppResult.Success<me.onvo.domain.feature.feed.Post>>(MessagingRepositoryImpl(http).createComment("10","20",PostContent.Text(""),true,UploadedMedia("draw","https://cdn.test/d.png","upload1"))).value
        assertFalse(saved.isRoot);assertTrue(saved.isAnonymous);assertIs<PostContent.Drawing>(saved.content)
        assertEquals("20", saved.replyToId); assertEquals("10", saved.threadId)
        http.close()
    }

    @Test fun own_comments_have_private_cursor_endpoint_without_account_selector() = runTest {
        val http = client { req ->
            assertEquals("/v3/posts/comments",req.url.encodedPath)
            assertEquals("next",req.url.parameters["cursor"])
            assertNull(req.url.parameters["user_id"])
            respond("""{"data":{"items":[${row("21")}],"next_cursor":null,"has_more":false}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val page = assertIs<AppResult.Success<me.onvo.domain.common.PagedResult<me.onvo.domain.feature.feed.Post>>>(FeedRepositoryImpl(http).fetchOwnComments(PageCursor.IdRange(lastId="next"))).value
        assertFalse(page.items.single().isRoot);assertEquals("10",page.items.single().threadId)
        http.close()
    }

    @Test fun impressions_use_the_event_sink_with_distinct_numeric_message_ids() = runTest {
        var calls = 0
        val http = client { req ->
            calls++
            assertEquals("/v3/feed/events", req.url.encodedPath)
            assertEquals("POST", req.method.value)
            assertEquals("""{"events":[{"id":20,"type":"impression"},{"id":21,"type":"impression"}]}""",
                (req.body as TextContent).text)
            respond("""{"data":{"recorded":2}}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val repo = FeedRepositoryImpl(http)
        assertIs<AppResult.Success<*>>(repo.recordViews(listOf("20", "20", "21", "bad")))
        assertIs<AppResult.Failure<*>>(repo.recordViews((1..51).map { it.toString() }))
        assertEquals(1, calls)
        http.close()
    }

    @Test fun png_upload_uses_the_permit_matching_each_publication_kind() = runTest {
        val png = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10) + ByteArray(32)
        var expectedKind = "message_media"
        val http = client { req ->
            val response = when (req.url.encodedPath) {
                "/v3/uploads/permit" -> {
                    assertTrue((req.body as TextContent).text.contains(expectedKind))
                    """{"data":{"upload_url":"https://cdn.test/upload","upload_token":"permit"}}"""
                }
                "/upload" -> {
                    assertEquals("cdn.test", req.url.host)
                    assertEquals("Bearer permit", req.headers[HttpHeaders.Authorization])
                    """{"success":true,"url":"https://cdn.test/image.png","file_id":"file-1"}"""
                }
                else -> error("Unexpected upload route: ${req.url.encodedPath}")
            }
            respond(response, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        try {
            for (drawing in listOf(false, true)) {
                val saved = assertIs<AppResult.Success<UploadedMedia>>(uploadPngMedia(http, png, drawing)).value
                assertEquals(if (drawing) "draw" else "image/png", saved.mediaType)
                assertEquals("file-1", saved.mediaUploadId)
            }
            expectedKind = "reply_media"
            assertIs<AppResult.Success<UploadedMedia>>(uploadPngMedia(http, png, isDrawing = true, forReply = true))
            assertIs<AppResult.Failure<*>>(uploadPngMedia(http, byteArrayOf(1, 2), true))
        } finally {
            http.close()
        }
    }

    @Test fun download_saved_image_reauthorizes_and_rejects_non_image_content() = runTest {
        val http=client { req ->
            assertEquals("/v3/messages/20/media/download",req.url.encodedPath)
            respond("<html>error</html>",headers=headersOf(HttpHeaders.ContentType,"text/html"))
        }
        val repo=MediaRepositoryImpl(http,StaticBaseUrlProvider(LocalBackend.forHost("localhost")),LocalFileReader())
        assertIs<AppResult.Failure<*>>(repo.downloadImage("20"));http.close()
    }
    @Test fun acceptedUploadPollsTheOriginalOperationWithoutSendingImageAgain() = runTest {
        var uploads = 0
        var checks = 0
        val http = client { req ->
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            when (req.url.encodedPath) {
                "/v3/uploads/permit" -> {
                    val file = Json.parseToJsonElement((req.body as TextContent).text).jsonObject.getValue("file").jsonObject
                    assertEquals("3", file.getValue("size").jsonPrimitive.content)
                    assertEquals("image/jpeg", file.getValue("mime").jsonPrimitive.content)
                    respond("""{"data":{"upload_id":"job","upload_url":"https://cdn.test/upload","upload_token":"permit"}}""", headers = json)
                }
                "/upload" -> {
                    uploads++
                    respond("", status = HttpStatusCode.Accepted)
                }
                "/v3/uploads/status/job" -> {
                    checks++
                    respond(if (checks == 1) """{"data":{"ready":false}}""" else
                        """{"data":{"ready":true,"file_id":"finished","url":"https://cdn.test/file.jpg"}}""", headers = json)
                }
                else -> error("Unexpected upload route")
            }
        }
        try {
            val result = uploadPermitMedia(http, byteArrayOf(1, 2, 3), "avatar", "image/jpeg")
            assertEquals("finished", assertIs<AppResult.Success<UploadedMedia>>(result).value.mediaUploadId)
            assertEquals(1, uploads)
            assertEquals(2, checks)
        } finally {
            http.close()
        }
    }

    @Test fun cdn_upload_uses_scoped_permit_multipart_and_retains_numeric_file_id() = runTest {
        var uploads=0
        val http=client { req ->
            if(req.url.encodedPath.endsWith("uploads/permit")) {
                assertEquals("story",Json.parseToJsonElement((req.body as TextContent).text).jsonObject["kind"]?.jsonPrimitive?.content)
                respond("""{"data":{"upload_url":"https://cdn.test/upload","upload_token":"limited"}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
            } else {
                uploads++;assertEquals("Bearer limited",req.headers[HttpHeaders.Authorization])
                assertTrue(req.body.contentType.toString().startsWith("multipart/form-data"))
                respond("""{"success":true,"url":"https://cdn.test/saved.png","file_id":456}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
            }
        }
        val saved=assertIs<AppResult.Success<UploadedMedia>>(uploadPermitMedia(http,byteArrayOf(1,2,3),"story","image/png")).value
        assertEquals("456",saved.mediaUploadId);assertEquals(1,uploads);http.close()
    }

    @Test fun malformed_upload_destination_is_rejected_before_sending_bytes() = runTest {
        var calls=0
        val http=client {
            calls++;respond("""{"data":{"upload_url":"http://localhost/upload","upload_token":"limited"}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
        }
        assertIs<AppResult.Failure<*>>(uploadPermitMedia(http,byteArrayOf(1,2,3),"avatar","image/png"))
        assertEquals(1,calls);http.close()
    }

}
