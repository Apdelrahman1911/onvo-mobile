package me.onvo.data.build

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.data.api.Api
import me.onvo.data.api.jsonBody
import me.onvo.domain.build.BuildAiChoices
import me.onvo.domain.build.BuildMachine
import me.onvo.domain.build.BuildSession
import me.onvo.domain.build.BuildSignIn
import me.onvo.domain.build.BuilderRepository

/**
 * ONVO Cloud Builder REST repository (`/v3/build/...`), matching `BuilderAPI.swift` and `LiveBuildService`.
 */
class BuilderRepositoryImpl(
    private val api: Api,
) : BuilderRepository {
    override suspend fun machine(): AppResult<BuildMachine, AppError> =
        api.get("build/machine") { it.buildMachine() }

    override suspend fun prepare(agent: String): AppResult<BuildMachine, AppError> =
        api.post("build/machine", jsonBody("agent" to agent)) { it.buildMachine() }

    override suspend fun removeMachine(): EmptyResult<AppError> =
        api.delete("build/machine")

    override suspend fun aiChoices(agent: String?): AppResult<BuildAiChoices, AppError> =
        api.get("build/machine/ai", "agent" to agent, slow = true) { it.buildAiChoices() }

    override suspend fun signIn(): AppResult<BuildSignIn, AppError> =
        api.get("build/machine/sign-in", slow = true) { it.buildSignIn() }

    override suspend fun beginSignIn(method: String): AppResult<BuildSignIn.Step, AppError> =
        api.post("build/machine/sign-in", jsonBody("method" to method), slow = true) { it.buildSignInStep() }

    override suspend fun continueSignIn(
        flow: String?,
        values: Map<String, String>?,
    ): AppResult<BuildSignIn.Step, AppError> {
        val body =
            buildJsonObject {
                if (flow != null) put("flow", flow)
                if (values != null) {
                    put(
                        "values",
                        buildJsonObject {
                            values.forEach { (k, v) -> put(k, v) }
                        },
                    )
                }
            }
        return api.post("build/machine/sign-in/step", body, slow = true) { it.buildSignInStep() }
    }

    override suspend fun signOut(): EmptyResult<AppError> =
        api.delete("build/machine/sign-in")

    override suspend fun sessions(limit: Int): AppResult<List<BuildSession>, AppError> =
        api.list("build/sessions", "limit" to limit) { it.buildSession() }

    override suspend fun createSession(
        title: String,
        reference: String?,
    ): AppResult<BuildSession, AppError> =
        api.post("build/sessions", jsonBody("title" to title, "reference" to reference)) { it.buildSession() }

    override suspend fun renameSession(
        id: String,
        title: String,
    ): AppResult<BuildSession, AppError> =
        api.patch("build/sessions/$id", jsonBody("title" to title)) { it.buildSession() }

    override suspend fun deleteSession(id: String): EmptyResult<AppError> =
        api.delete("build/sessions/$id")

    override suspend fun markSeen(id: String): EmptyResult<AppError> =
        api.post("build/sessions/$id/seen")
}
