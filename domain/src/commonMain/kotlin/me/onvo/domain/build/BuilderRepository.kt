package me.onvo.domain.build

import kotlinx.coroutines.flow.Flow
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult

/**
 * ONVO Cloud Builder REST endpoints (`/v3/build/machine*` and `/v3/build/sessions*`),
 * matching `BuilderAPI.swift` and `BuildService.swift`.
 */
interface BuilderRepository {
    suspend fun machine(): AppResult<BuildMachine, AppError>

    suspend fun prepare(agent: String): AppResult<BuildMachine, AppError>

    suspend fun removeMachine(): EmptyResult<AppError>

    suspend fun aiChoices(agent: String? = null): AppResult<BuildAiChoices, AppError>

    suspend fun signIn(): AppResult<BuildSignIn, AppError>

    suspend fun beginSignIn(method: String): AppResult<BuildSignIn.Step, AppError>

    suspend fun continueSignIn(
        flow: String?,
        values: Map<String, String>? = null,
    ): AppResult<BuildSignIn.Step, AppError>

    suspend fun signOut(): EmptyResult<AppError>

    suspend fun sessions(limit: Int = 100): AppResult<List<BuildSession>, AppError>

    suspend fun createSession(
        title: String,
        reference: String? = null,
    ): AppResult<BuildSession, AppError>

    suspend fun renameSession(
        id: String,
        title: String,
    ): AppResult<BuildSession, AppError>

    suspend fun deleteSession(id: String): EmptyResult<AppError>

    suspend fun markSeen(id: String): EmptyResult<AppError>
}

/**
 * Native MindWire wire protocol client over `/v3/build/sessions/{sessionId}/agent/...`
 * (direct daemon JSON + SSE stream without ONVO's `{ data }` envelope).
 */
interface MindwireChatClient {
    suspend fun agentInfo(sessionId: String): AppResult<MindwireAgentInfo, AppError>

    suspend fun models(sessionId: String): AppResult<List<BuildAiModel>, AppError>

    suspend fun messages(
        sessionId: String,
        before: String? = null,
        limit: Int = 24,
        maxBytes: Int = 256 * 1024,
    ): AppResult<MindwireMessagePage, AppError>

    /** Returns `null` inside [AppResult.Success] when there is no active run (HTTP 404). */
    suspend fun activeRun(sessionId: String): AppResult<MindwireRun?, AppError>

    suspend fun snapshot(
        sessionId: String,
        runId: String,
    ): AppResult<MindwireRunSnapshot, AppError>

    suspend fun startTurn(
        sessionId: String,
        message: String,
        requestId: String,
        queueIfRunning: Boolean = true,
        options: MindwireTurnOptions = MindwireTurnOptions(),
    ): AppResult<MindwireRun, AppError>

    suspend fun sendInput(
        sessionId: String,
        runId: String,
        text: String,
        requestId: String,
        attachments: List<MindwireAttachment> = emptyList(),
    ): AppResult<MindwireRun, AppError>

    suspend fun uploadAttachment(
        sessionId: String,
        attachmentIdHex32: String,
        name: String,
        mime: String,
        bytes: ByteArray,
    ): AppResult<MindwireAttachment, AppError>

    suspend fun respond(
        sessionId: String,
        runId: String,
        reply: MindwireInteractionReply,
    ): EmptyResult<AppError>

    suspend fun cancel(
        sessionId: String,
        runId: String,
    ): EmptyResult<AppError>

    suspend fun setModel(
        sessionId: String,
        runId: String,
        model: String,
    ): EmptyResult<AppError>

    fun stream(
        sessionId: String,
        runId: String,
        afterSequence: Long = 0L,
    ): Flow<MindwireEvent>
}
