package me.onvo.feature.studio.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import me.onvo.core.error.isOffline
import me.onvo.core.result.AppResult
import me.onvo.core.result.getOrNull
import me.onvo.core.text.Strings
import me.onvo.design.components.ActionRow
import me.onvo.design.components.Chip
import me.onvo.design.components.ChipRow
import me.onvo.design.components.EmptyState
import me.onvo.design.components.GroupedSection
import me.onvo.design.components.GrowingTextField
import me.onvo.design.components.InfoNote
import me.onvo.design.components.NoteTone
import me.onvo.design.components.OnvoTextField
import me.onvo.design.components.RowAccessory
import me.onvo.design.components.cardSurface
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.ConfirmDialog
import me.onvo.design.controls.IconButton
import me.onvo.design.controls.IconButtonSurface
import me.onvo.design.controls.LocalToasts
import me.onvo.design.controls.MenuEntry
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.OnvoDialog
import me.onvo.design.controls.OnvoMenu
import me.onvo.design.controls.OnvoPage
import me.onvo.design.controls.OnvoSheet
import me.onvo.design.controls.OnvoTopBar
import me.onvo.design.controls.SheetHeader
import me.onvo.design.controls.SheetStyle
import me.onvo.design.controls.pressable
import me.onvo.design.haptics.Haptic
import me.onvo.design.haptics.rememberHaptics
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.media.rememberPhotoPicker
import me.onvo.design.text.autoDirection
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.build.BuildAiModel
import me.onvo.domain.build.BuildSession
import me.onvo.domain.build.MindwireFileChange
import me.onvo.domain.build.MindwireInteraction
import me.onvo.domain.build.MindwireInteractionReply
import me.onvo.domain.build.MindwireMessage
import me.onvo.domain.build.MindwirePart
import me.onvo.domain.build.MindwireToolCall
import me.onvo.domain.build.Project
import me.onvo.domain.build.ProjectBoard
import me.onvo.domain.membership.Membership
import me.onvo.domain.membership.MembershipRepository
import me.onvo.domain.membership.tier
import me.onvo.domain.play.PlayCenter
import me.onvo.domain.play.PlayRequest
import me.onvo.feature.studio.plan.IdeaPreset
import me.onvo.navigation.AppLink
import me.onvo.navigation.LocalNavigator
import me.onvo.navigation.MembershipTopic
import me.onvo.navigation.Route
import me.onvo.navigation.Sheet
import me.onvo.platform.media.MediaFiles
import me.onvo.platform.media.PhotoSpec
import org.koin.compose.koinInject

/**
 * Native CMP MindWire AI Builder Chat screen, matching `BuildChatView.swift`, `BuildChatLook.swift`,
 * and `d8be327b` (AI model/effort/fast selector, photo attachments, and send/stop unified in one card
 * composer + all builds quick-switcher beside the chat).
 */
@Composable
internal fun BuildChatRoot(
    sessionId: String,
    desk: BuildDesk = koinInject(),
    board: ProjectBoard = koinInject(),
    play: PlayCenter = koinInject(),
    membership: MembershipRepository = koinInject(),
    media: MediaFiles = koinInject(),
) {
    val deskState by desk.state.collectAsStateWithLifecycle()
    val boardState by board.state.collectAsStateWithLifecycle()
    val projects = boardState.projects
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(sessionId) {
        if (desk.session(sessionId) == null) desk.load()
        board.load()
    }

    val session = deskState.sessions.firstOrNull { it.id == sessionId }
    if (session == null) {
        OnvoPage(
            topBar = { OnvoTopBar(title = tr("build.chats.title"), onBack = navigator::back, isLarge = false) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (deskState.isLoading || (deskState.access == BuildDeskState.Access.Unknown && deskState.problem == null)) {
                    CircularProgressIndicator(color = OnvoTheme.colors.accent)
                } else {
                    EmptyState(
                        title = tr("build.chat.missing"),
                        icon = if (deskState.problem?.isOffline == true) OnvoIcon.Offline else OnvoIcon.Chats,
                    ) {
                        OnvoButton(
                            title = tr("timeline.retry"),
                            onClick = { scope.launch { desk.load(again = true) } },
                            icon = OnvoIcon.Refresh,
                            kind = ButtonKind.Secondary,
                        )
                    }
                }
            }
        }
        return
    }

    val controller = remember(sessionId) { desk.chat(sessionId) }
    val project = remember(projects, session.game) { session.game?.let { id -> projects.firstOrNull { it.id == id } } }

    BuildChatPage(
        desk = desk,
        session = session,
        allSessions = deskState.sessions,
        project = project,
        controller = controller,
        onBack = navigator::back,
        onPlay = { gameId, version -> play.open(PlayRequest(gameId, previewVersion = version)) },
        onShareProject = { gameId -> navigator.open(Route.Project(gameId, AppLink.ProjectSection.Link)) },
        onManageProject = { gameId -> navigator.open(Route.Project(gameId)) },
        onSwitchChat = { otherId ->
            if (otherId != sessionId) navigator.open(Route.BuildChat(otherId))
        },
        onOpenAllChats = { navigator.open(Route.BuildChats) },
        onRequireCreator = {
            if (membership.tier != Membership.Creator) {
                navigator.present(Sheet.Membership(AppLink.Plan.Creator, MembershipTopic.Builder))
            }
        },
        media = media,
    )
}

@Composable
private fun BuildChatPage(
    desk: BuildDesk,
    session: BuildSession,
    allSessions: List<BuildSession>,
    project: Project?,
    controller: MindwireChatController,
    onBack: () -> Unit,
    onPlay: (game: String, version: Int) -> Unit,
    onShareProject: (game: String) -> Unit,
    onManageProject: (game: String) -> Unit,
    onSwitchChat: (String) -> Unit,
    onOpenAllChats: () -> Unit,
    onRequireCreator: () -> Unit,
    media: MediaFiles,
) {
    val chatState by controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val toasts = LocalToasts.current
    val haptics = rememberHaptics()
    val listState = rememberLazyListState()

    var menuOpen by remember { mutableStateOf(false) }
    var isRenaming by rememberSaveable { mutableStateOf(false) }
    var renameText by rememberSaveable { mutableStateOf(session.title) }
    var isDeleting by rememberSaveable { mutableStateOf(false) }
    var showsModelSheet by rememberSaveable { mutableStateOf(false) }
    var showsBuildsDrawer by rememberSaveable { mutableStateOf(false) }

    val photos =
        rememberPhotoPicker { chosen ->
            scope.launch {
                for (item in chosen.take(4)) {
                    val prepared = media.preparePhoto(item, PhotoSpec.Message).getOrNull() ?: continue
                    controller.addPhoto(prepared.bytes, name = "image.jpg", mime = "image/jpeg")
                }
            }
        }

    LaunchedEffect(session.id) {
        desk.opened(session.id)
        controller.connect()
    }
    DisposableEffect(session.id) {
        onDispose { desk.closed(session.id) }
    }
    LifecycleResumeEffect(session.id) {
        if (controller.needsReconnect) scope.launch { controller.connect() }
        onPauseOrDispose {}
    }

    var previousVersion by remember(session.id) { mutableStateOf(session.version) }
    LaunchedEffect(session.version) {
        if (session.version != null && session.version != previousVersion) {
            haptics.play(Haptic.Success)
        }
        previousVersion = session.version
    }

    var previousPrompts by remember(session.id) { mutableStateOf(0) }
    LaunchedEffect(chatState.pendingPrompts.size) {
        if (chatState.pendingPrompts.size > previousPrompts) haptics.play(Haptic.Warning)
        previousPrompts = chatState.pendingPrompts.size
    }

    LaunchedEffect(chatState.lastAppError) {
        if (chatState.lastAppError != null) onRequireCreator()
    }

    // Auto-scroll to bottom when new messages or live parts arrive.
    val totalItems = chatState.messages.size + (if (chatState.liveParts.isNotEmpty() || chatState.isRunning) 1 else 0)
    LaunchedEffect(totalItems, chatState.liveParts.size) {
        if (totalItems > 0) {
            runCatching { listState.animateScrollToItem(totalItems) }
        }
    }

    val liveSubtitle = BuildSteps.stateLine(session, desk.stateOf(session), project)

    OnvoPage(
        topBar = {
            OnvoTopBar(
                title = session.title,
                onBack = onBack,
                subtitle = liveSubtitle,
                isLarge = false,
                actions = {
                    val game = session.game
                    val version = session.version
                    if (game != null && version != null) {
                        IconButton(
                            icon = OnvoIcon.Play,
                            label = tr("studio.project.preview"),
                            onClick = { onPlay(game, version) },
                        )
                    }
                    if (allSessions.size > 1) {
                        IconButton(
                            icon = OnvoIcon.Chats,
                            label = tr("build.chats.title"),
                            onClick = { showsBuildsDrawer = true },
                        )
                    }
                    Box {
                        IconButton(
                            icon = OnvoIcon.More,
                            label = tr("inbox.list.options"),
                            onClick = { menuOpen = true },
                        )
                        OnvoMenu(
                            isOpen = menuOpen,
                            onDismiss = { menuOpen = false },
                            items =
                                buildList {
                                    add(
                                        MenuEntry(tr("build.chat.rename"), OnvoIcon.Pencil) {
                                            renameText = session.title
                                            isRenaming = true
                                        },
                                    )
                                    if (project != null) {
                                        add(
                                            MenuEntry(tr("studio.build.manage"), OnvoIcon.Sliders) {
                                                onManageProject(project.id)
                                            },
                                        )
                                    }
                                    add(
                                        MenuEntry(tr("build.chat.delete"), OnvoIcon.Trash, isDestructive = true) {
                                            isDeleting = true
                                        },
                                    )
                                },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
                    .imePadding(),
        ) {
            AnimatedVisibility(chatState.isReconnecting) {
                InfoNote(
                    text = tr("build.chat.reconnecting"),
                    modifier = Modifier.padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.xs),
                    icon = OnvoIcon.Offline,
                    actionTitle = tr("build.chat.reconnect"),
                    onAction = { scope.launch { controller.connect() } },
                )
            }
            AnimatedVisibility(chatState.error != null) {
                InfoNote(
                    text = chatState.error ?: tr("build.chat.error"),
                    modifier = Modifier.padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.xs),
                    icon = OnvoIcon.Alert,
                    tone = NoteTone.Danger,
                    actionTitle = tr("build.chat.dismiss"),
                    onAction = controller::clearError,
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                if (chatState.isLoading && chatState.messages.isEmpty()) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = OnvoTheme.colors.accent,
                    )
                } else if (chatState.messages.isEmpty() && !chatState.isRunning) {
                    EmptyChatGreeting(
                        onSuggest = { suggestion ->
                            scope.launch { controller.send(explicitText = suggestion) }
                        },
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
                    ) {
                        if (chatState.hasMore) {
                            item(key = "load-more") {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    OnvoButton(
                                        title = tr("build.chat.more"),
                                        onClick = { scope.launch { controller.loadOlder() } },
                                        kind = ButtonKind.Plain,
                                        size = ButtonSize.Small,
                                        isLoading = chatState.isLoadingMore,
                                    )
                                }
                            }
                        }

                        items(chatState.messages, key = { it.id }) { message ->
                            ChatMessageItem(
                                message = message,
                                onPlay = onPlay,
                                onShare = onShareProject,
                                onRespond = { reply -> scope.launch { controller.respond(reply) } },
                            )
                        }

                        if (chatState.liveParts.isNotEmpty() || chatState.isRunning) {
                            item(key = "live-turn") {
                                LiveAssistantTurn(
                                    parts = chatState.liveParts,
                                    statusMessage = chatState.statusMessage,
                                    isRunning = chatState.isRunning,
                                    onPlay = onPlay,
                                    onShare = onShareProject,
                                    onRespond = { reply -> scope.launch { controller.respond(reply) } },
                                )
                            }
                        }

                        if (chatState.queuedInputs.isNotEmpty()) {
                            item(key = "queued") {
                                QueuedBanner(count = chatState.queuedInputs.size)
                            }
                        }

                        if (session.version != null && !chatState.isRunning) {
                            item(key = "followups") {
                                FollowUpChips { chip -> scope.launch { controller.send(explicitText = chip) } }
                            }
                        }
                    }
                }
            }

            // Unified Card Composer (d8be327b: AI model/effort + pictures + send/stop in one box)
            BuildChatComposer(
                state = chatState,
                hasVersion = session.version != null,
                onDraftChange = controller::updateDraft,
                onPickPhotos = photos::pick,
                onRemovePhoto = controller::removePhoto,
                onOpenModelPicker = { showsModelSheet = true },
                onSend = { scope.launch { controller.send() } },
                onStop = { scope.launch { controller.cancel() } },
            )
        }
    }

    if (showsModelSheet) {
        ModelPickerSheet(
            state = chatState,
            onSelectModel = controller::selectModel,
            onSelectEffort = controller::selectEffort,
            onToggleFast = controller::toggleFastMode,
            onDismiss = { showsModelSheet = false },
        )
    }

    if (showsBuildsDrawer) {
        BuildsQuickSwitcherSheet(
            sessions = allSessions,
            currentId = session.id,
            desk = desk,
            onSelect = { id ->
                showsBuildsDrawer = false
                onSwitchChat(id)
            },
            onOpenAll = {
                showsBuildsDrawer = false
                onOpenAllChats()
            },
            onDismiss = { showsBuildsDrawer = false },
        )
    }

    if (isRenaming) {
        OnvoDialog(onDismiss = { isRenaming = false }, label = tr("build.chat.rename")) {
            Text(tr("build.chat.rename"), style = OnvoTheme.type.title2, color = OnvoTheme.colors.text)
            OnvoTextField(
                label = tr("build.chat.name"),
                text = renameText,
                onTextChange = { renameText = it },
                prompt = tr("build.chat.name"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                OnvoButton(
                    title = tr("build.chat.save"),
                    onClick = {
                        val clean = renameText.trim()
                        isRenaming = false
                        if (clean.isNotEmpty()) {
                            scope.launch {
                                if (desk.rename(session.id, clean) is AppResult.Failure) {
                                    toasts.error(Strings.text("common.error"))
                                }
                            }
                        }
                    },
                    enabled = renameText.isNotBlank(),
                    fullWidth = true,
                )
                OnvoButton(tr("confirm.cancel"), { isRenaming = false }, kind = ButtonKind.Plain, fullWidth = true)
            }
        }
    }

    if (isDeleting) {
        ConfirmDialog(
            title = tr("build.chat.delete.title"),
            message = tr("build.chat.delete.body"),
            confirmTitle = tr("build.chat.delete"),
            onConfirm = {
                isDeleting = false
                scope.launch {
                    when (desk.delete(session.id)) {
                        is AppResult.Success -> onBack()
                        is AppResult.Failure -> toasts.error(Strings.text("common.error"))
                    }
                }
            },
            onDismiss = { isDeleting = false },
            isDestructive = true,
        )
    }
}

@Composable
private fun EmptyChatGreeting(
    onSuggest: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.widthIn(max = 520.dp).padding(OnvoSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(OnvoSpacing.lg),
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(OnvoTheme.colors.fill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(OnvoIcon.Hammer, label = null, size = 26.dp, tint = OnvoTheme.colors.text)
        }
        Text(
            text = tr("studio.create.headline"),
            style = OnvoTheme.type.title2,
            color = OnvoTheme.colors.text,
        )
        Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
            IdeaPreset.entries.take(3).forEach { preset ->
                val text = tr(preset.textKey)
                Surface(
                    onClick = { onSuggest(text) },
                    shape = OnvoShape.xl,
                    color = OnvoTheme.colors.card,
                ) {
                    Text(
                        text = text,
                        style = OnvoTheme.type.callout,
                        color = OnvoTheme.colors.text,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = OnvoSpacing.lg, vertical = OnvoSpacing.md),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageItem(
    message: MindwireMessage,
    onPlay: (game: String, version: Int) -> Unit,
    onShare: (game: String) -> Unit,
    onRespond: (MindwireInteractionReply) -> Unit,
) {
    when (message.role) {
        MindwireMessage.Role.User -> UserBubble(message)
        MindwireMessage.Role.System -> {
            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    style = OnvoTheme.type.caption,
                    color = OnvoTheme.colors.textTertiary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
            }
        }
        MindwireMessage.Role.Assistant -> {
            AssistantPartsColumn(
                parts = message.parts,
                onPlay = onPlay,
                onShare = onShare,
                onRespond = onRespond,
            )
        }
    }
}

@Composable
private fun UserBubble(message: MindwireMessage) {
    val colors = OnvoTheme.colors
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 310.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.bubble)
                    .padding(horizontal = OnvoSpacing.lg, vertical = OnvoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xs),
        ) {
            if (message.attachments.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    message.attachments.forEach { att ->
                        Row(
                            Modifier.clip(OnvoShape.md).background(colors.fill).padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(OnvoIcon.Image, label = null, size = 14.dp, tint = colors.textSecondary)
                            Text(att.name, style = OnvoTheme.type.caption, color = colors.textSecondary, maxLines = 1)
                        }
                    }
                }
            }
            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    style = OnvoTheme.type.body.autoDirection(),
                    color = colors.text,
                )
            }
        }
    }
}

@Composable
private fun LiveAssistantTurn(
    parts: List<MindwirePart>,
    statusMessage: String?,
    isRunning: Boolean,
    onPlay: (game: String, version: Int) -> Unit,
    onShare: (game: String) -> Unit,
    onRespond: (MindwireInteractionReply) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
        AssistantPartsColumn(parts = parts, onPlay = onPlay, onShare = onShare, onRespond = onRespond)
        if (isRunning) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = OnvoTheme.colors.accent,
                )
                Text(
                    text = statusMessage?.takeIf(String::isNotBlank) ?: tr("build.chat.working"),
                    style = OnvoTheme.type.meta,
                    color = OnvoTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun AssistantPartsColumn(
    parts: List<MindwirePart>,
    onPlay: (game: String, version: Int) -> Unit,
    onShare: (game: String) -> Unit,
    onRespond: (MindwireInteractionReply) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
        for (part in parts) {
            when (part) {
                is MindwirePart.Text -> {
                    if (part.text.isNotBlank()) {
                        Text(
                            text = part.text,
                            style = OnvoTheme.type.body.autoDirection(),
                            color = OnvoTheme.colors.text,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                is MindwirePart.Thinking -> ThinkingBlock(part)
                is MindwirePart.Tool -> {
                    if (BuildSteps.isVersionTool(part.call)) {
                        BuildVersionCard(call = part.call, onPlay = onPlay, onShare = onShare)
                    } else {
                        ToolStepRow(call = part.call)
                    }
                }
                is MindwirePart.Prompt -> InteractionCard(interaction = part.interaction, onRespond = onRespond)
                is MindwirePart.Compaction -> {
                    Text(
                        text = part.summary?.takeIf(String::isNotBlank) ?: tr("build.chat.compacted"),
                        style = OnvoTheme.type.caption,
                        color = OnvoTheme.colors.textTertiary,
                    )
                }
                is MindwirePart.StatusNote -> {
                    if (part.text.isNotBlank()) {
                        Text(text = part.text, style = OnvoTheme.type.meta, color = OnvoTheme.colors.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingBlock(part: MindwirePart.Thinking) {
    var expanded by remember(part.id) { mutableStateOf(false) }
    val colors = OnvoTheme.colors
    val dur = part.durationSeconds
    val label =
        when {
            part.isStreaming -> tr("build.chat.thinking")
            dur != null && dur > 0 -> tr("build.chat.thoughtFor", "n" to dur)
            else -> tr("build.chat.thought")
        }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(OnvoShape.lg)
            .background(colors.fill.copy(alpha = 0.6f))
            .pressable({ expanded = !expanded })
            .padding(horizontal = OnvoSpacing.md, vertical = OnvoSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xs),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(OnvoIcon.Sparkles, label = null, size = 15.dp, tint = colors.textSecondary)
            Text(label, style = OnvoTheme.type.meta, color = colors.textSecondary, modifier = Modifier.weight(1f))
            Icon(
                if (expanded) OnvoIcon.ChevronUp else OnvoIcon.ChevronDown,
                label = null,
                size = 14.dp,
                tint = colors.textTertiary,
            )
        }
        if (expanded && part.text.isNotBlank()) {
            Text(
                text = part.text,
                style = OnvoTheme.type.caption,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun ToolStepRow(call: MindwireToolCall) {
    val step = remember(call.name, call.shellCommand, call.detail) { BuildSteps.step(call) }
    var expanded by remember(call.id) { mutableStateOf(false) }
    val colors = OnvoTheme.colors
    val isFailed = call.isError || call.status == MindwireToolCall.Status.Failed
    val isRunning = call.status == MindwireToolCall.Status.Running
    val hasDetails = call.changes.isNotEmpty() || !call.output.isNullOrBlank()
    val tint = if (isFailed) colors.danger else colors.textSecondary

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (hasDetails) Modifier.pressable({ expanded = !expanded }) else Modifier)
                .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isRunning) {
                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 1.8.dp, color = colors.accent)
            } else {
                Icon(if (isFailed) OnvoIcon.Alert else step.icon, label = null, size = 16.dp, tint = tint)
            }
            Text(
                text = step.title,
                style = OnvoTheme.type.meta.copy(fontWeight = FontWeight.Medium),
                color = if (isFailed) colors.danger else colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            step.detail?.let { detail ->
                Text(
                    text = detail,
                    style = OnvoTheme.type.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (hasDetails) {
                Spacer(Modifier.weight(1f))
                Icon(
                    if (expanded) OnvoIcon.ChevronUp else OnvoIcon.ChevronDown,
                    label = null,
                    size = 13.dp,
                    tint = colors.textTertiary,
                )
            }
        }
        if (expanded) {
            if (call.changes.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(OnvoShape.md)
                        .background(colors.card)
                        .padding(OnvoSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    call.changes.forEach { change -> FileDiffRow(change) }
                }
            }
            call.output?.takeIf(String::isNotBlank)?.let { out ->
                Text(
                    text = out.take(800),
                    style = OnvoTheme.type.caption.copy(fontFamily = FontFamily.Monospace),
                    color = if (isFailed) colors.danger else colors.textSecondary,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(OnvoShape.md)
                            .background(colors.fill)
                            .padding(OnvoSpacing.sm),
                )
            }
        }
    }
}

@Composable
private fun FileDiffRow(change: MindwireFileChange) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OnvoIcon.DocumentCode, label = null, size = 14.dp, tint = OnvoTheme.colors.textSecondary)
        Text(
            text = change.path,
            style = OnvoTheme.type.caption.copy(fontFamily = FontFamily.Monospace),
            color = OnvoTheme.colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        change.additions?.let { add ->
            Text("+$add", style = OnvoTheme.type.caption, color = OnvoTheme.colors.accent)
        }
        change.deletions?.let { del ->
            Text("-$del", style = OnvoTheme.type.caption, color = OnvoTheme.colors.danger)
        }
    }
}

@Composable
private fun InteractionCard(
    interaction: MindwireInteraction,
    onRespond: (MindwireInteractionReply) -> Unit,
) {
    val colors = OnvoTheme.colors
    val isPending = interaction.status == MindwireInteraction.Status.Pending
    val selected = remember(interaction.id) { mutableStateMapOf<String, List<String>>() }
    var freeText by rememberSaveable(interaction.id) { mutableStateOf("") }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .cardSurface()
                .padding(OnvoSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (interaction.kind == MindwireInteraction.Kind.Approval) OnvoIcon.Shield else OnvoIcon.Question,
                label = null,
                size = 18.dp,
                tint = colors.accent,
            )
            Text(
                text = interaction.title ?: tr("build.chat.question"),
                style = OnvoTheme.type.headline,
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            if (!isPending) {
                Text(
                    text = tr("build.chat.answered"),
                    style = OnvoTheme.type.caption,
                    color = colors.textTertiary,
                )
            }
        }
        interaction.message?.takeIf(String::isNotBlank)?.let { msg ->
            Text(msg, style = OnvoTheme.type.callout, color = colors.textSecondary)
        }

        if (isPending) {
            when (interaction.kind) {
                MindwireInteraction.Kind.Approval -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                        OnvoButton(
                            title = tr("build.chat.done"),
                            onClick = { onRespond(MindwireInteractionReply.Approve(interaction.id, approved = true)) },
                            modifier = Modifier.weight(1f),
                            fullWidth = true,
                        )
                        OnvoButton(
                            title = tr("confirm.cancel"),
                            onClick = { onRespond(MindwireInteractionReply.Approve(interaction.id, approved = false)) },
                            modifier = Modifier.weight(1f),
                            kind = ButtonKind.Secondary,
                            fullWidth = true,
                        )
                    }
                }
                MindwireInteraction.Kind.Question, MindwireInteraction.Kind.Input -> {
                    for (q in interaction.questions) {
                        Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xs)) {
                            Text(q.question, style = OnvoTheme.type.callout.copy(fontWeight = FontWeight.Medium), color = colors.text)
                            if (q.options.isNotEmpty()) {
                                val current = selected[q.id].orEmpty()
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    q.options.forEach { opt ->
                                        val isOn = opt.value in current
                                        Surface(
                                            onClick = {
                                                selected[q.id] =
                                                    if (q.multiSelect) {
                                                        if (isOn) current - opt.value else current + opt.value
                                                    } else {
                                                        listOf(opt.value)
                                                    }
                                            },
                                            shape = OnvoShape.lg,
                                            color = if (isOn) colors.accent.copy(alpha = 0.14f) else colors.fill,
                                            border = if (isOn) androidx.compose.foundation.BorderStroke(1.5.dp, colors.accent) else null,
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = OnvoSpacing.md, vertical = OnvoSpacing.sm),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(opt.label, style = OnvoTheme.type.callout, color = colors.text)
                                                    opt.description?.let { desc ->
                                                        Text(desc, style = OnvoTheme.type.caption, color = colors.textSecondary)
                                                    }
                                                }
                                                if (isOn) Icon(OnvoIcon.CheckCircle, label = null, size = 18.dp, tint = colors.accent)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    OnvoTextField(
                        label = tr("build.chat.yourAnswer"),
                        text = freeText,
                        onTextChange = { freeText = it },
                        prompt = tr("build.chat.otherAnswer"),
                    )
                    OnvoButton(
                        title = tr("build.chat.sendAnswers"),
                        onClick = {
                            onRespond(
                                MindwireInteractionReply.Answers(
                                    interactionId = interaction.id,
                                    answers = selected.toMap(),
                                    text = freeText.trim().takeIf(String::isNotEmpty),
                                ),
                            )
                        },
                        enabled = selected.isNotEmpty() || freeText.isNotBlank(),
                        fullWidth = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun QueuedBanner(count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(OnvoShape.lg)
            .background(OnvoTheme.colors.fill)
            .padding(horizontal = OnvoSpacing.md, vertical = OnvoSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(OnvoIcon.Clock, label = null, size = 15.dp, tint = OnvoTheme.colors.textSecondary)
        Text(
            text = tr("build.chat.queuedCount", "count" to count),
            style = OnvoTheme.type.meta,
            color = OnvoTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun FollowUpChips(onPick: (String) -> Unit) {
    val chips = listOf("harder", "friends", "look", "sound").map { tr("build.next.$it") }
    ChipRow {
        chips.forEach { text ->
            Chip(title = text, onClick = { onPick(text) }, isOn = false)
        }
    }
}

/** Unified card composer: photos strip + growing input + AI model/effort pill + attach + lemon send/stop. */
@Composable
private fun BuildChatComposer(
    state: MindwireChatState,
    hasVersion: Boolean,
    onDraftChange: (String) -> Unit,
    onPickPhotos: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onOpenModelPicker: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    val colors = OnvoTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .navigationBarsPadding()
            .padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .clip(OnvoShape.card)
                    .background(colors.card)
                    .border(1.dp, colors.hairline, OnvoShape.card)
                    .padding(horizontal = OnvoSpacing.md, vertical = OnvoSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
        ) {
            if (state.photos.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
                ) {
                    state.photos.forEach { photo ->
                        Box(Modifier.size(56.dp)) {
                            AsyncImage(
                                model = photo.bytes,
                                contentDescription = photo.name,
                                modifier = Modifier.fillMaxSize().clip(OnvoShape.md),
                                contentScale = ContentScale.Crop,
                            )
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(2.dp)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(colors.canvas.copy(alpha = 0.85f))
                                    .pressable({ onRemovePhoto(photo.id) }),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(OnvoIcon.Close, label = tr("common.close"), size = 11.dp, tint = colors.text)
                            }
                        }
                    }
                }
            }

            GrowingTextField(
                text = state.draft,
                onTextChange = onDraftChange,
                prompt = tr(if (hasVersion) "build.chat.placeholder.change" else "build.chat.placeholder"),
                modifier = Modifier.fillMaxWidth(),
                minLines = 1,
                maxLines = 6,
                style = OnvoTheme.type.body,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
            ) {
                IconButton(
                    icon = OnvoIcon.ImagePlus,
                    label = tr("build.chat.photos"),
                    onClick = onPickPhotos,
                    size = 36.dp,
                    surface = IconButtonSurface.Fill,
                )

                if (state.models.isNotEmpty()) {
                    val modelLabel = state.selectedModel?.displayLabel.orEmpty()
                    val effortSuffix = state.selectedEffort?.let { " · $it" }.orEmpty()
                    Row(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(colors.fill)
                                .pressable(onOpenModelPicker)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(OnvoIcon.Sparkles, label = null, size = 13.dp, tint = colors.textSecondary)
                        Text(
                            text = (modelLabel + effortSuffix).take(26),
                            style = OnvoTheme.type.caption.copy(fontWeight = FontWeight.Medium),
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(OnvoIcon.ChevronDown, label = null, size = 12.dp, tint = colors.textTertiary)
                    }
                }

                Spacer(Modifier.weight(1f))

                if (state.isRunning && !state.canSend) {
                    Box(
                        modifier =
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.action)
                                .pressable(onStop),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(colors.onAction))
                    }
                } else {
                    val active = state.canSend
                    Box(
                        modifier =
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.action else colors.fill)
                                .then(if (active) Modifier.pressable(onSend) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.onAction,
                            )
                        } else {
                            Icon(
                                OnvoIcon.ArrowUp,
                                label = tr("build.chat.send"),
                                size = 19.dp,
                                tint = if (active) colors.onAction else colors.textTertiary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelPickerSheet(
    state: MindwireChatState,
    onSelectModel: (String) -> Unit,
    onSelectEffort: (String?) -> Unit,
    onToggleFast: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val selected = state.selectedModel
    OnvoSheet(onDismiss = onDismiss, style = SheetStyle.Half) {
        SheetHeader(tr("build.connect.row"))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(OnvoSpacing.lg),
        ) {
            GroupedSection(isRaised = true) {
                state.models.forEach { model: BuildAiModel ->
                    ActionRow(
                        title = model.displayLabel,
                        detail = model.description,
                        onClick = { onSelectModel(model.id) },
                        accessory = if (selected?.id == model.id) RowAccessory.Check else RowAccessory.None,
                    )
                }
            }
            val efforts = selected?.reasoningEfforts.orEmpty()
            if (efforts.isNotEmpty()) {
                GroupedSection(isRaised = true) {
                    efforts.forEach { opt ->
                        ActionRow(
                            title = opt.label,
                            onClick = { onSelectEffort(opt.value) },
                            accessory = if (state.selectedEffort == opt.value) RowAccessory.Check else RowAccessory.None,
                        )
                    }
                }
            }
            if (selected?.fast == true) {
                GroupedSection(isRaised = true) {
                    ActionRow(
                        title = "Fast mode",
                        icon = OnvoIcon.Bolt,
                        onClick = { onToggleFast(state.fastMode != true) },
                        accessory = if (state.fastMode == true) RowAccessory.Check else RowAccessory.None,
                    )
                }
            }
        }
    }
}

@Composable
private fun BuildsQuickSwitcherSheet(
    sessions: List<BuildSession>,
    currentId: String,
    desk: BuildDesk,
    onSelect: (String) -> Unit,
    onOpenAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    OnvoSheet(onDismiss = onDismiss, style = SheetStyle.Half) {
        SheetHeader(
            title = tr("build.chats.title"),
            trailing = {
                OnvoButton(tr("build.chat.open"), onOpenAll, kind = ButtonKind.Plain, size = ButtonSize.Small)
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = OnvoSpacing.xl),
        ) {
            items(sessions, key = { it.id }) { session ->
                val isCurrent = session.id == currentId
                BuildSessionRow(
                    session = session,
                    state = desk.stateOf(session),
                    project = null,
                    onClick = { onSelect(session.id) },
                    modifier = if (isCurrent) Modifier.background(OnvoTheme.colors.fill) else Modifier,
                )
            }
        }
    }
}
