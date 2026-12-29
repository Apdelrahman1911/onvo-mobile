package me.onvo.feature.studio.chat

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.design.icons.OnvoIcon
import me.onvo.domain.build.BuildAiModel
import me.onvo.domain.build.MindwireAgentInfo
import me.onvo.domain.build.MindwireAttachment
import me.onvo.domain.build.MindwireCapabilities
import me.onvo.domain.build.MindwireChatClient
import me.onvo.domain.build.MindwireEvent
import me.onvo.domain.build.MindwireInteraction
import me.onvo.domain.build.MindwireInteractionReply
import me.onvo.domain.build.MindwireMessagePage
import me.onvo.domain.build.MindwirePart
import me.onvo.domain.build.MindwireRun
import me.onvo.domain.build.MindwireRunSnapshot
import me.onvo.domain.build.MindwireToolCall
import me.onvo.domain.build.MindwireTurnOptions

class MindwireChatControllerTest {
    @Test
    fun `controller folds thinking, tool calls, staged versions, and text deltas`() = runTest {
        val events =
            listOf(
                MindwireEvent(type = MindwireEvent.Type.Thinking, sequence = 1, itemId = "th-1", delta = "Designing..."),
                MindwireEvent(
                    type = MindwireEvent.Type.ToolUse,
                    sequence = 2,
                    itemId = "call-1",
                    tool = MindwireToolCall(id = "call-1", name = "mcp__onvo__games_stage", status = MindwireToolCall.Status.Running),
                ),
                MindwireEvent(
                    type = MindwireEvent.Type.ToolResult,
                    sequence = 3,
                    itemId = "call-1",
                    tool =
                        MindwireToolCall(
                            id = "call-1",
                            name = "mcp__onvo__games_stage",
                            status = MindwireToolCall.Status.Completed,
                            output = """{"game":"neon-run","version":3,"title":"Neon Run","sha256":"deadbeef"}""",
                        ),
                ),
                MindwireEvent(type = MindwireEvent.Type.Text, sequence = 4, itemId = "txt-1", delta = "Here is "),
                MindwireEvent(type = MindwireEvent.Type.Text, sequence = 5, itemId = "txt-1", delta = "Version 3!"),
                MindwireEvent(type = MindwireEvent.Type.Result, sequence = 6, text = "Here is Version 3!"),
            )
        val fakeClient = FakeMindwireClient(events)
        val controller = MindwireChatController("sess-1", fakeClient, backgroundScope)
        controller.connect()
        assertEquals("gpt-5.3-codex", controller.state.value.selectedModelId)

        events.dropLast(1).forEach { controller.applyEvent(it) }
        val liveParts = controller.state.value.liveParts
        assertEquals(3, liveParts.size)
        assertEquals("Here is Version 3!", (liveParts[2] as MindwirePart.Text).text)
        val toolPart = liveParts[1] as MindwirePart.Tool
        val staged = assertNotNull(BuildSteps.stagedVersion(toolPart.call.output))
        assertEquals("neon-run", staged.game)
        assertEquals(3, staged.version)

        controller.applyEvent(events.last())
        assertTrue(controller.state.value.liveParts.isEmpty())
        assertFalse(controller.isRunning)
        assertTrue(controller.state.value.messages.any { it.text == "Here is Version 3!" })
    }

    @Test
    fun `build steps classify ONVO MCP tools and shell commands`() {
        val stageStep = BuildSteps.step(MindwireToolCall(id = "1", name = "mcp__onvo__games_stage"))
        assertEquals(OnvoIcon.Rocket, stageStep.icon)
        assertTrue(BuildSteps.isVersionTool(MindwireToolCall(id = "1", name = "mcp__onvo__games_stage")))

        val testShell = BuildSteps.step(MindwireToolCall(id = "2", name = "bash", shellCommand = "npx playwright test"))
        assertEquals(OnvoIcon.CheckDouble, testShell.icon)

        val buildShell = BuildSteps.step(MindwireToolCall(id = "3", name = "shell", shellCommand = "npm run build && vite"))
        assertEquals(OnvoIcon.Hammer, buildShell.icon)

        val interaction = MindwireInteraction(id = "i1", kind = MindwireInteraction.Kind.Approval)
        assertEquals(MindwireInteraction.Status.Pending, interaction.status)
    }
}

private class FakeMindwireClient(
    private val streamEvents: List<MindwireEvent>,
) : MindwireChatClient {
    override suspend fun agentInfo(sessionId: String): AppResult<MindwireAgentInfo, AppError> =
        AppResult.success(MindwireAgentInfo(version = "0.1.66", capabilities = MindwireCapabilities(models = true, setModel = true)))

    override suspend fun models(sessionId: String): AppResult<List<BuildAiModel>, AppError> =
        AppResult.success(listOf(BuildAiModel(id = "gpt-5.3-codex", label = "GPT-5.3 Codex", isDefault = true)))

    override suspend fun messages(sessionId: String, before: String?, limit: Int, maxBytes: Int): AppResult<MindwireMessagePage, AppError> =
        AppResult.success(MindwireMessagePage(messages = persistentListOf()))

    override suspend fun activeRun(sessionId: String): AppResult<MindwireRun?, AppError> = AppResult.success(null)

    override suspend fun snapshot(sessionId: String, runId: String): AppResult<MindwireRunSnapshot, AppError> =
        AppResult.success(MindwireRunSnapshot(run = MindwireRun(id = runId)))

    override suspend fun startTurn(
        sessionId: String,
        message: String,
        requestId: String,
        queueIfRunning: Boolean,
        options: MindwireTurnOptions,
    ): AppResult<MindwireRun, AppError> = AppResult.success(MindwireRun(id = "run-1"))

    override suspend fun sendInput(
        sessionId: String,
        runId: String,
        text: String,
        requestId: String,
        attachments: List<MindwireAttachment>,
    ): AppResult<MindwireRun, AppError> = AppResult.success(MindwireRun(id = runId))

    override suspend fun uploadAttachment(
        sessionId: String,
        attachmentIdHex32: String,
        name: String,
        mime: String,
        bytes: ByteArray,
    ): AppResult<MindwireAttachment, AppError> = AppResult.success(MindwireAttachment(attachmentId = attachmentIdHex32, name = name, mime = mime))

    override suspend fun respond(sessionId: String, runId: String, reply: MindwireInteractionReply): EmptyResult<AppError> =
        AppResult.success(Unit)

    override suspend fun cancel(sessionId: String, runId: String): EmptyResult<AppError> = AppResult.success(Unit)

    override suspend fun setModel(sessionId: String, runId: String, model: String): EmptyResult<AppError> = AppResult.success(Unit)

    override fun stream(sessionId: String, runId: String, afterSequence: Long): Flow<MindwireEvent> = flowOf(*streamEvents.toTypedArray())
}
