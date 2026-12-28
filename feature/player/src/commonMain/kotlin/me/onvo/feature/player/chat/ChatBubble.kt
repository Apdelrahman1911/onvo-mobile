package me.onvo.feature.player.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.onvo.design.controls.MenuEntry
import me.onvo.design.controls.contextMenu
import me.onvo.design.controls.pressable
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoRadius
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.feature.player.room.PersonName
import me.onvo.feature.player.session.PlayerPanel
import me.onvo.feature.player.sheet.PanelPrompts
import me.onvo.feature.player.ui.PlayerIntent
import me.onvo.feature.player.ui.PlayerReport
import me.onvo.feature.player.ui.PlayerState
import me.onvo.feature.player.ui.PlayerText
import me.onvo.feature.player.ui.rememberIs24Hour
import me.onvo.play.contract.RoomChatTarget

/** One message. The first of a run carries the name, the last one the time. */
@Composable
internal fun ChatBubble(
    state: PlayerState,
    row: ChatRow,
    prompts: PanelPrompts,
    onIntent: (PlayerIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entry = row.entry
    val isMine = entry.isMine
    val person = state.person(entry.message.from)
    val time = PlayerText.time(entry.sentAtMillis, rememberIs24Hour())
    val menu = bubbleMenu(state, entry, prompts, onIntent)
    val mentionsMe = !isMine && RoomMentions.mentions(entry.message.text, state.session.me?.username)
    val spoken =
        listOfNotNull(
            tr(
                "player.a11y.message",
                "name" to if (isMine) tr("player.member.you") else entry.senderName,
                "text" to entry.message.text,
                "time" to time,
            ),
            if (mentionsMe) tr("player.a11y.mentioned") else null,
        ).joinToString(". ")
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = if (row.startsRun) 14.dp else 3.dp)
            .clearAndSetSemantics {
                contentDescription = spoken
                customActions =
                    menu.map { item ->
                        CustomAccessibilityAction(item.title) {
                            item.onClick()
                            true
                        }
                    }
            },
    ) {
        row.day?.let {
            Text(
                PlayerText.day(it),
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = OnvoSpacing.sm),
                color = OnvoTheme.colors.textTertiary,
                style = OnvoTheme.type.caption,
            )
        }
        Column(
            Modifier.fillMaxWidth(),
            Arrangement.spacedBy(3.dp),
            if (isMine) Alignment.End else Alignment.Start,
        ) {
            if (row.startsRun && !isMine) {
                PersonName(
                    entry.senderName,
                    person,
                    Modifier.padding(start = 6.dp),
                    OnvoTheme.type.meta.copy(fontWeight = FontWeight.SemiBold),
                    OnvoTheme.colors.textSecondary,
                )
            }
            BubbleText(state, row, mentionsMe, menu)
            val reactions = state.chat.reactions[entry.message.id].orEmpty()
            if (reactions.isNotEmpty()) {
                ReactionChips(
                    reactions = reactions,
                    selfId = state.room?.selfID,
                    canReact = state.room?.takesReactions == true,
                    onReact = { emoji -> onIntent(PlayerIntent.React(entry.message.id, emoji)) },
                )
            }
            if (row.endsRun) {
                Text(time, Modifier.padding(horizontal = 6.dp), color = OnvoTheme.colors.textTertiary, style = OnvoTheme.type.caption)
            }
        }
    }
}

@Composable
private fun BubbleText(
    state: PlayerState,
    row: ChatRow,
    mentionsMe: Boolean,
    menu: List<MenuEntry>,
) {
    val entry = row.entry
    val colors = OnvoTheme.colors
    val opacity by animateFloatAsState(if (entry.isPending) 0.55f else 1f, OnvoTheme.motion.fade())
    val shape = bubbleShape(row)
    val names =
        state.session.people.values
            .mapTo(mutableSetOf()) { it.username }
    val text = entry.message.text
    val replied = entry.message.reply?.let { replyId -> state.chat.entries.firstOrNull { it.message.id == replyId } }
    // Mine are lemon already, so weight alone has to do there.
    val mention = SpanStyle(fontWeight = FontWeight.SemiBold, color = if (entry.isMine) colors.onAction else colors.accent)
    Column(
        Modifier
            .padding(start = if (entry.isMine) 48.dp else 0.dp, end = if (entry.isMine) 0.dp else 48.dp)
            .graphicsLayer { alpha = opacity }
            .clip(shape)
            .contextMenu(menu)
            .background(if (entry.isMine) colors.action else colors.cardRaised)
            .border(1.dp, if (mentionsMe) colors.ring else Color.Transparent, shape)
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (replied != null) {
            val quoteColor = if (entry.isMine) colors.onActionSecondary else colors.textSecondary
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(quoteColor, OnvoShape.pill))
                Column {
                    Text(
                        if (replied.isMine) tr("player.member.you") else replied.senderName,
                        style = OnvoTheme.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = if (entry.isMine) colors.onAction else colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        replied.message.text,
                        style = OnvoTheme.type.caption,
                        color = quoteColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Text(
            buildAnnotatedString {
                append(text)
                for (range in RoomMentions.ranges(text, names)) addStyle(mention, range.first, range.last + 1)
            },
            color = if (entry.isMine) colors.onAction else colors.text,
            style = OnvoTheme.type.callout.copy(textDirection = TextDirection.Content),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReactionChips(
    reactions: List<me.onvo.play.contract.RoomChatReaction>,
    selfId: String?,
    canReact: Boolean,
    onReact: (String) -> Unit,
) {
    val grouped =
        reactions
            .mapNotNull { reaction -> reaction.emoji?.takeIf(String::isNotEmpty)?.let { it to reaction } }
            .groupBy({ it.first }, { it.second })
    val colors = OnvoTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((emoji, list) in grouped) {
            val isMine = selfId != null && list.any { it.from == selfId }
            Row(
                Modifier
                    .clip(OnvoShape.pill)
                    .background(if (isMine) colors.accentSoft else colors.cardRaised)
                    .border(1.dp, if (isMine) colors.accent else colors.hairline, OnvoShape.pill)
                    .pressable(enabled = canReact, shape = OnvoShape.pill, onClick = { onReact(emoji) })
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(emoji, style = OnvoTheme.type.caption)
                if (list.size > 1) {
                    Text(
                        "${list.size}",
                        style = OnvoTheme.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isMine) colors.accent else colors.textSecondary,
                    )
                }
            }
        }
    }
}

/** Bubbles of a run lean on each other on the sender's side. */
private fun bubbleShape(row: ChatRow): Shape {
    val round = OnvoRadius.bubble
    val top = if (row.startsRun) round else OnvoRadius.bubbleTail
    val bottom = if (row.endsRun) round else OnvoRadius.bubbleTail
    return if (row.entry.isMine) RoundedCornerShape(round, top, bottom, round) else RoundedCornerShape(top, round, round, bottom)
}

@Composable
private fun bubbleMenu(
    state: PlayerState,
    entry: ChatEntry,
    prompts: PanelPrompts,
    onIntent: (PlayerIntent) -> Unit,
): List<MenuEntry> {
    val seat = entry.message.from
    val person = state.person(seat)
    val direct = RoomChatTarget.Direct(seat)
    val copy = MenuEntry(tr("player.chat.copy"), OnvoIcon.Copy) { onIntent(PlayerIntent.CopyText(entry.message.text)) }
    val reply = MenuEntry(tr("inbox.message.reply"), OnvoIcon.Reply) { onIntent(PlayerIntent.ReplyTo(entry)) }
    val canReact = state.room?.takesReactions == true && !entry.isPending
    val reactEntries =
        if (canReact) {
            listOf("❤️", "😂", "🔥", "👏").map { emoji ->
                MenuEntry(emoji, OnvoIcon.Smile) { onIntent(PlayerIntent.React(entry.message.id, emoji)) }
            }
        } else {
            emptyList()
        }
    if (entry.isMine) return buildList {
        if (!entry.isPending) add(reply)
        add(copy)
        addAll(reactEntries)
    }
    val profile = MenuEntry(tr("player.member.viewProfile"), OnvoIcon.Person) { onIntent(PlayerIntent.Show(PlayerPanel.Profile(seat))) }
    val message = MenuEntry(tr("player.member.message"), OnvoIcon.Chat) { onIntent(PlayerIntent.Conversation(direct)) }
    val hide = MenuEntry(tr("player.chat.hidePlayer"), OnvoIcon.EyeOff) { onIntent(PlayerIntent.HideMessages(seat, true)) }
    // Nobody knows the account of a guest. The room they write in can be looked at.
    val room = state.room?.takeIf { it.listing.listed }
    val game = state.game?.takeUnless { it.isLink }
    val about =
        when {
            person != null -> PlayerReport.OfPlayer(person)
            room != null && game != null -> PlayerReport.OfRoom(room.id, game.id)
            else -> null
        }
    val report =
        MenuEntry(
            tr(if (person != null) "player.profile.report" else "player.room.report"),
            OnvoIcon.Flag,
            isDestructive = true,
            startsSection = true,
        ) { prompts.report = about }
    val block =
        MenuEntry(tr("postMenu.block", "username" to person?.username.orEmpty()), OnvoIcon.Ban, isDestructive = true) {
            prompts.blocking =
                person
        }
    return buildList {
        add(reply)
        add(copy)
        addAll(reactEntries)
        if (person != null) add(profile)
        if (direct in state.chat.conversations && state.chat.target != direct) add(message)
        add(hide)
        if (about != null) add(report)
        if (state.session.hasAccount && person != null) add(block)
    }
}
