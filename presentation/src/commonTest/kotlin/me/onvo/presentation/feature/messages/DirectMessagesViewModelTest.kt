package me.onvo.presentation.feature.messages

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.common.PagedResult
import me.onvo.domain.feature.messaging.Message
import me.onvo.domain.repository.DirectMessagesRepository
import me.onvo.presentation.feature.profile.CollectionDispatchers

@OptIn(ExperimentalCoroutinesApi::class)
class DirectMessagesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    @BeforeTest fun start() = Dispatchers.setMain(dispatcher)
    @AfterTest fun finish() = Dispatchers.resetMain()

    @Test fun failedSendRetainsDraftAndNeverSendsToADifferentPeer() {
        var fail = true
        val sent = mutableListOf<Pair<String, String>>()
        val repo = object : DirectMessagesRepository {
            override suspend fun conversations(cursor: PageCursor) = error("Unexpected list")
            override suspend fun fetchConversation(id: String, cursor: PageCursor) =
                AppResult.success(PagedResult.empty<Message>())
            override suspend fun readConversation(peerId: String) = error("Empty thread")
            override suspend fun sendPrivateMessage(peerId: String, text: String): AppResult<String, AppError> {
                sent += peerId to text
                return if (fail) AppResult.failure(AppError.Network.NoConnection()) else AppResult.success("3")
            }
        }
        val model = DirectMessagesViewModel(repo, CollectionDispatchers(dispatcher))
        model.open("2")
        model.edit("  draft  ")
        model.send()
        assertTrue(model.state.value.sendFailed)
        assertEquals("  draft  ", model.state.value.draft)
        fail = false
        model.send()
        assertFalse(model.state.value.sendFailed)
        assertEquals("", model.state.value.draft)
        model.edit("private")
        model.open("9")
        model.send()
        assertEquals(listOf("2" to "draft", "2" to "draft"), sent)
    }
}
