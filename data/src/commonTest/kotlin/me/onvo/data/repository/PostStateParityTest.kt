package me.onvo.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.feed.*

@OptIn(ExperimentalCoroutinesApi::class)
class PostStateParityTest {
    private val parser=Json { ignoreUnknownKeys=true }
    private fun post(id:String="20",extra:String="")=parser.decodeFromString(MessageDtoV3.serializer(),"""{"id":"$id","post_id":"10","body":"saved","author":{"id":"2","username":"you"},"counts":{"views":0},"viewer":{"liked":false}$extra}""").toPost()!!
    private fun dispatchers(d:CoroutineDispatcher)=object:DispatcherProvider { override val main=d;override val io=d;override val default=d;override val unconfined=d }
    private fun TestScope.client(handler:suspend io.ktor.client.engine.mock.MockRequestHandleScope.(io.ktor.client.request.HttpRequestData)->io.ktor.client.request.HttpResponseData)=HttpClient(MockEngine(MockEngineConfig().apply {
        // runCurrent/advanceUntilIdle must also drive HTTP work, not race a real IO dispatcher.
        dispatcher = StandardTestDispatcher(testScheduler)
        addHandler(handler)
    })) {
        install(ContentNegotiation){json(parser)};defaultRequest{url("https://api.test/v3/");contentType(ContentType.Application.Json)}
    }
    @Test fun duplicate_repost_has_one_request_and_late_session_result_cannot_repopulate_cache()=runTest {
        val gate=CompletableDeferred<Unit>();var requests=0
        val http=client { requests++;gate.await();respond("""{"data":{"reposted":true}}""",headers=headersOf(HttpHeaders.ContentType,"application/json")) }
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(post()))
        launch{store.toggleRepost("20")};runCurrent()
        launch{store.toggleRepost("20")};runCurrent()
        assertEquals(1,requests);assertEquals(1,store.posts.value.getValue("20").engagement.repostCount)
        val old=store.sessionVersion;store.clearSession();gate.complete(Unit);advanceUntilIdle()
        store.seed(listOf(post()),old)
        assertTrue(store.posts.value.isEmpty());http.close()
    }
    @Test fun failed_like_does_not_rollback_confirmed_private_audience_or_other_fields()=runTest {
        val gate=CompletableDeferred<Unit>()
        val http=client { req ->
            if(req.url.encodedPath.endsWith("/visibility")) respond("""{"data":{"post_id":"10","visibility":"private"}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
            else {gate.await();respond("""{"error":{"code":"service_unavailable"}}""",HttpStatusCode.ServiceUnavailable,headersOf(HttpHeaders.ContentType,"application/json"))}
        }
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        try {
            store.seed(listOf(post()))
            val like=async { store.toggleLike("20") }
            runCurrent()
            assertTrue(store.posts.value.getValue("20").viewerActions.liked)
            assertIs<AppResult.Success<Unit>>(store.setVisibility("10",PostVisibility.Private))
            assertEquals(PostVisibility.Private,store.posts.value.getValue("20").visibility)
            assertFalse(like.isCompleted,"The failed like must settle after visibility is confirmed")

            gate.complete(Unit)
            assertIs<AppResult.Failure<AppError>>(like.await())
            val current=store.posts.value.getValue("20")
            assertEquals(PostVisibility.Private,current.visibility);assertFalse(current.viewerActions.liked);assertEquals("saved",assertIs<PostContent.Text>(current.content).text)
        } finally { http.close() }
    }
    @Test fun comments_and_restricted_posts_cannot_start_pure_repost()=runTest {
        var requests=0
        val http=client{requests++;respond("{}",headers=headersOf(HttpHeaders.ContentType,"application/json"))}
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(post().copy(isRoot=false),post("21").copy(visibility=PostVisibility.Private),post("22").copy(visibility=PostVisibility.Followers)))
        listOf("20","21","22").forEach{store.toggleRepost(it)}
        assertEquals(0,requests);http.close()
    }
    @Test fun confirmed_private_change_updates_comments_and_drops_source_quote_preview()=runTest {
        val http=client{respond("""{"data":{"post_id":"10","visibility":"private"}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))}
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        val quote=post("30").copy(threadId="12",content=PostContent.Repost("quote",PostPreview("20","you","source",threadId="10",content=PostContent.Drawing(null,"https://cdn.test/a.png"))))
        store.seed(listOf(post(),post("21").copy(isRoot=false),quote))
        store.setVisibility("10",PostVisibility.Private)
        assertEquals(PostVisibility.Private,store.posts.value.getValue("21").visibility)
        assertIs<PostContent.Text>(store.posts.value.getValue("30").content)
        assertEquals(PostVisibility.Public,store.posts.value.getValue("30").visibility)
        http.close()
    }
    @Test fun confirmed_nested_comment_increments_only_direct_parent_once_preserving_other_fields()=runTest {
        val http=client { error("Publishing a confirmed comment does not make another request") }
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        val root=post().copy(visibility=PostVisibility.Private,question=post("question").copy(isRoot=false),engagement=PostEngagement(4,5,6,7,8))
        val parent=post("21").copy(isRoot=false,replyToId="20",visibility=PostVisibility.Private,engagement=PostEngagement(3,2,1,4,0),viewerActions=ViewerActions(true,true,false,false))
        val child=post("22").copy(isRoot=false,replyToId="21",isAnonymous=true,visibility=PostVisibility.Public)
        store.seed(listOf(root,parent))

        store.publish(child)
        store.publish(child)

        assertEquals(root,store.posts.value.getValue("20"),"nested children do not increment the canonical root's direct count")
        val updated=store.posts.value.getValue("21")
        assertEquals(parent.engagement.copy(replyCount=3),updated.engagement)
        assertEquals(parent.viewerActions,updated.viewerActions)
        assertEquals(PostVisibility.Private,updated.visibility)
        assertEquals("21",store.posts.value.getValue("22").replyToId)
        assertTrue(store.posts.value.getValue("22").isAnonymous)
        assertEquals(PostVisibility.Private,store.posts.value.getValue("22").visibility,"a late public response must not undo known thread privacy")
        http.close()
    }

    @Test fun direct_root_comment_increments_root_once_and_authoritative_seed_prevents_double_count()=runTest {
        val http=client { error("No network request") }
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        val root=post().copy(engagement=PostEngagement(0,4,0,0,0))
        val child=post("21").copy(isRoot=false,replyToId="20")
        store.seed(listOf(root))
        store.publish(child)
        assertEquals(5,store.posts.value.getValue("20").engagement.replyCount)

        val serverChild=post("22").copy(isRoot=false,replyToId="20")
        store.seed(listOf(root.copy(engagement=root.engagement.copy(replyCount=6)),serverChild))
        store.publish(serverChild)
        assertEquals(6,store.posts.value.getValue("20").engagement.replyCount,"a child seeded before publication was already counted by the server")
        http.close()
    }

    @Test fun orphan_or_foreign_parent_never_increments_an_unrelated_root()=runTest {
        val http=client { error("No network request") }
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        val root=post().copy(engagement=PostEngagement(0,4,0,0,0))
        val foreign=post("other").copy(threadId="99",engagement=PostEngagement(0,7,0,0,0))
        store.seed(listOf(root,foreign))
        store.publish(post("21").copy(isRoot=false,replyToId=null))
        store.publish(post("22").copy(isRoot=false,replyToId="other"))
        assertEquals(root,store.posts.value.getValue("20"))
        assertEquals(foreign,store.posts.value.getValue("other"))
        assertTrue(store.posts.value.containsKey("21"),"an orphan remains visible")
        http.close()
    }

    @Test fun previous_session_comment_publication_cannot_repopulate_cache_or_increment_counts()=runTest {
        val http=client { error("No network request") }
        val store=PostInteractionStore(FeedRepositoryImpl(http),dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(post()))
        val previousSession=store.sessionVersion
        store.clearSession()
        val revision=store.revision.value
        store.publish(post("21").copy(isRoot=false,replyToId="20"),previousSession)
        assertTrue(store.posts.value.isEmpty())
        assertEquals(revision,store.revision.value)
        http.close()
    }

}
