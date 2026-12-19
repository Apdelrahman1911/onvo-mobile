package me.onvo.ui.feature.stories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.onvo.core.result.AppResult
import me.onvo.domain.repository.StoryComment
import me.onvo.domain.repository.StoryDiscussion
import me.onvo.domain.repository.StoryPerson
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

internal enum class StoryPanel { Comments, Likes, Edit }

@Composable
private fun StoryPanel.title() = when (this) {
    StoryPanel.Comments -> onvoText("Comments", "التعليقات")
    StoryPanel.Likes -> onvoText("Likes", "الإعجابات")
    StoryPanel.Edit -> onvoText("Edit caption", "تعديل الوصف")
}

@Composable
internal fun StoryActions(owner: Boolean, select: (StoryPanel) -> Unit) {
    Row(horizontalArrangement = Arrangement.Center) {
        StoryPanel.entries.filter { owner || it == StoryPanel.Comments }.forEach { panel ->
            TextButton({ select(panel) }, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
                Icon(when (panel) {
                    StoryPanel.Comments -> Icons.Outlined.ChatBubbleOutline
                    StoryPanel.Likes -> Icons.Outlined.FavoriteBorder
                    StoryPanel.Edit -> Icons.Outlined.Edit
                }, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(panel.title(), style = OnvoTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StoryPanelSheet(
    id: String,
    panel: StoryPanel,
    caption: String,
    onOpenProfile: (String) -> Unit,
    onCaption: (String) -> Unit,
    close: () -> Unit,
    api: StoryDiscussion = koinInject(),
) {
    var comments by remember(id) { mutableStateOf(emptyList<StoryComment>()) }
    var people by remember(id) { mutableStateOf(emptyList<StoryPerson>()) }
    var draft by remember(id) { mutableStateOf(if (panel == StoryPanel.Edit) caption else "") }
    var parent by remember { mutableStateOf<StoryComment?>(null) }
    var anonymous by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id, revision) {
        loading = true
        loadError = false
        when (panel) {
            StoryPanel.Comments -> when (val result = api.comments(id)) {
                is AppResult.Success -> comments = result.value
                is AppResult.Failure -> loadError = true
            }
            StoryPanel.Likes -> when (val result = api.likers(id)) {
                is AppResult.Success -> people = result.value
                is AppResult.Failure -> loadError = true
            }
            StoryPanel.Edit -> Unit
        }
        loading = false
    }

    fun submit(action: suspend () -> Boolean) {
        if (busy) return
        busy = true
        failed = false
        scope.launch { try { failed = !action() } finally { busy = false } }
    }

    fun react(comment: StoryComment) = submit {
        val result = api.likeComment(comment.id, !comment.liked)
        if (result !is AppResult.Success) return@submit false
        fun update(row: StoryComment): StoryComment {
            if (row.id != comment.id || row.liked == result.value) return row
            return row.copy(liked = result.value, likes = (row.likes + if (result.value) 1 else -1).coerceAtLeast(0))
        }
        comments = comments.map { update(it).copy(replies = it.replies.map(::update)) }
        true
    }

    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = OnvoTheme.colors.surface) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(panel.title(), style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
            if (loading || busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (loadError) TextButton({ revision++ }) { Text(onvoText("Try again", "حاول مرة أخرى")) }
            if (failed) Text(onvoText("Couldn’t save. Try again.", "تعذّر الحفظ. حاول مرة أخرى."), color = OnvoTheme.colors.error)
            if (!loadError && !loading && panel != StoryPanel.Edit) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 400.dp)) {
                    if (people.isEmpty() && comments.isEmpty()) item {
                        Text(if (panel == StoryPanel.Likes) onvoText("No likes yet", "لا توجد إعجابات بعد")
                            else onvoText("Start the conversation", "ابدأ المحادثة"),
                            modifier = Modifier.padding(vertical = 20.dp), color = OnvoTheme.colors.onSurfaceVariant)
                    }
                    items(people, key = { it.id }) { person ->
                        Text(person.name, Modifier.fillMaxWidth().clickable { close(); onOpenProfile(person.id) }
                            .padding(vertical = 14.dp), style = OnvoTheme.typography.titleSmall)
                    }
                    comments.forEach { top ->
                        item(key = top.id) {
                            CommentLine(top, false, busy, onOpenProfile, { parent = top }, { react(top) })
                        }
                        items(top.replies, key = { it.id }) { reply ->
                            CommentLine(reply, true, busy, onOpenProfile, { parent = top }, { react(reply) })
                        }
                    }
                }
            }
            if (!loadError && !loading && panel != StoryPanel.Likes) {
                val editing = panel == StoryPanel.Edit
                parent?.let { target ->
                    TextButton({ parent = null }, enabled = !busy) {
                        Icon(Icons.Outlined.Close, onvoText("Cancel reply", "إلغاء الرد"))
                        Text(target.body.take(44), maxLines = 1)
                    }
                }
                OutlinedTextField(draft, { if (it.length <= (if (editing) 300 else 1000)) draft = it },
                    Modifier.fillMaxWidth(), enabled = !busy, maxLines = 4,
                    label = { Text(if (editing) StoryPanel.Edit.title() else onvoText("Add a comment", "أضف تعليقًا")) })
                if (!editing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(anonymous, { anonymous = it }, enabled = !busy)
                        Text(onvoText("Comment anonymously", "تعليق مجهول الهوية"),
                            style = OnvoTheme.typography.bodyMedium)
                    }
                }
                Button({
                    submit {
                        val text = draft.trim()
                        if (editing) {
                            if (api.editCaption(id, text) !is AppResult.Success) return@submit false
                            onCaption(text)
                            close()
                        } else {
                            val target = parent?.id
                            val result = api.comment(id, text, target, anonymous)
                            if (result !is AppResult.Success) return@submit false
                            val comment = result.value
                            comments = if (target == null) comments + comment else comments.map {
                                if (it.id == target) it.copy(replies = it.replies + comment) else it
                            }
                            parent = null
                            draft = ""
                        }
                        true
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy && (editing || draft.isNotBlank())) {
                    Text(if (editing) onvoText("Save", "حفظ") else onvoText("Send", "إرسال"))
                }
            }
        }
    }
}

@Composable
private fun CommentLine(
    item: StoryComment, nested: Boolean, busy: Boolean, profile: (String) -> Unit, reply: () -> Unit, like: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = if (nested) 24.dp else 0.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.author?.name ?: onvoText("ONVO Guest", "ضيف ONVO"),
                Modifier.clickable(enabled = item.author != null) { item.author?.let { profile(it.id) } },
                style = OnvoTheme.typography.titleSmall, color = OnvoTheme.colors.onSurface)
            Text(item.body, style = OnvoTheme.typography.bodyMedium, color = OnvoTheme.colors.onSurface)
            TextButton(reply, enabled = !busy) { Text(onvoText("Reply", "رد")) }
        }
        TextButton(like, enabled = !busy) {
            Icon(if (item.liked) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                if (item.liked) onvoText("Unlike", "إلغاء الإعجاب") else onvoText("Like", "إعجاب"),
                tint = if (item.liked) OnvoTheme.colors.error else OnvoTheme.colors.onSurfaceVariant)
            Text(item.likes.toString())
        }
    }
}
