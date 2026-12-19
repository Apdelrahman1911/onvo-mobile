package me.onvo.ui.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.feed.PostVisibility
import me.onvo.domain.repository.UserRepository
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.common.onvoText
import org.koin.compose.koinInject

@Composable
fun audienceLabel(value: PostVisibility): String = when (value) {
    PostVisibility.Private -> onvoText("Only me", "أنا فقط")
    PostVisibility.Followers -> onvoText("Followers", "المتابعون")
    PostVisibility.Public -> onvoText("Public", "عام")
}

/** A confirmed audience change is shared with every loaded surface. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostAudienceSheet(
    post: Post,
    onDismiss: () -> Unit,
    onSaved: (PostVisibility) -> Unit = {},
    interactions: PostInteractionStore = koinInject(),
    users: UserRepository = koinInject(),
) {
    val me by users.currentUser.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    var selected by remember(post.id) { mutableStateOf(post.visibility) }
    var pending by remember(post.id) { mutableStateOf(false) }
    var failed by remember(post.id) { mutableStateOf(false) }
    val allowed = post.isRoot && post.authorId == me?.user?.id && post.visibility != PostVisibility.Followers
    ModalBottomSheet(
        onDismissRequest = { if (!pending) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
            confirmValueChange = { !pending || it != SheetValue.Hidden }),
        containerColor = OnvoTheme.colors.background,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(onvoText("Post audience", "خصوصية المنشور"), style = OnvoTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))
            AudienceOptions(selected, enabled = allowed && !pending, onSelected = { selected = it; failed = false })
            if (failed) Text(onvoText("Couldn't update. Try again.", "تعذّر التحديث. حاول مرة أخرى."), color = OnvoTheme.colors.error)
            Spacer(Modifier.height(16.dp))
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = allowed && !pending && selected != post.visibility,
                onClick = {
                    if (pending) return@Button
                    pending = true; failed = false
                    val session = interactions.sessionVersion
                    scope.launch {
                        val result = interactions.setVisibility(post.threadId ?: post.id, selected)
                        if (session != interactions.sessionVersion) return@launch
                        pending = false
                        if (result is AppResult.Success) { onSaved(selected); onDismiss() } else failed = true
                    }
                },
            ) {
                if (pending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(onvoText("Save", "حفظ"))
            }
        }
    }
}

@Composable
fun AudienceOptions(selected: PostVisibility, enabled: Boolean = true, allowFollowers: Boolean = false, onSelected: (PostVisibility) -> Unit) {
    val audiences = if (allowFollowers) listOf(PostVisibility.Public, PostVisibility.Followers, PostVisibility.Private)
        else listOf(PostVisibility.Public, PostVisibility.Private)
    audiences.forEach { value ->
        Row(
            Modifier.fillMaxWidth().clickable(enabled = enabled) { onSelected(value) }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(when (value) {
                PostVisibility.Private -> Icons.Filled.Lock
                PostVisibility.Followers -> Icons.Filled.Group
                PostVisibility.Public -> Icons.Filled.Public
            },
                contentDescription = null, tint = OnvoTheme.colors.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(audienceLabel(value), style = OnvoTheme.typography.bodyMedium)
                Text(if (value == PostVisibility.Public) onvoText("Anyone can see this post", "يمكن للجميع رؤية المنشور")
                    else if (value == PostVisibility.Followers) onvoText("Visible to you and your followers", "مرئي لك ولمتابعيك")
                    else onvoText("Visible only to you", "مرئي لك فقط"),
                    style = OnvoTheme.typography.labelSmall, color = OnvoTheme.colors.onSurfaceVariant)
            }
            RadioButton(selected == value, onClick = { onSelected(value) }, enabled = enabled)
        }
    }
}
