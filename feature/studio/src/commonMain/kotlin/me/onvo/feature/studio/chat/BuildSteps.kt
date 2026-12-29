package me.onvo.feature.studio.chat

import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import me.onvo.core.text.Strings
import me.onvo.design.icons.OnvoIcon
import me.onvo.domain.build.BuildSession
import me.onvo.domain.build.MindwireToolCall
import me.onvo.domain.build.Project
import me.onvo.domain.build.StagedVersion

/** Friendly non-technical step summary matching `BuildSteps` in `BuildChatLook.swift`. */
data class BuildStepInfo(
    val title: String,
    val icon: OnvoIcon,
    val detail: String? = null,
)

object BuildSteps {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val tools: Map<String, Pair<String, OnvoIcon>> =
        mapOf(
            "games_guide" to ("guide" to OnvoIcon.Book),
            "games_get" to ("look" to OnvoIcon.Games),
            "games_mine" to ("look" to OnvoIcon.Games),
            "games_draft" to ("look" to OnvoIcon.Games),
            "games_register" to ("register" to OnvoIcon.Cube),
            "games_update" to ("listing" to OnvoIcon.Pencil),
            "games_upload_image" to ("art" to OnvoIcon.Image),
            "games_image_status" to ("art" to OnvoIcon.Image),
            "games_stage_upload" to ("upload" to OnvoIcon.Upload),
            "games_stage" to ("stage" to OnvoIcon.Rocket),
            "games_reuse_build" to ("stage" to OnvoIcon.Rocket),
            "games_review" to ("review" to OnvoIcon.Shield),
            "games_release_impact" to ("review" to OnvoIcon.Shield),
            "games_play_link" to ("link" to OnvoIcon.Link),
            "read" to ("read" to OnvoIcon.Document),
            "view" to ("read" to OnvoIcon.Document),
            "ls" to ("read" to OnvoIcon.Folder),
            "glob" to ("search" to OnvoIcon.Search),
            "grep" to ("search" to OnvoIcon.Search),
            "websearch" to ("web" to OnvoIcon.Globe),
            "webfetch" to ("web" to OnvoIcon.Globe),
            "write" to ("write" to OnvoIcon.Code),
            "edit" to ("change" to OnvoIcon.Code),
            "multiedit" to ("change" to OnvoIcon.Code),
            "apply_patch" to ("change" to OnvoIcon.Code),
            "todowrite" to ("plan" to OnvoIcon.List),
            "update_plan" to ("plan" to OnvoIcon.List),
        )

    private val detailKeys = setOf("read", "search", "write", "change")

    fun step(call: MindwireToolCall): BuildStepInfo {
        if (call.isShellCommand) return shell(call.shellCommand.orEmpty())
        val known = tools[call.shortName]
            ?: return BuildStepInfo(title = Strings.text("build.step.other"), icon = OnvoIcon.Sparkles)
        val (key, icon) = known
        val detail = call.detail?.takeIf { key in detailKeys && it.isNotBlank() }
        return BuildStepInfo(title = Strings.text("build.step.$key"), icon = icon, detail = detail)
    }

    private fun shell(command: String): BuildStepInfo {
        val lower = command.lowercase()
        return when {
            "test" in lower || "playwright" in lower -> BuildStepInfo(Strings.text("build.step.test"), OnvoIcon.CheckDouble)
            "build" in lower || "vite" in lower || "tsc" in lower || "esbuild" in lower ->
                BuildStepInfo(Strings.text("build.step.build"), OnvoIcon.Hammer)
            "install" in lower -> BuildStepInfo(Strings.text("build.step.install"), OnvoIcon.Download)
            else -> BuildStepInfo(Strings.text("build.step.command"), OnvoIcon.Terminal)
        }
    }

    /** True for `games_stage` and `games_reuse_build`, which render inline as [BuildVersionCard]. */
    fun isVersionTool(call: MindwireToolCall): Boolean =
        call.shortName == "games_stage" || call.shortName == "games_reuse_build"

    /** Decodes the JSON output of `games_stage` / `games_reuse_build`. */
    fun stagedVersion(output: String?): StagedVersion? {
        val raw = output?.trim() ?: return null
        if (!raw.startsWith("{")) return null
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val game = (obj["game"] as? JsonPrimitive)?.contentOrNull ?: return null
        val version = (obj["version"] as? JsonPrimitive)?.intOrNull ?: return null
        val title = (obj["title"] as? JsonPrimitive)?.contentOrNull ?: return null
        val sha256 = (obj["sha256"] as? JsonPrimitive)?.contentOrNull ?: return null
        val images = (obj["images"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        return StagedVersion(game = game, version = version, title = title, sha256 = sha256, images = images.toImmutableList())
    }

    /** One-line subtitle for a build chat matching `BuildStateText.line` in `BuildChatView.swift`. */
    fun stateLine(
        session: BuildSession,
        state: BuildSession.State,
        project: Project?,
    ): String = when (state) {
        BuildSession.State.Working -> Strings.text("build.state.working")
        BuildSession.State.Waiting -> Strings.text("build.state.waiting")
        BuildSession.State.Failed -> Strings.text("build.state.failed")
        BuildSession.State.Ready -> Strings.text("build.state.ready", "version" to (session.version ?: 1))
        BuildSession.State.Idle -> {
            val version = session.version
            if (version == null) {
                Strings.text("build.state.idea")
            } else {
                listOfNotNull(
                    project?.title?.takeIf(String::isNotBlank),
                    Strings.text("build.state.version", "version" to version),
                ).joinToString(" · ")
            }
        }
    }
}
