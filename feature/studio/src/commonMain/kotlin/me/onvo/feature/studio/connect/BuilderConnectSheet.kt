package me.onvo.feature.studio.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.core.error.status
import me.onvo.core.text.Strings
import me.onvo.design.components.ActionRow
import me.onvo.design.components.EmptyState
import me.onvo.design.components.GroupedSection
import me.onvo.design.components.Hint
import me.onvo.design.components.HintTone
import me.onvo.design.components.OnvoTextField
import me.onvo.design.components.RowAccessory
import me.onvo.design.components.cardSurface
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.ConfirmDialog
import me.onvo.design.controls.IconButton
import me.onvo.design.controls.IconButtonSurface
import me.onvo.design.controls.LocalToasts
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.SheetHeader
import me.onvo.design.haptics.Haptic
import me.onvo.design.haptics.rememberHaptics
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.build.BuildMachine
import me.onvo.domain.build.BuildSignIn
import me.onvo.feature.studio.chat.BuildDesk
import me.onvo.feature.studio.chat.BuilderAgentBadge
import me.onvo.navigation.LocalNavigator
import me.onvo.platform.system.Clipboard
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Connects the creator's AI (Codex / Claude Code) on their private ONVO build machine,
 * matching `BuilderSheet.swift`.
 */
@Composable
internal fun BuilderConnectRoot(
    isIdeaWaiting: Boolean,
    model: BuilderConnectViewModel = koinViewModel(),
    desk: BuildDesk = koinInject(),
    clipboard: Clipboard = koinInject(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    val toasts = LocalToasts.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()

    var showsAllWays by rememberSaveable { mutableStateOf(false) }
    var asksToRemove by rememberSaveable { mutableStateOf(false) }
    val typed = remember { mutableStateMapOf<String, String>() }

    LifecycleResumeEffect(model) {
        model.startWatching()
        onPauseOrDispose { model.stopWatching() }
    }
    DisposableEffect(model) {
        onDispose { model.resetChoosing() }
    }
    LaunchedEffect(state.stage) { typed.clear() }
    LaunchedEffect(state.isConnected) {
        if (state.isConnected) {
            haptics.play(Haptic.Success)
            val name = state.machine?.name.orEmpty()
            toasts.success(Strings.text("build.connect.with", "name" to name))
            if (isIdeaWaiting) navigator.dismiss()
        }
    }

    val name = state.machine?.name.orEmpty()
    val title =
        when (state.stage) {
            BuilderConnectState.Stage.Loading, BuilderConnectState.Stage.Failed, BuilderConnectState.Stage.Choose ->
                tr("build.connect.title")
            BuilderConnectState.Stage.Preparing -> tr("build.connect.preparing.title")
            BuilderConnectState.Stage.Broken -> tr("build.connect.broken.title")
            BuilderConnectState.Stage.Ways, BuilderConnectState.Stage.Step -> tr("build.connect.signIn", "name" to name)
            BuilderConnectState.Stage.Connected -> tr("build.connect.row")
        }

    Column(Modifier.fillMaxWidth()) {
        SheetHeader(title)
        if (state.stage == BuilderConnectState.Stage.Failed && state.problem != null) {
            Box(Modifier.fillMaxWidth().heightIn(min = 240.dp), contentAlignment = Alignment.Center) {
                EmptyState(title = tr("common.error"), icon = OnvoIcon.Alert) {
                    OnvoButton(
                        title = tr("common.retry"),
                        onClick = { scope.launch { model.load() } },
                        icon = OnvoIcon.Refresh,
                        kind = ButtonKind.Secondary,
                    )
                }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = OnvoSpacing.page)
                        .padding(bottom = OnvoSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xl),
            ) {
                when (state.stage) {
                    BuilderConnectState.Stage.Loading, BuilderConnectState.Stage.Failed -> {
                        Box(Modifier.fillMaxWidth().heightIn(min = 160.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = OnvoTheme.colors.accent)
                        }
                    }

                    BuilderConnectState.Stage.Choose -> {
                        LeadText("build.connect.body")
                        GroupedSection(isRaised = true) {
                            state.machine?.agents.orEmpty().forEach { agent ->
                                ActionRow(
                                    title = agent.name,
                                    detail = agentSubtitle(agent.id),
                                    onClick = { if (!state.isWorking) model.prepare(agent.id) },
                                    leading = { BuilderAgentBadge(agent = agent.id, size = 36.dp) },
                                    accessory = if (state.machine?.agent == agent.id) RowAccessory.Check else RowAccessory.Chevron,
                                )
                            }
                        }
                    }

                    BuilderConnectState.Stage.Preparing -> {
                        LeadText("build.connect.preparing.body")
                        val steps = BuildMachine.Step.entries
                        val currentIndex = steps.indexOf(state.machine?.step).coerceAtLeast(0)
                        Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.lg)) {
                            steps.forEachIndexed { index, step ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                        when {
                                            index < currentIndex ->
                                                Icon(OnvoIcon.Check, label = null, size = 20.dp, tint = OnvoTheme.colors.accent)
                                            index == currentIndex ->
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = OnvoTheme.colors.accent,
                                                )
                                            else ->
                                                Box(Modifier.size(6.dp).clip(CircleShape).background(OnvoTheme.colors.textTertiary))
                                        }
                                    }
                                    Text(
                                        text = tr("build.connect.step.${step.wire}", "name" to name),
                                        style = OnvoTheme.type.callout,
                                        color = if (index > currentIndex) OnvoTheme.colors.textSecondary else OnvoTheme.colors.text,
                                    )
                                }
                            }
                        }
                    }

                    BuilderConnectState.Stage.Broken -> {
                        LeadText("build.connect.broken.body")
                        OnvoButton(
                            title = tr("common.retry"),
                            onClick = { state.machine?.agent?.let(model::prepare) },
                            icon = OnvoIcon.Refresh,
                            size = ButtonSize.Large,
                            fullWidth = true,
                            isLoading = state.isWorking,
                        )
                    }

                    BuilderConnectState.Stage.Ways -> {
                        val all = state.signIn?.methods.orEmpty()
                        val shown = if (showsAllWays) all else state.usualMethods
                        LeadText("build.connect.private")
                        GroupedSection(isRaised = true) {
                            shown.forEach { method ->
                                ActionRow(
                                    title = methodLabel(state.machine?.agent, method),
                                    onClick = { if (!state.isWorking) model.begin(method) },
                                    accessory = RowAccessory.Chevron,
                                )
                            }
                        }
                        val company =
                            when (state.machine?.agent) {
                                "claude-code" -> "Anthropic"
                                "codex" -> "OpenAI"
                                else -> name
                            }
                        Hint(tr("build.connect.consent", "company" to company), icon = OnvoIcon.Info)
                        if (shown.size < all.size) {
                            OnvoButton(tr("build.connect.more"), { showsAllWays = true }, kind = ButtonKind.Plain)
                        }
                    }

                    BuilderConnectState.Stage.Step -> {
                        val step = state.step
                        val url = step?.safeHttpsUrl
                        if (url != null) {
                            LeadText(if (step.code == null) "build.connect.page.paste" else "build.connect.page.code")
                            step.code?.let { code ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().cardSurface(isRaised = true).padding(OnvoSpacing.lg),
                                    horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = code,
                                        style = OnvoTheme.type.title2.copy(fontFamily = FontFamily.Monospace),
                                        color = OnvoTheme.colors.text,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        icon = OnvoIcon.Copy,
                                        label = tr("build.connect.copyCode"),
                                        onClick = {
                                            clipboard.copy(code)
                                            haptics.play(Haptic.Success)
                                            toasts.success(Strings.text("build.connect.codeCopied"))
                                        },
                                        surface = IconButtonSurface.Fill,
                                    )
                                }
                            }
                            OnvoButton(
                                title = tr("build.connect.page.open"),
                                onClick = { navigator.openUrl(url) },
                                icon = OnvoIcon.ArrowUpRight,
                                size = ButtonSize.Large,
                                fullWidth = true,
                            )
                        }
                        if (step?.status == BuildSignIn.Step.Status.Pending) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(tr("build.connect.waiting"), style = OnvoTheme.type.callout, color = OnvoTheme.colors.textSecondary)
                            }
                        }
                        if (state.fields.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.lg)) {
                                state.fields.forEach { field ->
                                    val value = typed[field.key] ?: field.options.firstOrNull()?.value.orEmpty()
                                    if (field.options.isNotEmpty()) {
                                        GroupedSection(title = field.label, isRaised = true) {
                                            field.options.forEach { opt ->
                                                ActionRow(
                                                    title = opt.label,
                                                    onClick = { typed[field.key] = opt.value },
                                                    accessory = if (value == opt.value) RowAccessory.Check else RowAccessory.None,
                                                )
                                            }
                                        }
                                    } else {
                                        OnvoTextField(
                                            label = field.label,
                                            text = value,
                                            onTextChange = { typed[field.key] = it },
                                            prompt = field.placeholder.orEmpty(),
                                            hint = field.help,
                                            isSecure = field.isSecret,
                                        )
                                    }
                                }
                                val answers = state.answers(typed)
                                OnvoButton(
                                    title = tr("build.connect.continue"),
                                    onClick = {
                                        if (answers != null) model.submit(answers) { typed.clear() }
                                    },
                                    kind = if (url == null) ButtonKind.Primary else ButtonKind.Secondary,
                                    size = ButtonSize.Large,
                                    fullWidth = true,
                                    isLoading = state.isWorking,
                                    enabled = answers != null,
                                )
                            }
                        }
                        OnvoButton(
                            title = tr("build.connect.back"),
                            onClick = model::back,
                            kind = ButtonKind.Plain,
                            enabled = !state.isWorking,
                        )
                    }

                    BuilderConnectState.Stage.Connected -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BuilderAgentBadge(agent = state.machine?.agent, size = 44.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(name, style = OnvoTheme.type.headline, color = OnvoTheme.colors.text)
                                Text(tr("build.connect.signedIn"), style = OnvoTheme.type.meta, color = OnvoTheme.colors.textSecondary)
                            }
                        }
                        LeadText("build.connect.sleeps")
                        GroupedSection(isRaised = true) {
                            ActionRow(
                                title = tr("build.connect.signOut"),
                                onClick = { if (!state.isWorking) model.signOut() },
                            )
                            ActionRow(
                                title = tr("build.connect.remove"),
                                onClick = { if (!state.isWorking) asksToRemove = true },
                                isDestructive = true,
                            )
                        }
                    }
                }

                state.problem?.let { err ->
                    if (err.status == 422) {
                        Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xs)) {
                            Hint(tr("build.connect.refused"), icon = OnvoIcon.Alert, tone = HintTone.Danger)
                            err.refusal?.message?.let { Hint(it) }
                        }
                    } else {
                        Hint(err.refusal?.message ?: tr("common.error"), icon = OnvoIcon.Alert, tone = HintTone.Danger)
                    }
                }

                if (state.canChange) {
                    OnvoButton(
                        title = tr(if (state.isChoosing) "build.connect.keep" else "build.connect.other"),
                        onClick = model::toggleChoosing,
                        kind = ButtonKind.Plain,
                        enabled = !state.isWorking,
                    )
                }
            }
        }
    }

    if (asksToRemove) {
        ConfirmDialog(
            title = tr("build.connect.remove.title"),
            message = tr("build.connect.remove.body"),
            confirmTitle = tr("build.connect.remove"),
            onConfirm = {
                asksToRemove = false
                model.removeMachine { scope.launch { desk.load(again = true) } }
            },
            onDismiss = { asksToRemove = false },
            isDestructive = true,
        )
    }
}

@Composable
private fun LeadText(key: String) {
    Text(tr(key), style = OnvoTheme.type.callout, color = OnvoTheme.colors.textSecondary)
}

@Composable
private fun agentSubtitle(agentId: String): String? = when (agentId) {
    "codex" -> tr("build.connect.codex")
    "claude-code" -> tr("build.connect.claude")
    else -> null
}

@Composable
private fun methodLabel(
    agentId: String?,
    method: BuildSignIn.Method,
): String = when (agentId to method.id) {
    "claude-code" to "login" -> tr("build.connect.way.claude")
    "codex" to "loginDevice" -> tr("build.connect.way.chatgpt")
    "claude-code" to "apiKey" -> tr("build.connect.way.anthropicKey")
    "codex" to "apiKey" -> tr("build.connect.way.openaiKey")
    else -> method.label
}
