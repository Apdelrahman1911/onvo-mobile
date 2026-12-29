package me.onvo.domain.build

import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import me.onvo.core.error.AppError
import me.onvo.core.error.status

// ---------------------------------------------------------------------------
// ONVO Cloud Builder Machine, Sign-In, AI Choices, and Sessions (/v3/build/*)
// ---------------------------------------------------------------------------

/** `GET/POST build/machine`: state of the creator's private build machine. */
data class BuildMachine(
    val state: State,
    val step: Step? = null,
    val agent: String? = null,
    /** Whether that AI is signed in to the creator's own account. */
    val connected: Boolean = false,
    val agents: ImmutableList<Agent> = persistentListOf(),
) {
    enum class State(
        val wire: String,
    ) {
        Missing("none"),
        Preparing("preparing"),
        Ready("ready"),
        Failed("failed"),
        ;

        companion object {
            fun of(raw: String?): State = entries.firstOrNull { it.wire == raw } ?: Missing
        }
    }

    enum class Step(
        val wire: String,
    ) {
        Machine("machine"),
        Tools("tools"),
        Agent("agent"),
        ;

        companion object {
            fun of(raw: String?): Step? = entries.firstOrNull { it.wire == raw }
        }
    }

    data class Agent(
        val id: String,
        val name: String,
    )

    val name: String get() = agents.firstOrNull { it.id == agent }?.name.orEmpty()
}

data class BuildAiOption(
    val value: String,
    val label: String,
)

data class BuildAiField(
    val key: String,
    val options: ImmutableList<BuildAiOption> = persistentListOf(),
)

data class BuildAiModel(
    val id: String,
    val label: String? = null,
    val description: String? = null,
    val isDefault: Boolean = false,
    val fast: Boolean? = null,
    val reasoningEfforts: ImmutableList<BuildAiOption> = persistentListOf(),
    val defaultReasoningEffort: String? = null,
) {
    val displayLabel: String get() = label?.takeIf(String::isNotBlank) ?: id
}

/** `GET build/machine/ai`: models & effort/fast settings of the creator's connected AI. */
data class BuildAiChoices(
    val switches: Boolean = false,
    val fields: ImmutableList<BuildAiField> = persistentListOf(),
    val models: ImmutableList<BuildAiModel> = persistentListOf(),
)

/** `GET build/machine/sign-in` + `POST build/machine/sign-in(/step)`. */
data class BuildSignIn(
    val agent: String? = null,
    val connected: Boolean = false,
    val detail: String? = null,
    val methods: ImmutableList<Method> = persistentListOf(),
) {
    data class Field(
        val key: String,
        val label: String,
        val type: String,
        val required: Boolean = false,
        val placeholder: String? = null,
        val help: String? = null,
        val options: ImmutableList<BuildAiOption> = persistentListOf(),
    ) {
        val isSecret: Boolean get() = type == "secret"
    }

    data class Method(
        val id: String,
        val label: String,
        val help: String? = null,
        val interactive: Boolean = false,
        val fields: ImmutableList<Field> = persistentListOf(),
    )

    data class Step(
        val status: Status,
        val flow: String? = null,
        val url: String? = null,
        val code: String? = null,
        val message: String? = null,
        val fields: ImmutableList<Field>? = null,
    ) {
        enum class Status(
            val wire: String,
        ) {
            NeedsInput("needs_input"),
            Pending("pending"),
            Complete("complete"),
            ;

            companion object {
                fun of(raw: String?): Status = entries.firstOrNull { it.wire == raw } ?: Pending
            }
        }

        /** Only allow `https://` URLs returned by a build machine. */
        val safeHttpsUrl: String? get() = url?.takeIf { it.startsWith("https://", ignoreCase = true) }

        /** Later poll answers may omit url/code/fields that must stay visible. */
        fun after(previous: Step?): Step = copy(
            flow = flow ?: previous?.flow,
            url = url ?: previous?.url,
            code = code ?: previous?.code,
            fields = fields ?: previous?.fields,
        )
    }
}

/** One build chat as `/v3/build/sessions` lists it. */
data class BuildSession(
    val id: String,
    val title: String,
    /** The game project ID once registered by the agent. */
    val game: String? = null,
    /** The newest staged version produced in this chat. */
    val version: Int? = null,
    val state: State = State.Idle,
    /** The AI agent (`codex` or `claude-code`). */
    val agent: String? = null,
    /** Optional cover image URL of the game. */
    val image: String? = null,
    val updatedAt: Instant? = null,
    val updatedAtRaw: String = "",
) {
    enum class State(
        val wire: String,
    ) {
        Working("working"),
        Waiting("waiting"),
        Ready("ready"),
        Failed("failed"),
        Idle("idle"),
        ;

        companion object {
            fun of(raw: String?): State = entries.firstOrNull { it.wire == raw } ?: Idle
        }
    }

    /** Counts toward the Build tab attention badge. */
    val needsAttention: Boolean get() = state == State.Working || state == State.Waiting || state == State.Ready

    companion object {
        /** The first words of the idea, until the server names the game. */
        fun titleFrom(idea: String): String {
            val line = idea.lineSequence().firstOrNull().orEmpty().trim()
            if (line.length <= 44) return line.ifEmpty { "New game" }
            val cut = line.take(44)
            val space = cut.lastIndexOf(' ')
            return (if (space > 0) cut.substring(0, space) else cut) + "…"
        }
    }
}

/** Structured JSON output of `games_stage` and `games_reuse_build` tools. */
data class StagedVersion(
    val game: String,
    val version: Int,
    val title: String,
    val sha256: String,
    val images: ImmutableList<String> = persistentListOf(),
)

/** True when `POST /v3/build/sessions` returned 409 `{ details: { reason: "connect" } }`. */
val AppError.needsBuilder: Boolean
    get() = status == 409 && refusal?.reason == "connect"

// ---------------------------------------------------------------------------
// Native MindWire Protocol Models (/v3/build/sessions/{id}/agent/*)
// ---------------------------------------------------------------------------

data class MindwireCapabilities(
    val cancel: Boolean = false,
    val respond: Boolean = false,
    val input: Boolean = false,
    val queuedInput: Boolean = false,
    val imageInput: Boolean = false,
    val toolEvents: Boolean = false,
    val models: Boolean = false,
    val setModel: Boolean = false,
)

data class MindwireAgentInfo(
    val version: String? = null,
    val agentType: String? = null,
    val name: String? = null,
    val installedVersion: String? = null,
    val configured: Boolean = false,
    val capabilities: MindwireCapabilities = MindwireCapabilities(),
    val fields: ImmutableList<BuildAiField> = persistentListOf(),
)

data class MindwireAttachment(
    val artifactId: String? = null,
    val name: String,
    val mime: String,
    val dataBase64: String? = null,
    val bytes: Int? = null,
)

data class MindwireTurnOptions(
    val model: String? = null,
    val reasoningEffort: String? = null,
    val fast: Boolean? = null,
    val attachments: List<MindwireAttachment> = emptyList(),
)

data class MindwireFileChange(
    val path: String,
    val kind: String? = null,
    val additions: Int? = null,
    val deletions: Int? = null,
    val diff: String? = null,
)

data class MindwireToolCall(
    val id: String,
    val name: String? = null,
    val status: Status = Status.Running,
    val inputJson: String? = null,
    val output: String? = null,
    val isError: Boolean = false,
    val shellCommand: String? = null,
    val detail: String? = null,
    val changes: ImmutableList<MindwireFileChange> = persistentListOf(),
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
) {
    enum class Status { Running, Completed, Failed }

    val shortName: String get() = name.orEmpty().substringAfterLast("__").lowercase()

    val isShellCommand: Boolean
        get() = shellCommand != null || shortName in SHELL_TOOLS

    companion object {
        private val SHELL_TOOLS = setOf("bash", "shell", "exec", "command", "run_command", "terminal")
    }
}

data class MindwireQuestionOption(
    val label: String,
    val value: String = label,
    val description: String? = null,
)

data class MindwireQuestion(
    val id: String,
    val header: String? = null,
    val question: String,
    val multiSelect: Boolean = false,
    val options: ImmutableList<MindwireQuestionOption> = persistentListOf(),
)

data class MindwireInteraction(
    val id: String,
    val kind: Kind = Kind.Question,
    val title: String? = null,
    val message: String? = null,
    val toolName: String? = null,
    val status: Status = Status.Pending,
    val questions: ImmutableList<MindwireQuestion> = persistentListOf(),
    val summary: String? = null,
) {
    enum class Kind { Approval, Question, Input }

    enum class Status { Pending, Resolved, Cancelled }
}

sealed interface MindwireInteractionReply {
    data class Approve(
        val interactionId: String,
        val approved: Boolean,
        val reason: String? = null,
    ) : MindwireInteractionReply

    data class Answers(
        val interactionId: String,
        val answers: Map<String, List<String>>,
        val text: String? = null,
    ) : MindwireInteractionReply
}

/** One ordered segment inside a MindWire message or active run. */
sealed interface MindwirePart {
    val id: String

    data class Text(
        override val id: String,
        val text: String,
    ) : MindwirePart

    data class Thinking(
        override val id: String,
        val text: String,
        val durationSeconds: Int? = null,
        val isStreaming: Boolean = false,
    ) : MindwirePart

    data class Tool(
        override val id: String,
        val call: MindwireToolCall,
    ) : MindwirePart

    data class Prompt(
        override val id: String,
        val interaction: MindwireInteraction,
    ) : MindwirePart

    data class Compaction(
        override val id: String,
        val summary: String? = null,
    ) : MindwirePart

    data class StatusNote(
        override val id: String,
        val text: String,
    ) : MindwirePart
}

data class MindwireMessage(
    val id: String,
    val role: Role,
    val text: String = "",
    val parts: ImmutableList<MindwirePart> = persistentListOf(),
    val attachments: ImmutableList<MindwireAttachment> = persistentListOf(),
    val createdAt: Instant? = null,
    val isError: Boolean = false,
) {
    enum class Role { User, Assistant, System }
}

data class MindwireMessagePage(
    val messages: ImmutableList<MindwireMessage> = persistentListOf(),
    val hasMore: Boolean = false,
    val before: String? = null,
    val revision: String? = null,
    val notModified: Boolean = false,
)

data class MindwireUserInput(
    val id: String,
    val text: String,
    val status: String = "queued",
    val attachments: ImmutableList<MindwireAttachment> = persistentListOf(),
)

data class MindwireRun(
    val id: String,
    val chatId: String? = null,
    val status: Status = Status.Running,
    val model: String? = null,
    val error: String? = null,
    val inputs: ImmutableList<MindwireUserInput> = persistentListOf(),
) {
    enum class Status { Running, Completed, Failed, Cancelled }

    val isActive: Boolean get() = status == Status.Running
}

data class MindwireRunSnapshot(
    val run: MindwireRun,
    val sequence: Long = 0L,
    val parts: ImmutableList<MindwirePart> = persistentListOf(),
    val statusMessage: String? = null,
    val error: String? = null,
)

/** One SSE event emitted by `GET /v3/build/sessions/{id}/agent/runs/{runId}/stream`. */
data class MindwireEvent(
    val type: Type,
    val sequence: Long? = null,
    val replay: Boolean = false,
    val itemId: String? = null,
    val text: String? = null,
    val delta: String? = null,
    val tool: MindwireToolCall? = null,
    val interaction: MindwireInteraction? = null,
    val input: MindwireUserInput? = null,
    val error: String? = null,
    val statusMessage: String? = null,
    val durationSeconds: Int? = null,
) {
    enum class Type(
        val wire: String,
    ) {
        Session("session"),
        Text("text"),
        Thinking("thinking"),
        ToolUse("tool_use"),
        ToolResult("tool_result"),
        Interaction("interaction"),
        Input("input"),
        Status("status"),
        Compaction("compaction"),
        Continuation("continuation"),
        Result("result"),
        Error("error"),
        Unknown("unknown"),
        ;

        companion object {
            fun of(raw: String?): Type = entries.firstOrNull { it.wire == raw } ?: Unknown
        }
    }
}
