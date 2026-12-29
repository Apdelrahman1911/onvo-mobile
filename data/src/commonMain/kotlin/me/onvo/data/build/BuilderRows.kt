package me.onvo.data.build

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import me.onvo.data.api.ApiJson
import me.onvo.data.api.JsonRow
import me.onvo.domain.build.BuildAiChoices
import me.onvo.domain.build.BuildAiField
import me.onvo.domain.build.BuildAiModel
import me.onvo.domain.build.BuildAiOption
import me.onvo.domain.build.BuildMachine
import me.onvo.domain.build.BuildSession
import me.onvo.domain.build.BuildSignIn
import me.onvo.domain.build.MindwireAgentInfo
import me.onvo.domain.build.MindwireAttachment
import me.onvo.domain.build.MindwireCapabilities
import me.onvo.domain.build.MindwireEvent
import me.onvo.domain.build.MindwireFileChange
import me.onvo.domain.build.MindwireInteraction
import me.onvo.domain.build.MindwireMessage
import me.onvo.domain.build.MindwireMessagePage
import me.onvo.domain.build.MindwirePart
import me.onvo.domain.build.MindwireQuestion
import me.onvo.domain.build.MindwireQuestionOption
import me.onvo.domain.build.MindwireRun
import me.onvo.domain.build.MindwireRunSnapshot
import me.onvo.domain.build.MindwireToolCall
import me.onvo.domain.build.MindwireUserInput
import me.onvo.domain.build.StagedVersion

// ---------------------------------------------------------------------------
// ONVO Cloud Builder Decoders (/v3/build/*)
// ---------------------------------------------------------------------------

internal fun JsonRow.buildMachine(): BuildMachine = BuildMachine(
    state = BuildMachine.State.of(text("state")),
    step = BuildMachine.Step.of(text("step")),
    agent = text("agent"),
    connected = flag("connected", or = false),
    agents = list("agents") { row ->
        val id = row.text("id") ?: return@list null
        BuildMachine.Agent(id = id, name = row.text("name") ?: id)
    }.toImmutableList(),
)

internal fun JsonRow.buildAiChoices(): BuildAiChoices = BuildAiChoices(
    switches = flag("switches", or = false),
    fields = list("fields") { it.buildAiField() }.toImmutableList(),
    models = list("models") { it.buildAiModel() }.toImmutableList(),
)

internal fun JsonRow.buildAiField(): BuildAiField? {
    val key = text("key") ?: text("canon") ?: return null
    return BuildAiField(
        key = key,
        options = list("options") { it.buildAiOption() }.toImmutableList(),
    )
}

internal fun JsonRow.buildAiOption(): BuildAiOption? {
    val value = text("value") ?: return null
    return BuildAiOption(value = value, label = text("label") ?: value)
}

internal fun JsonRow.buildAiModel(): BuildAiModel? {
    val id = text("id") ?: return null
    return BuildAiModel(
        id = id,
        label = text("label"),
        description = text("description"),
        isDefault = flag("default", or = false),
        fast = flag("fast"),
        reasoningEfforts = list("reasoningEfforts") { it.buildAiOption() }.toImmutableList(),
        defaultReasoningEffort = text("defaultReasoningEffort"),
    )
}

internal fun JsonRow.buildSignIn(): BuildSignIn = BuildSignIn(
    agent = text("agent"),
    connected = flag("connected", or = false),
    detail = text("detail"),
    methods = list("methods") { row ->
        val id = row.text("id") ?: return@list null
        BuildSignIn.Method(
            id = id,
            label = row.text("label") ?: id,
            help = row.text("help"),
            interactive = row.flag("interactive", or = false),
            fields = row.list("fields") { it.buildSignInField() }.toImmutableList(),
        )
    }.toImmutableList(),
)

internal fun JsonRow.buildSignInField(): BuildSignIn.Field? {
    val key = text("key") ?: return null
    return BuildSignIn.Field(
        key = key,
        label = text("label") ?: key,
        type = text("type") ?: "text",
        required = flag("required", or = false),
        placeholder = text("placeholder"),
        help = text("help"),
        options = list("options") { it.buildAiOption() }.toImmutableList(),
    )
}

internal fun JsonRow.buildSignInStep(): BuildSignIn.Step = BuildSignIn.Step(
    status = BuildSignIn.Step.Status.of(text("status")),
    flow = text("flow"),
    url = text("url"),
    code = text("code"),
    message = text("message"),
    fields =
        if ("fields" in this) {
            list("fields") { it.buildSignInField() }.toImmutableList()
        } else {
            null
        },
)

internal fun JsonRow.buildSession(): BuildSession? {
    val id = id("id") ?: return null
    val rawDate = text("updated_at") ?: text("updatedAt").orEmpty()
    return BuildSession(
        id = id,
        title = text("title").orEmpty(),
        game = text("game"),
        version = int("version"),
        state = BuildSession.State.of(text("state")),
        agent = text("agent"),
        image = text("image"),
        updatedAt = date("updated_at") ?: date("updatedAt"),
        updatedAtRaw = rawDate,
    )
}

/** Parses the JSON output of `games_stage` / `games_reuse_build`. Returns null for any other tool output. */
fun parseStagedVersion(output: String?): StagedVersion? {
    val raw = output?.trim() ?: return null
    if (!raw.startsWith("{")) return null
    val obj = runCatching { ApiJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    val row = JsonRow(obj)
    val game = row.text("game") ?: return null
    val version = row.int("version") ?: return null
    val title = row.text("title") ?: return null
    val sha256 = row.text("sha256") ?: return null
    return StagedVersion(
        game = game,
        version = version,
        title = title,
        sha256 = sha256,
        images = row.texts("images").toImmutableList(),
    )
}

// ---------------------------------------------------------------------------
// Native MindWire Relay Decoders (/v3/build/sessions/{id}/agent/*)
// ---------------------------------------------------------------------------

internal fun JsonRow.mindwireAgentInfo(): MindwireAgentInfo {
    val cap = row("capabilities")
    val sections = row("schema")?.list("sections") { section -> section.list("fields") { it.buildAiField() } }.orEmpty().flatten()
    return MindwireAgentInfo(
        version = text("version"),
        agentType = text("agentType"),
        name = text("name"),
        installedVersion = text("installedVersion"),
        configured = flag("configured", or = false),
        capabilities =
            MindwireCapabilities(
                cancel = cap?.flag("cancel", or = false) == true,
                respond = cap?.flag("respond", or = false) == true,
                input = cap?.flag("input", or = false) == true,
                queuedInput = cap?.flag("queuedInput", or = false) == true,
                imageInput = cap?.flag("imageInput", or = false) == true,
                toolEvents = cap?.flag("toolEvents", or = false) == true,
                models = cap?.flag("models", or = false) == true,
                setModel = cap?.flag("setModel", or = false) == true,
            ),
        fields = sections.toImmutableList(),
    )
}

internal fun JsonRow.mindwireMessagePage(): MindwireMessagePage = MindwireMessagePage(
    messages = list("messages") { it.mindwireMessage() }.toImmutableList(),
    hasMore = flag("hasMore", or = false) || flag("has_more", or = false),
    before = text("before") ?: text("nextBefore"),
    revision = text("revision"),
    notModified = flag("notModified", or = false),
)

internal fun JsonRow.mindwireMessage(): MindwireMessage? {
    val id = id("id") ?: id("itemId") ?: return null
    val role =
        when (text("role")?.lowercase()) {
            "user", "human" -> MindwireMessage.Role.User
            "system" -> MindwireMessage.Role.System
            else -> MindwireMessage.Role.Assistant
        }
    val textBody = string("text") ?: string("content").orEmpty()
    val rawParts = list("parts") { it.mindwirePart() }.toImmutableList()
    val parts: ImmutableList<MindwirePart> =
        if (rawParts.isNotEmpty()) {
            rawParts
        } else if (textBody.isNotBlank()) {
            persistentListOf(MindwirePart.Text("$id-text", textBody))
        } else {
            persistentListOf()
        }
    return MindwireMessage(
        id = id,
        role = role,
        text = textBody,
        parts = parts,
        attachments = list("attachments") { it.mindwireAttachment() }.toImmutableList(),
        createdAt = date("createdAt") ?: date("created_at") ?: date("at"),
        isError = flag("isError", or = false) || flag("error", or = false),
    )
}

internal fun JsonRow.mindwireAttachment(): MindwireAttachment? {
    val name = text("name") ?: text("filename") ?: "attachment"
    val mime = text("mime") ?: text("mimeType") ?: "application/octet-stream"
    return MindwireAttachment(
        artifactId = text("artifactId") ?: text("id"),
        name = name,
        mime = mime,
        dataBase64 = text("data"),
        bytes = int("bytes") ?: int("size"),
    )
}

internal fun JsonRow.mindwirePart(): MindwirePart? {
    val id = id("id") ?: id("itemId") ?: id("callId") ?: "part-${hashCode()}"
    return when (text("type")?.lowercase()) {
        "text", "output_text", "message" -> {
            val content = string("text") ?: string("content").orEmpty()
            MindwirePart.Text(id, content)
        }
        "thinking", "reasoning" -> {
            val content = string("text") ?: string("content").orEmpty()
            MindwirePart.Thinking(
                id = id,
                text = content,
                durationSeconds = int("durationSeconds") ?: int("duration"),
                isStreaming = flag("streaming", or = false),
            )
        }
        "tool", "tool_use", "tool_call", "tool_result" -> {
            val tool = row("tool")?.mindwireToolCall(id) ?: mindwireToolCall(id)
            MindwirePart.Tool(tool.id, tool)
        }
        "interaction", "prompt", "approval", "question" -> {
            val interaction = row("interaction")?.mindwireInteraction(id) ?: mindwireInteraction(id)
            MindwirePart.Prompt(interaction.id, interaction)
        }
        "compaction" -> MindwirePart.Compaction(id, text("summary") ?: text("text"))
        "status" -> MindwirePart.StatusNote(id, text("message") ?: text("text").orEmpty())
        else -> {
            val fallback = string("text") ?: string("content")
            fallback?.takeIf(String::isNotBlank)?.let { MindwirePart.Text(id, it) }
        }
    }
}

internal fun JsonRow.mindwireToolCall(fallbackId: String = "tool"): MindwireToolCall {
    val callId = id("id") ?: id("callId") ?: id("toolCallId") ?: fallbackId
    val name = text("name") ?: text("toolName") ?: text("tool")
    val inputElement = this["input"] ?: this["arguments"] ?: this["args"]
    val inputObj = inputElement as? JsonObject
    val inputRow = inputObj?.let(::JsonRow)
    val outputText = extractOutputText(this["output"] ?: this["result"])
    val isErr = flag("isError", or = false) || flag("error", or = false) || text("status")?.lowercase() == "error"
    val status =
        when (text("status")?.lowercase()) {
            "completed", "done", "ok", "success" -> MindwireToolCall.Status.Completed
            "failed", "error" -> MindwireToolCall.Status.Failed
            "running", "pending", "in_progress" -> MindwireToolCall.Status.Running
            else ->
                when {
                    isErr -> MindwireToolCall.Status.Failed
                    outputText != null -> MindwireToolCall.Status.Completed
                    else -> MindwireToolCall.Status.Running
                }
        }
    val shellCmd =
        text("command")
            ?: inputRow?.text("command")
            ?: inputRow?.text("cmd")
    val detail =
        text("detail")
            ?: inputRow?.text("file_path")
            ?: inputRow?.text("path")
            ?: inputRow?.text("pattern")
            ?: inputRow?.text("query")
            ?: shellCmd
    val changes =
        (list("changes") { it.mindwireFileChange() } + list("files") { it.mindwireFileChange() })
            .distinctBy { it.path }
            .toImmutableList()
    return MindwireToolCall(
        id = callId,
        name = name,
        status = status,
        inputJson = inputElement?.toString(),
        output = outputText,
        isError = isErr,
        shellCommand = shellCmd,
        detail = detail,
        changes = changes,
        startedAt = date("startedAt") ?: date("started_at"),
        finishedAt = date("finishedAt") ?: date("finished_at"),
    )
}

private fun extractOutputText(element: JsonElement?): String? = when (element) {
    null -> null
    is JsonPrimitive -> element.contentOrNull
    is JsonArray ->
        element
            .mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull
                    is JsonObject -> JsonRow(item).string("text") ?: item.toString()
                    else -> item.toString()
                }
            }.joinToString("\n")
            .takeIf(String::isNotEmpty)
    is JsonObject -> JsonRow(element).string("text") ?: element.toString()
}

internal fun JsonRow.mindwireFileChange(): MindwireFileChange? {
    val path = text("path") ?: text("file") ?: text("filePath") ?: return null
    return MindwireFileChange(
        path = path,
        kind = text("kind") ?: text("action"),
        additions = int("additions") ?: int("added"),
        deletions = int("deletions") ?: int("removed"),
        diff = string("diff") ?: string("patch"),
    )
}

internal fun JsonRow.mindwireInteraction(fallbackId: String = "interaction"): MindwireInteraction {
    val id = id("id") ?: id("interactionId") ?: id("requestId") ?: fallbackId
    val rawKind = text("kind") ?: text("type")
    val questions = list("questions") { it.mindwireQuestion() }.toImmutableList()
    val kind =
        when {
            rawKind.equals("approval", ignoreCase = true) || rawKind.equals("permission", ignoreCase = true) ->
                MindwireInteraction.Kind.Approval
            questions.isNotEmpty() || rawKind.equals("question", ignoreCase = true) ->
                MindwireInteraction.Kind.Question
            else -> MindwireInteraction.Kind.Input
        }
    val status =
        when (text("status")?.lowercase()) {
            "resolved", "answered", "completed", "approved", "denied" -> MindwireInteraction.Status.Resolved
            "cancelled", "canceled", "expired" -> MindwireInteraction.Status.Cancelled
            else -> MindwireInteraction.Status.Pending
        }
    return MindwireInteraction(
        id = id,
        kind = kind,
        title = text("title") ?: text("header"),
        message = string("message") ?: string("prompt") ?: string("description"),
        toolName = text("toolName") ?: text("tool"),
        status = status,
        questions = questions,
        summary = text("summary"),
    )
}

internal fun JsonRow.mindwireQuestion(): MindwireQuestion? {
    val q = string("question") ?: string("prompt") ?: string("label") ?: return null
    val id = id("id") ?: text("header") ?: q.take(32)
    val options =
        list("options") { opt ->
            val label = opt.text("label") ?: opt.text("value") ?: return@list null
            MindwireQuestionOption(
                label = label,
                value = opt.text("value") ?: label,
                description = opt.text("description"),
            )
        }.toImmutableList()
    return MindwireQuestion(
        id = id,
        header = text("header"),
        question = q,
        multiSelect = flag("multiSelect", or = false) || flag("multi_select", or = false),
        options = options,
    )
}

internal fun JsonRow.mindwireUserInput(): MindwireUserInput? {
    val id = id("id") ?: id("requestId") ?: return null
    return MindwireUserInput(
        id = id,
        text = string("text") ?: string("message").orEmpty(),
        status = text("status") ?: "queued",
        attachments = list("attachments") { it.mindwireAttachment() }.toImmutableList(),
    )
}

internal fun JsonRow.mindwireRun(): MindwireRun? {
    val id = id("id") ?: id("runId") ?: return null
    val status =
        when (text("status")?.lowercase()) {
            "completed", "done", "succeeded" -> MindwireRun.Status.Completed
            "failed", "error" -> MindwireRun.Status.Failed
            "cancelled", "canceled", "aborted" -> MindwireRun.Status.Cancelled
            else -> MindwireRun.Status.Running
        }
    return MindwireRun(
        id = id,
        chatId = text("chatId") ?: text("chat_id"),
        status = status,
        model = text("model"),
        error = text("error") ?: row("error")?.text("message"),
        inputs = list("inputs") { it.mindwireUserInput() }.toImmutableList(),
    )
}

internal fun JsonRow.mindwireRunSnapshot(): MindwireRunSnapshot? {
    val run = row("run")?.mindwireRun() ?: mindwireRun() ?: return null
    return MindwireRunSnapshot(
        run = run,
        sequence = long("sequence") ?: long("seq") ?: 0L,
        parts = list("parts") { it.mindwirePart() }.toImmutableList(),
        statusMessage = text("statusMessage") ?: text("status_message"),
        error = text("error") ?: row("error")?.text("message") ?: run.error,
    )
}

internal fun JsonRow.mindwireEvent(): MindwireEvent {
    val type = MindwireEvent.Type.of(text("type"))
    val itemId = text("itemId") ?: text("item_id") ?: text("id")
    val tool =
        when (type) {
            MindwireEvent.Type.ToolUse, MindwireEvent.Type.ToolResult ->
                row("tool")?.mindwireToolCall(itemId ?: "tool") ?: mindwireToolCall(itemId ?: "tool")
            else -> null
        }
    val interaction =
        when (type) {
            MindwireEvent.Type.Interaction ->
                row("interaction")?.mindwireInteraction(itemId ?: "interaction") ?: mindwireInteraction(itemId ?: "interaction")
            else -> null
        }
    val input =
        when (type) {
            MindwireEvent.Type.Input -> row("input")?.mindwireUserInput() ?: mindwireUserInput()
            else -> null
        }
    val err =
        text("error")
            ?: row("error")?.text("message")
            ?: if (type == MindwireEvent.Type.Error) text("message") else null
    val statusMsg =
        text("statusMessage")
            ?: row("meta")?.text("status")
            ?: if (type == MindwireEvent.Type.Status) text("message") ?: text("text") else null
    return MindwireEvent(
        type = type,
        sequence = long("sequence") ?: long("seq"),
        replay = flag("replay", or = false),
        itemId = itemId,
        text = string("text") ?: row("result")?.string("text") ?: row("compaction")?.string("summary"),
        delta = string("delta"),
        tool = tool,
        interaction = interaction,
        input = input,
        error = err,
        statusMessage = statusMsg,
        durationSeconds = int("durationSeconds") ?: row("meta")?.int("durationSeconds"),
    )
}
