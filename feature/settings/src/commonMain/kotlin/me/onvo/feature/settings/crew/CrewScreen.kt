package me.onvo.feature.settings.crew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.error.status
import me.onvo.core.result.AppResult
import me.onvo.core.state.LoadState
import me.onvo.design.badges.BadgeAffiliation
import me.onvo.design.badges.BadgeArtwork
import me.onvo.design.badges.BadgeMark
import me.onvo.design.badges.BadgeMeaning
import me.onvo.design.badges.MemberName
import me.onvo.design.components.ActionRow
import me.onvo.design.components.ErrorState
import me.onvo.design.components.GroupedSection
import me.onvo.design.components.SearchField
import me.onvo.design.components.SectionHeader
import me.onvo.design.components.ToggleRow
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.ConfirmDialog
import me.onvo.design.controls.LocalToasts
import me.onvo.design.controls.MenuEntry
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.OnvoMenu
import me.onvo.design.controls.OnvoSheet
import me.onvo.design.controls.SheetHeader
import me.onvo.design.controls.pressable
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.media.Avatar
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.crew.Crew
import me.onvo.domain.crew.CrewRepository
import me.onvo.domain.people.Author
import me.onvo.domain.people.PeopleRepository
import me.onvo.domain.session.SessionStore
import me.onvo.domain.session.me
import me.onvo.domain.session.member
import me.onvo.feature.settings.common.SettingsPage
import me.onvo.feature.settings.common.SettingsSkeleton
import me.onvo.core.text.Strings
import me.onvo.navigation.AppLink
import me.onvo.navigation.LocalNavigator
import me.onvo.navigation.MembershipTopic
import me.onvo.navigation.Route
import me.onvo.navigation.Sheet
import me.onvo.shared.people.PersonRow
import me.onvo.shared.people.handle
import me.onvo.shared.people.leftToRight
import org.koin.compose.koinInject

/** The own crew: how it looks, who is in it, and the way to start or join one. */
@Composable
fun CrewRoot(
    crewRepo: CrewRepository = koinInject(),
    peopleRepo: PeopleRepository = koinInject(),
    session: SessionStore = koinInject(),
) {
    val navigator = LocalNavigator.current
    val toasts = LocalToasts.current
    val scope = rememberCoroutineScope()
    val sessionState by session.state.collectAsStateWithLifecycle()
    val me = sessionState.member?.author
    val hasPlus = sessionState.member?.permissions?.isPlus == true

    var state by remember { mutableStateOf<LoadState<Crew>>(LoadState.Loading) }
    var isBusy by remember { mutableStateOf(false) }
    var isInviting by remember { mutableStateOf(false) }
    var isEnding by remember { mutableStateOf(false) }
    var isLeaving by remember { mutableStateOf(false) }

    suspend fun load() {
        if (state !is LoadState.Loaded) state = LoadState.Loading
        state =
            when (val res = crewRepo.read()) {
                is AppResult.Success -> LoadState.Loaded(res.value)
                is AppResult.Failure -> LoadState.Failed(res.error)
            }
    }

    fun change(action: suspend () -> AppResult<Crew, AppError>) {
        if (isBusy) return
        isBusy = true
        scope.launch {
            try {
                when (val res = action()) {
                    is AppResult.Success -> {
                        state = LoadState.Loaded(res.value)
                        session.refresh()
                    }
                    is AppResult.Failure -> toasts.error(Strings.text("inbox.message.failed"))
                }
            } finally {
                isBusy = false
            }
        }
    }

    fun perform(action: suspend () -> AppResult<Unit, AppError>) {
        if (isBusy) return
        isBusy = true
        scope.launch {
            try {
                if (action() is AppResult.Failure) toasts.error(Strings.text("inbox.message.failed"))
                load()
                session.refresh()
            } finally {
                isBusy = false
            }
        }
    }

    LaunchedEffect(Unit) { load() }

    SettingsPage(
        title = tr("crew.title"),
        onBack = navigator::back,
        isRefreshing = false,
        onRefresh = { scope.launch { load() } },
    ) {
        when (val current = state) {
            LoadState.Idle, LoadState.Loading -> SettingsSkeleton(2, 3)
            is LoadState.Failed -> ErrorState(current.problem, onRetry = { scope.launch { load() } })
            is LoadState.Loaded -> {
                val crew = current.content
                if (crew.invitations.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md)) {
                        for (leader in crew.invitations) {
                            CrewOfferCard(
                                leader = leader,
                                hasPlus = hasPlus,
                                onJoin = {
                                    if (!hasPlus && !leader.isBusiness) {
                                        navigator.present(Sheet.Membership(plan = AppLink.Plan.Plus, topic = MembershipTopic.Crew))
                                    } else {
                                        perform {
                                            crewRepo.join(leader.id).also {
                                                if (it is AppResult.Success) toasts.success(Strings.text("crew.joined", "name" to leader.name))
                                            }
                                        }
                                    }
                                },
                                onDecline = { perform { crewRepo.decline(leader.id) } },
                            )
                        }
                    }
                }
                CrewStage(crew = crew, me = me)
                if (crew.leads) {
                    if (!crew.verified) {
                        GroupedSection(title = tr("crew.look")) {
                            ToggleRow(
                                title = tr("crew.crown"),
                                icon = OnvoIcon.Crown,
                                isOn = crew.crown,
                                enabled = !isBusy,
                                onChange = { on -> change { crewRepo.set(crown = on) } },
                            )
                            ToggleRow(
                                title = tr("crew.square"),
                                icon = OnvoIcon.Image,
                                isOn = crew.square,
                                enabled = !isBusy,
                                onChange = { on -> change { crewRepo.set(square = on) } },
                            )
                        }
                    }
                    CrewPeopleSection(
                        crew = crew,
                        logo = me?.avatarUrl,
                        onInvite = { isInviting = true },
                        onOpenProfile = { navigator.open(Route.Profile(it.handle)) },
                        onGift = { navigator.present(Sheet.Gift(it.id, it.username, it.displayName, it.avatarUrl)) },
                        onRemove = { person -> perform { crewRepo.remove(person.id) } },
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
                        OnvoButton(
                            title = tr(if (crew.mayLead) "crew.start" else "membership.action.chooseCreator"),
                            onClick = {
                                if (crew.mayLead) {
                                    change { crewRepo.set() }
                                } else {
                                    navigator.present(Sheet.Membership(plan = AppLink.Plan.Creator, topic = MembershipTopic.Crew))
                                }
                            },
                            size = ButtonSize.Large,
                            fullWidth = true,
                            isLoading = isBusy,
                        )
                        Text(
                            tr("crew.start.note"),
                            style = OnvoTheme.type.meta,
                            color = OnvoTheme.colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                crew.home?.let { home ->
                    Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                        SectionHeader(tr("crew.mine"))
                        PersonRow(
                            person = home,
                            trailing = {
                                OnvoButton(
                                    title = tr("crew.leave"),
                                    onClick = { isLeaving = true },
                                    kind = ButtonKind.Secondary,
                                    size = ButtonSize.Small,
                                )
                            },
                        )
                        if (!hasPlus && !home.isBusiness) {
                            Text(tr("crew.needsPlus"), style = OnvoTheme.type.meta, color = OnvoTheme.colors.textSecondary)
                        }
                    }
                }
                if (crew.leads && !crew.verified) {
                    GroupedSection {
                        ActionRow(
                            title = tr("crew.end"),
                            icon = OnvoIcon.Trash,
                            isDestructive = true,
                            onClick = { isEnding = true },
                        )
                    }
                }
            }
        }
    }

    val loadedCrew = (state as? LoadState.Loaded)?.content
    if (isInviting && loadedCrew != null) {
        CrewInviteSheet(
            crewRepo = crewRepo,
            peopleRepo = peopleRepo,
            members = loadedCrew.members.mapTo(HashSet()) { it.id },
            invited = loadedCrew.invites.mapTo(HashSet()) { it.id },
            needsPlan = !loadedCrew.verified,
            onGift = { navigator.present(Sheet.Gift(it.id, it.username, it.displayName, it.avatarUrl)) },
            onDismiss = {
                isInviting = false
                scope.launch { load() }
            },
        )
    }
    if (isEnding) {
        ConfirmDialog(
            title = tr("crew.end.title"),
            message = tr("crew.end.text"),
            confirmTitle = tr("crew.end"),
            isDestructive = true,
            onConfirm = {
                isEnding = false
                perform { crewRepo.end() }
            },
            onDismiss = { isEnding = false },
        )
    }
    if (isLeaving) {
        ConfirmDialog(
            title = tr("crew.leave.title", "name" to loadedCrew?.home?.name.orEmpty()),
            message = "",
            confirmTitle = tr("crew.leave"),
            isDestructive = true,
            onConfirm = {
                isLeaving = false
                perform { crewRepo.leave() }
            },
            onDismiss = { isLeaving = false },
        )
    }
}

@Composable
private fun CrewStage(
    crew: Crew,
    me: Author?,
) {
    val colors = OnvoTheme.colors
    val name = me?.name?.ifBlank { "ONVO" } ?: "ONVO"
    val previewMarks =
        buildList {
            if (crew.verified) add(BadgeMark(BadgeArtwork.Business))
            else if (crew.crown || !crew.leads) add(BadgeMark(BadgeArtwork.Crew))
            if (me != null) {
                add(
                    BadgeMark(
                        artwork = BadgeArtwork.Plus,
                        meaning = BadgeMeaning.Affiliate,
                        business = BadgeAffiliation(me.id, me.username, name, me.avatarUrl),
                    ),
                )
            }
        }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.card, OnvoShape.xxl)
            .padding(OnvoSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
    ) {
        Avatar(
            url = me?.avatarUrl,
            name = name,
            size = 72.dp,
            isBusiness = crew.verified || crew.square || !crew.leads,
        )
        MemberName(name = name, marks = previewMarks, style = OnvoTheme.type.title2)
        Text(
            tr("crew.stage.subtitle"),
            style = OnvoTheme.type.meta,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrewPeopleSection(
    crew: Crew,
    logo: String?,
    onInvite: () -> Unit,
    onOpenProfile: (Author) -> Unit,
    onGift: (Author) -> Unit,
    onRemove: (Author) -> Unit,
) {
    val used = crew.members.size + crew.invites.size
    Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(tr("crew.people"), Modifier.weight(1f))
            if (!crew.verified) {
                Text("$used / ${crew.limit}", style = OnvoTheme.type.meta, color = OnvoTheme.colors.textSecondary)
            }
        }
        OnvoButton(
            title = tr("crew.invite"),
            onClick = onInvite,
            icon = OnvoIcon.PersonPlus,
            size = ButtonSize.Large,
            fullWidth = true,
            enabled = crew.verified || used < crew.limit,
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 3,
        ) {
            for (person in crew.members) {
                CrewSeatCard(
                    person = person,
                    isInside = true,
                    needsPlus = !person.hasPlan && !crew.verified,
                    logo = logo,
                    modifier = Modifier.weight(1f),
                    onOpenProfile = { onOpenProfile(person) },
                    onGift = { onGift(person) },
                    onRemove = { onRemove(person) },
                )
            }
            for (person in crew.invites) {
                CrewSeatCard(
                    person = person,
                    isInside = false,
                    needsPlus = !person.hasPlan && !crew.verified,
                    logo = logo,
                    modifier = Modifier.weight(1f),
                    onOpenProfile = { onOpenProfile(person) },
                    onGift = { onGift(person) },
                    onRemove = { onRemove(person) },
                )
            }
            if (crew.members.isEmpty() && crew.invites.isEmpty()) {
                repeat(3) {
                    Column(
                        Modifier
                            .weight(1f)
                            .background(OnvoTheme.colors.card, OnvoShape.xxl)
                            .pressable(onInvite, shape = OnvoShape.xxl)
                            .padding(horizontal = 8.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
                    ) {
                        Box(Modifier.size(62.dp).background(OnvoTheme.colors.fill, CircleShape), Alignment.Center) {
                            Icon(OnvoIcon.Plus, null, size = 22.dp, tint = OnvoTheme.colors.textSecondary)
                        }
                        Text(tr("crew.ask"), style = OnvoTheme.type.label, color = OnvoTheme.colors.textSecondary, maxLines = 1)
                    }
                }
            }
        }
        if (crew.members.isEmpty() && crew.invites.isEmpty()) {
            Text(tr("crew.people.empty"), style = OnvoTheme.type.meta, color = OnvoTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun CrewSeatCard(
    person: Author,
    isInside: Boolean,
    needsPlus: Boolean,
    logo: String?,
    modifier: Modifier,
    onOpenProfile: () -> Unit,
    onGift: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val wearsLogo = isInside && !needsPlus
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(OnvoTheme.colors.card, OnvoShape.xxl)
                .pressable({ menuOpen = true }, shape = OnvoShape.xxl)
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
        ) {
            Box {
                Avatar(
                    url = person.avatarUrl,
                    name = person.name,
                    size = 62.dp,
                    isBusiness = person.isBusiness,
                    modifier = Modifier.alpha(if (wearsLogo) 1f else 0.55f),
                )
                if (wearsLogo && logo != null) {
                    Avatar(
                        url = logo,
                        name = "",
                        size = 24.dp,
                        isBusiness = true,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
            Text(
                person.name,
                style = OnvoTheme.type.label.copy(fontWeight = FontWeight.SemiBold),
                color = OnvoTheme.colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    when {
                        needsPlus -> tr("crew.waitsForPlus")
                        isInside -> "@${person.username}".leftToRight()
                        else -> tr("crew.invited")
                    },
                style = OnvoTheme.type.caption,
                color = if (needsPlus) OnvoTheme.colors.accent else OnvoTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OnvoMenu(
            isOpen = menuOpen,
            onDismiss = { menuOpen = false },
            items =
                buildList {
                    if (needsPlus) add(MenuEntry(tr("crew.gift"), OnvoIcon.Gift, onClick = onGift))
                    add(MenuEntry(tr("shell.viewProfile"), OnvoIcon.Person, onClick = onOpenProfile))
                    add(
                        MenuEntry(
                            tr(if (isInside) "crew.remove" else "crew.takeBack"),
                            if (isInside) OnvoIcon.PersonRemove else OnvoIcon.Close,
                            isDestructive = true,
                            startsSection = true,
                            onClick = onRemove,
                        ),
                    )
                },
        )
    }
}

@Composable
fun CrewOfferCard(
    leader: Author,
    hasPlus: Boolean,
    onJoin: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(OnvoTheme.colors.card, OnvoShape.card)
            .padding(OnvoSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.md), verticalAlignment = Alignment.CenterVertically) {
            Avatar(url = leader.avatarUrl, name = leader.name, size = 48.dp, isBusiness = leader.isBusiness)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    tr("crew.offer", "name" to leader.name),
                    style = OnvoTheme.type.callout.copy(fontWeight = FontWeight.SemiBold),
                    color = OnvoTheme.colors.text,
                )
                Text(tr("crew.offer.note"), style = OnvoTheme.type.meta, color = OnvoTheme.colors.textSecondary)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
            OnvoButton(tr("crew.join"), onClick = onJoin, modifier = Modifier.weight(1f))
            OnvoButton(tr("crew.decline"), onClick = onDecline, kind = ButtonKind.Secondary, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CrewInviteSheet(
    crewRepo: CrewRepository,
    peopleRepo: PeopleRepository,
    members: Set<String>,
    invited: Set<String>,
    needsPlan: Boolean,
    onGift: (Author) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var people by remember { mutableStateOf<List<Author>>(emptyList()) }
    var asked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query) {
        val res = if (query.trim().length < 2) peopleRepo.suggested(20) else peopleRepo.search(query.trim(), 20)
        if (res is AppResult.Success) people = res.value
    }

    fun invite(person: Author) {
        if (busyId != null || person.id in members || person.id in invited || person.id in asked) return
        busyId = person.id
        problem = null
        scope.launch {
            try {
                when (val res = crewRepo.invite(person.id)) {
                    is AppResult.Success -> asked = asked + person.id
                    is AppResult.Failure -> {
                        problem =
                            when (res.error.status) {
                                403 -> Strings.text("crew.invite.closed", "name" to person.name)
                                409 -> Strings.text("crew.invite.full")
                                else -> Strings.text("inbox.message.failed")
                            }
                    }
                }
            } finally {
                busyId = null
            }
        }
    }

    OnvoSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 580.dp)) {
            SheetHeader(tr("crew.invite"), onClose = onDismiss)
            SearchField(
                text = query,
                onTextChange = { query = it },
                prompt = tr("inbox.group.search"),
                modifier = Modifier.padding(horizontal = OnvoSpacing.page).padding(bottom = OnvoSpacing.sm),
            )
            problem?.let {
                Text(
                    it,
                    style = OnvoTheme.type.meta,
                    color = OnvoTheme.colors.danger,
                    modifier = Modifier.padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.xs),
                )
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = OnvoSpacing.page)) {
                items(people, key = { it.id }) { person ->
                    val isKnown = person.id in members || person.id in invited || person.id in asked
                    PersonRow(
                        person = person,
                        onClick = { invite(person) },
                        trailing = {
                            when {
                                isKnown && needsPlan && !person.hasPlan ->
                                    OnvoButton(tr("crew.gift"), { onGift(person) }, icon = OnvoIcon.Gift, kind = ButtonKind.Secondary, size = ButtonSize.Small)
                                isKnown ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(OnvoIcon.Check, null, size = 16.dp, tint = OnvoTheme.colors.textSecondary)
                                        Text(
                                            tr(if (person.id in members) "crew.title" else "crew.invited"),
                                            style = OnvoTheme.type.meta,
                                            color = OnvoTheme.colors.textSecondary,
                                        )
                                    }
                                else ->
                                    OnvoButton(
                                        tr("crew.ask"),
                                        { invite(person) },
                                        kind = ButtonKind.Secondary,
                                        size = ButtonSize.Small,
                                        isLoading = busyId == person.id,
                                    )
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.size(OnvoSpacing.lg))
        }
    }
}
