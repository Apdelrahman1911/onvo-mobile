package me.onvo.feature.studio.connect

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.error.status
import me.onvo.core.result.AppResult
import me.onvo.domain.build.BuildMachine
import me.onvo.domain.build.BuildSignIn
import me.onvo.domain.build.BuilderRepository

@Immutable
data class BuilderConnectState(
    val machine: BuildMachine? = null,
    val signIn: BuildSignIn? = null,
    val method: BuildSignIn.Method? = null,
    val step: BuildSignIn.Step? = null,
    val isWorking: Boolean = false,
    val isChoosing: Boolean = false,
    val problem: AppError? = null,
) {
    enum class Stage { Loading, Failed, Choose, Preparing, Broken, Ways, Step, Connected }

    val isConnected: Boolean get() = machine?.connected == true

    val stage: Stage
        get() {
            val m = machine ?: return if (problem == null) Stage.Loading else Stage.Failed
            if (isChoosing) return Stage.Choose
            return when (m.state) {
                BuildMachine.State.Missing -> Stage.Choose
                BuildMachine.State.Preparing -> Stage.Preparing
                BuildMachine.State.Failed -> Stage.Broken
                BuildMachine.State.Ready ->
                    when {
                        m.connected -> Stage.Connected
                        step != null -> Stage.Step
                        signIn != null -> Stage.Ways
                        problem == null -> Stage.Loading
                        else -> Stage.Failed
                    }
            }
        }

    val fields: List<BuildSignIn.Field>
        get() {
            val s = step ?: return emptyList()
            if (s.status != BuildSignIn.Step.Status.NeedsInput) return emptyList()
            return s.fields ?: method?.fields.orEmpty()
        }

    val usualMethods: List<BuildSignIn.Method>
        get() {
            val all = signIn?.methods.orEmpty()
            val usual = all.filter { it.interactive || it.id == "apiKey" }
            return if (usual.isEmpty()) all else usual
        }

    val canChange: Boolean
        get() {
            val m = machine ?: return false
            return m.state != BuildMachine.State.Missing && m.agents.size > 1
        }

    fun answers(typed: Map<String, String>): Map<String, String>? {
        val result = linkedMapOf<String, String>()
        for (field in fields) {
            val value = (typed[field.key] ?: field.options.firstOrNull()?.value.orEmpty()).trim()
            if (value.isNotEmpty()) {
                result[field.key] = value
            } else if (field.required) {
                return null
            }
        }
        return result.takeIf { it.isNotEmpty() }
    }
}

/**
 * State machine for connecting the creator's AI (Codex / Claude Code) on their private
 * ONVO build machine, matching `BuilderModel.swift`.
 */
class BuilderConnectViewModel(
    private val builder: BuilderRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(BuilderConnectState())
    val state: StateFlow<BuilderConnectState> = _state.asStateFlow()

    private var watchJob: Job? = null

    fun startWatching() {
        watchJob?.cancel()
        watchJob =
            viewModelScope.launch {
                load()
                while (true) {
                    delay(3_000L)
                    val s = _state.value
                    if (!s.isWorking) {
                        if (s.stage == BuilderConnectState.Stage.Preparing || s.stage == BuilderConnectState.Stage.Loading) {
                            load()
                        } else if (s.stage == BuilderConnectState.Stage.Step && s.step?.status == BuildSignIn.Step.Status.Pending) {
                            pollStep()
                        }
                    }
                }
            }
    }

    fun stopWatching() {
        watchJob?.cancel()
        watchJob = null
    }

    fun toggleChoosing() {
        _state.update { it.copy(isChoosing = !it.isChoosing, problem = null) }
    }

    fun resetChoosing() {
        _state.update { it.copy(isChoosing = false) }
    }

    fun back() {
        _state.update { it.copy(method = null, step = null, problem = null) }
    }

    suspend fun load() {
        if (_state.value.machine == null || _state.value.signIn == null) {
            _state.update { it.copy(problem = null) }
        }
        when (val mRes = builder.machine()) {
            is AppResult.Success -> {
                if (_state.value.isWorking) return
                val machine = mRes.value
                take(machine)
                if (machine.state == BuildMachine.State.Ready && !machine.connected && _state.value.signIn == null) {
                    when (val sRes = builder.signIn()) {
                        is AppResult.Success -> {
                            if (_state.value.isWorking || _state.value.machine?.agent != machine.agent) return
                            if (sRes.value.connected) {
                                (builder.machine() as? AppResult.Success)?.value?.let(::take)
                            } else {
                                _state.update { it.copy(signIn = sRes.value) }
                            }
                        }
                        is AppResult.Failure -> {
                            if (_state.value.stage == BuilderConnectState.Stage.Loading) {
                                _state.update { it.copy(problem = sRes.error) }
                            }
                        }
                    }
                }
            }
            is AppResult.Failure -> {
                if (_state.value.stage == BuilderConnectState.Stage.Loading) {
                    _state.update { it.copy(problem = mRes.error) }
                }
            }
        }
    }

    fun prepare(agent: String) {
        work {
            when (val res = builder.prepare(agent)) {
                is AppResult.Success -> {
                    take(res.value)
                    _state.update { it.copy(isChoosing = false) }
                }
                is AppResult.Failure -> _state.update { it.copy(problem = res.error) }
            }
        }
    }

    fun begin(method: BuildSignIn.Method) {
        work {
            when (val res = builder.beginSignIn(method.id)) {
                is AppResult.Success -> {
                    _state.update { it.copy(method = method, step = null) }
                    advance(res.value)
                }
                is AppResult.Failure -> _state.update { it.copy(problem = res.error) }
            }
        }
    }

    fun submit(
        values: Map<String, String>,
        onAccepted: () -> Unit = {},
    ) {
        work {
            when (val res = builder.continueSignIn(_state.value.step?.flow, values)) {
                is AppResult.Success -> {
                    advance(res.value)
                    onAccepted()
                }
                is AppResult.Failure -> _state.update { it.copy(problem = res.error) }
            }
        }
    }

    fun signOut() {
        work {
            when (val res = builder.signOut()) {
                is AppResult.Success -> {
                    (builder.machine() as? AppResult.Success)?.value?.let(::take)
                    load()
                }
                is AppResult.Failure -> _state.update { it.copy(problem = res.error) }
            }
        }
    }

    fun removeMachine(onRemoved: () -> Unit = {}) {
        work {
            when (val res = builder.removeMachine()) {
                is AppResult.Success -> {
                    _state.update { it.copy(signIn = null, method = null, step = null) }
                    (builder.machine() as? AppResult.Success)?.value?.let(::take)
                    onRemoved()
                }
                is AppResult.Failure -> _state.update { it.copy(problem = res.error) }
            }
        }
    }

    private suspend fun pollStep() {
        val flow = _state.value.step?.flow
        when (val res = builder.continueSignIn(flow)) {
            is AppResult.Success -> {
                if (!_state.value.isWorking && _state.value.step?.status == BuildSignIn.Step.Status.Pending && _state.value.step?.flow == flow) {
                    advance(res.value)
                }
            }
            is AppResult.Failure -> {
                val code = res.error.status
                if (_state.value.step?.flow == flow && code != null && code in 400..499 && code != 429) {
                    back()
                    _state.update { it.copy(problem = res.error) }
                }
            }
        }
    }

    private suspend fun advance(next: BuildSignIn.Step) {
        _state.update { it.copy(step = next.after(it.step)) }
        if (next.status == BuildSignIn.Step.Status.Complete) {
            (builder.machine() as? AppResult.Success)?.value?.let(::take)
            if (!_state.value.isConnected) {
                _state.update { it.copy(method = null, step = null, signIn = null) }
            }
        }
    }

    private fun take(next: BuildMachine) {
        _state.update { current ->
            val clearSignIn = next.agent != current.machine?.agent || next.state != BuildMachine.State.Ready || next.connected
            current.copy(
                machine = next,
                signIn = if (clearSignIn) null else current.signIn,
                method = if (clearSignIn) null else current.method,
                step = if (clearSignIn) null else current.step,
            )
        }
    }

    private fun work(action: suspend () -> Unit) {
        if (_state.value.isWorking) return
        viewModelScope.launch {
            _state.update { it.copy(isWorking = true, problem = null) }
            try {
                action()
            } finally {
                _state.update { it.copy(isWorking = false) }
            }
        }
    }
}
