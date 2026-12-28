package me.onvo.feature.studio.handoff

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.error.status
import me.onvo.core.result.AppResult
import me.onvo.core.result.getOrNull
import me.onvo.core.text.Strings
import me.onvo.domain.agents.AgentAccess
import me.onvo.domain.agents.AgentConsent
import me.onvo.domain.agents.AgentLink
import me.onvo.domain.agents.AgentProblem
import me.onvo.domain.agents.AgentType
import me.onvo.domain.agents.AgentWords
import me.onvo.domain.agents.AgentsRepository
import me.onvo.domain.build.AgentBriefing
import me.onvo.domain.build.BuildRepository
import me.onvo.domain.games.GameAddress
import me.onvo.domain.session.SessionGeneration
import me.onvo.feature.studio.plan.PlanPicture
import me.onvo.mvi.MviViewModel

enum class HandoffStage { Loading, Failed, Start, Waiting, Expired, Connected }

/** Nothing in here is a secret: the link with its key never enters the state. */
@Immutable
data class HandoffState(
    val stage: HandoffStage = HandoffStage.Loading,
    val error: AppError? = null,
    /** When the link ends. */
    val until: Instant? = null,
    val isWorking: Boolean = false,
    /** The key of a text. */
    val problem: String? = null,
    /** An agent is connected, but not for this game. */
    val hasOtherAgent: Boolean = false,
    /** The agent got the brief together with its link, so there is nothing left to send. */
    val hasBrief: Boolean = false,
    val hasCopied: Boolean = false,
    /** The version that an agent sent while the sheet was open. */
    val arrived: Int? = null,
    /** What a connected agent gets. There is no key in it. */
    val instructions: String = "",
    val agentType: AgentType? = null,
) {
    val showsAgentPicker: Boolean get() = stage == HandoffStage.Start || stage == HandoffStage.Expired
}

sealed interface HandoffIntent {
    data object Retry : HandoffIntent

    /** The sheet is in front. Copying leads to another app, and coming back asks right away. */
    data class Watch(
        val isInFront: Boolean,
    ) : HandoffIntent

    data object Copy : HandoffIntent

    data object Share : HandoffIntent

    data class ChooseAgent(
        val type: AgentType,
    ) : HandoffIntent

    data object CancelLink : HandoffIntent
}

sealed interface HandoffEffect {
    /** @property until set for a text with a key, which leaves the clipboard then. */
    class Copy(
        val text: String,
        val until: Instant?,
        val requestId: String? = null,
    ) : HandoffEffect

    class Share(
        val text: String,
        val requestId: String? = null,
    ) : HandoffEffect

    data object Connected : HandoffEffect

    data object Arrived : HandoffEffect
}

/** What the sheet is opened with. */
@Immutable
class Handoff(
    val briefing: AgentBriefing,
    val picture: PlanPicture? = null,
)

/**
 * Gives a brief to an AI agent: one that is connected already, or a new one through a link that
 * works once. Only the request ID is kept for renewal and cancellation.
 */
class HandoffViewModel(
    private val handoff: Handoff,
    private val agents: AgentsRepository,
    private val builds: BuildRepository,
    private val clock: Clock = Clock.System,
    private val site: String = GameAddress.SITE,
) : MviViewModel<HandoffState, HandoffIntent, HandoffEffect>(HandoffState()) {
    private val briefing = handoff.briefing
    private var scopes = briefing.scopes(emptyList())
    private val login = SessionGeneration.current
    private var pendingId: String? = null
    private var access: AgentAccess? = null
    private var watching: Job? = null
    private var copied: Job? = null

    init {
        viewModelScope.launch {
            SessionGeneration.state.first { it != login }
            pendingId = null
            access = null
            update { HandoffState() }
            viewModelScope.coroutineContext.cancelChildren()
        }
        viewModelScope.launch { load() }
    }

    /** A queued copy or share is valid only for the same login and the same pending code. */
    internal fun canDeliver(effect: HandoffEffect): Boolean {
        if (login != SessionGeneration.current) return false
        val requestId =
            when (effect) {
                is HandoffEffect.Copy -> effect.requestId
                is HandoffEffect.Share -> effect.requestId
                else -> null
            } ?: return true
        return requestId == pendingId && (state.value.until ?: Instant.DISTANT_PAST) > clock.now()
    }

    override fun onIntent(intent: HandoffIntent) {
        if (login != SessionGeneration.current) return
        when (intent) {
            HandoffIntent.Retry -> viewModelScope.launch { load() }
            is HandoffIntent.Watch -> {
                watching?.cancel()
                if (intent.isInFront) watching = viewModelScope.launch { watch() }
            }
            HandoffIntent.Copy -> viewModelScope.launch { copy() }
            is HandoffIntent.ChooseAgent -> update { if (showsAgentPicker && !isWorking) copy(agentType = intent.type) else this }
            HandoffIntent.Share ->
                viewModelScope.launch {
                    val text = if (access != null) state.value.instructions else message()?.first
                    if (text != null) send(HandoffEffect.Share(text, pendingId))
                }
            HandoffIntent.CancelLink -> viewModelScope.launch { cancelLink() }
        }
    }

    // Who can build

    private suspend fun load() {
        if (state.value.stage == HandoffStage.Failed) update { copy(stage = HandoffStage.Loading, error = null) }
        val permissions = viewModelScope.async { agents.permissions() }
        when (val connections = agents.load()) {
            is AppResult.Success -> {
                // Without the list of the server the known one is used.
                scopes =
                    briefing.scopes(
                        permissions
                            .await()
                            .getOrNull()
                            ?.templates
                            ?.get("build")
                            .orEmpty(),
                    )
                take(connections.value)
                update { if (stage == HandoffStage.Loading) copy(stage = HandoffStage.Start) else this }
                showInstructions()
            }
            is AppResult.Failure ->
                update {
                    if (stage ==
                        HandoffStage.Loading
                    ) {
                        copy(stage = HandoffStage.Failed, error = connections.error)
                    } else {
                        this
                    }
                }
        }
    }

    /** First for the agent, then for what it makes. */
    private suspend fun watch() {
        val versions =
            viewModelScope.launch {
                builds.newVersions(briefing.game).collect {
                    update { copy(arrived = it) }
                    send(HandoffEffect.Arrived)
                }
            }
        try {
            // Coming back asks right away.
            while (true) {
                if (state.value.stage == HandoffStage.Waiting) {
                    val requested = pendingId
                    val connections = agents.load().getOrNull()
                    if (connections != null && pendingId == requested && !state.value.isWorking) take(connections)
                    val until = state.value.until
                    if (state.value.stage == HandoffStage.Waiting && until != null && until <= clock.now()) {
                        pendingId = null
                        update { copy(stage = HandoffStage.Expired, hasCopied = false, until = null) }
                    }
                }
                delay(3500.milliseconds)
            }
        } finally {
            versions.cancel()
        }
    }

    private fun take(connections: List<AgentAccess>) {
        val now = clock.now()
        update { copy(hasOtherAgent = connections.any { it.isConnected(now) }) }
        val mine = connections.firstOrNull { it.id == pendingId && it.isConnected(now) }
        val found = mine ?: connections.firstOrNull { briefing.canBuild(it, now) }
        val wasWaiting = state.value.stage == HandoffStage.Waiting
        if (found == null) {
            if (wasWaiting && state.value.until?.let { it > now } == true && connections.none { it.id == pendingId && it.isPending(now) }) {
                clearPending()
            }
            return
        }
        access = found
        pendingId = null
        update {
            copy(
                stage = HandoffStage.Connected,
                until = null,
                problem = null,
                hasCopied = hasCopied && !wasWaiting,
                hasBrief =
                    hasBrief || wasWaiting,
            )
        }
        showInstructions()
        if (wasWaiting) send(HandoffEffect.Connected)
    }

    // Text

    private fun showInstructions() {
        val lines =
            access?.let { briefing.lines(it.scopes.toSet(), it.accountWide, site) }
                ?: briefing.lines(scopes.toSet(), isAccountWide = false, web = site, includeConnection = false)
        val text =
            lines.joinToString("\n\n") { line ->
                if (line.key.isEmpty()) line.values["text"].orEmpty() else Strings.text(line.key, Strings.language.value, line.values)
            }
        update { copy(instructions = text) }
    }

    private suspend fun copy() {
        if (access != null) {
            send(HandoffEffect.Copy(state.value.instructions, until = null))
            showCopied(forGood = false)
        } else {
            val (text, until) = message() ?: return
            send(HandoffEffect.Copy(text, until, pendingId))
            showCopied(forGood = true)
        }
    }

    private fun showCopied(forGood: Boolean) {
        copied?.cancel()
        update { copy(hasCopied = true) }
        if (forGood) return
        copied =
            viewModelScope.launch {
                delay(4.seconds)
                if (isActive) update { copy(hasCopied = false) }
            }
    }

    /** Each explicit copy or share rotates the pending code, keeping the same game and access. */
    private suspend fun message(): Pair<String, Instant>? {
        if (state.value.isWorking || login != SessionGeneration.current) return null
        val replaced = pendingId?.takeIf { state.value.until?.let { until -> until > clock.now() } == true }
        update { copy(isWorking = true, problem = null) }
        val answer = agents.createLink(AgentConsent.Custom(scopes, briefing.game), replaced, state.value.agentType)
        if (login != SessionGeneration.current) return null
        update { copy(isWorking = false) }
        return when (answer) {
            is AppResult.Success -> {
                val until = answer.value.pendingUntil ?: (clock.now() + 10.minutes)
                pendingId = answer.value.id
                update { copy(stage = HandoffStage.Waiting, until = until) }
                text(answer.value) to until
            }
            is AppResult.Failure -> {
                val wasReplaced = answer.error.status == 409 && replaced != null
                if (wasReplaced) changed() else update { copy(problem = AgentProblem.of(answer.error).textKey) }
                null
            }
        }
    }

    private fun text(link: AgentLink): String = AgentWords.pairing(link, state.value.instructions)

    /** The link was used or removed in the meantime. */
    private fun clearPending() {
        pendingId = null
        update { copy(problem = "agents.connect.changed", stage = HandoffStage.Start, until = null, hasCopied = false) }
    }

    private suspend fun changed() {
        clearPending()
        load()
    }

    private suspend fun cancelLink() {
        val old = pendingId ?: return
        if (state.value.isWorking) return
        update { copy(isWorking = true, problem = null) }
        val answer = agents.revoke(old, onlyPending = true)
        update { copy(isWorking = false) }
        when (answer) {
            is AppResult.Success -> {
                pendingId = null
                update { copy(stage = HandoffStage.Start, until = null, hasCopied = false) }
            }
            is AppResult.Failure ->
                // An agent was faster, or the link is over.
                if (answer.error.status == 404 || answer.error.status == 409) {
                    changed()
                } else {
                    update { copy(problem = AgentProblem.of(answer.error).textKey) }
                }
        }
    }
}
