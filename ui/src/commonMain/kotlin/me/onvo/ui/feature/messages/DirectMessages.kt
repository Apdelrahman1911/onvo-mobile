package me.onvo.ui.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import me.onvo.domain.feature.feed.PostContent
import me.onvo.presentation.feature.messages.DirectMessagesViewModel
import me.onvo.ui.common.PagesHeader
import me.onvo.ui.common.onvoText
import me.onvo.ui.common.relativeTime
import me.onvo.ui.feature.home.PostContentRender
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.theme.contentCard
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DirectMessagesRoot(
    onBack: () -> Unit,
    onOpen: (String, String) -> Unit,
    model: DirectMessagesViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.open() }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background).navigationBarsPadding()) {
        PagesHeader(onvoText("Direct messages", "الرسائل الخاصة"), onBack = onBack) {
            IconButton(onClick = { model.load() }, enabled = !state.loading) {
                Icon(Icons.Filled.Refresh, onvoText("Refresh", "تحديث"), tint = OnvoTheme.colors.onSurface)
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.conversations, key = { it.userId }) { peer ->
                Row(Modifier.fillMaxWidth().contentCard().clickable { onOpen(peer.userId, peer.username) }
                    .padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(OnvoTheme.colors.surfaceVariant),
                        contentAlignment = Alignment.Center) {
                        if (peer.avatarUrl.isNullOrBlank()) Icon(Icons.Filled.Person, null, tint = OnvoTheme.colors.onSurfaceVariant)
                        else AsyncImage(peer.avatarUrl, null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(peer.displayName, style = OnvoTheme.typography.titleSmall, color = OnvoTheme.colors.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((peer.lastMessage.content as? PostContent.Text)?.text ?: onvoText("Attachment", "مرفق"),
                            style = OnvoTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                            color = OnvoTheme.colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (peer.unreadCount > 0) Text(peer.unreadCount.toString(),
                        modifier = Modifier.background(OnvoTheme.colors.followingContainer, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        style = OnvoTheme.typography.labelMedium, color = OnvoTheme.colors.onFollowingContainer)
                    Text(relativeTime(peer.lastMessage.createdAt), style = OnvoTheme.typography.labelSmall,
                        color = OnvoTheme.colors.onSurfaceVariant)
                }
            }
            item {
                PageControl(state, model, state.conversations.isEmpty(),
                    onvoText("Open a profile to start a private chat.", "افتح ملفًا شخصيًا لبدء محادثة خاصة."))
            }
        }
    }
}

@Composable
fun DirectThreadRoot(
    userId: String,
    username: String?,
    onBack: () -> Unit,
    onProfile: () -> Unit,
    model: DirectMessagesViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    LaunchedEffect(userId) { model.open(userId) }
    LaunchedEffect(state.sent) { if (state.sent > 0) list.scrollToItem(0) }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background).navigationBarsPadding().imePadding()) {
        PagesHeader(username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: onvoText("Private chat", "محادثة خاصة"), onBack = onBack) {
            IconButton(onClick = onProfile) {
                Icon(Icons.Filled.Person, onvoText("Open profile", "فتح الملف الشخصي"), tint = OnvoTheme.colors.onSurface)
            }
            IconButton(onClick = { model.load() }, enabled = !state.loading) {
                Icon(Icons.Filled.Refresh, onvoText("Refresh", "تحديث"), tint = OnvoTheme.colors.onSurface)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true,
            contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.messages, key = { it.id }) { message ->
                Box(Modifier.fillMaxWidth(), contentAlignment = if (message.isFromMe) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (message.isFromMe) OnvoTheme.colors.accent.copy(alpha = .17f)
                            .compositeOver(OnvoTheme.colors.surface) else OnvoTheme.colors.surface)
                        .padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val content = message.content
                        if (content is PostContent.Text) Text(content.text, color = OnvoTheme.colors.onSurface,
                            style = OnvoTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
                        else PostContentRender(content, bodyMaxLines = Int.MAX_VALUE, messageId = message.id)
                        Text(relativeTime(message.createdAt), style = OnvoTheme.typography.labelSmall,
                            color = OnvoTheme.colors.onSurfaceVariant)
                    }
                }
            }
            item { PageControl(state, model, state.messages.isEmpty(), onvoText("Private chat", "محادثة خاصة")) }
        }
        if (state.sendFailed) Text(onvoText("Couldn’t send. Try again.", "تعذّر الإرسال. حاول مرة أخرى."),
            color = OnvoTheme.colors.error, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = state.draft, onValueChange = model::edit,
                modifier = Modifier.weight(1f), readOnly = state.sending, maxLines = 5, shape = RoundedCornerShape(24.dp),
                placeholder = { Text(onvoText("Private message", "رسالة خاصة")) })
            FilledIconButton(onClick = model::send, enabled = !state.sending && state.draft.isNotBlank(),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = OnvoTheme.colors.followingContainer,
                    contentColor = OnvoTheme.colors.onFollowingContainer)) {
                if (state.sending) CircularProgressIndicator(Modifier.size(20.dp))
                else Icon(Icons.AutoMirrored.Filled.Send, onvoText("Send", "إرسال"))
            }
        }
    }
}

@Composable
private fun PageControl(state: DirectMessagesViewModel.State, model: DirectMessagesViewModel, empty: Boolean, label: String) {
    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
        when {
            state.loading -> CircularProgressIndicator(Modifier.size(24.dp), color = OnvoTheme.colors.accent)
            state.loadFailed -> TextButton(onClick = { model.load(older = state.more) }) {
                Text(onvoText("Try again", "حاول مرة أخرى"), color = OnvoTheme.colors.accent)
            }
            state.more -> TextButton(onClick = { model.load(older = true) }) {
                Text(onvoText("Load more", "تحميل المزيد"), color = OnvoTheme.colors.accent)
            }
            empty -> Text(label, color = OnvoTheme.colors.onSurfaceVariant)
        }
    }
}
