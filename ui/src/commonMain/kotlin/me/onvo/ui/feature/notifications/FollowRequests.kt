package me.onvo.ui.feature.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.notifications.NotificationDestination
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.FollowerAction
import me.onvo.domain.repository.UserRepository
import me.onvo.ui.common.UserRow
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

@Composable
internal fun FollowRequests(
    refresh: Int,
    onOpen: (NotificationDestination) -> Unit,
    users: UserRepository = koinInject(),
    interactions: PostInteractionStore = koinInject(),
) {
    var rows by remember { mutableStateOf(emptyList<User>()) }
    var next by remember { mutableStateOf<PageCursor?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun load(cursor: PageCursor) {
        busy = true
        failed = false
        when (val page = users.fetchFollowRequests(cursor)) {
            is AppResult.Success -> {
                val prior = if (cursor == PageCursor.FirstPage) emptyList() else rows
                rows = (prior + page.value.items).distinctBy { it.id }
                next = page.value.nextCursor
            }
            is AppResult.Failure -> failed = true
        }
        busy = false
    }
    LaunchedEffect(refresh) { if (!busy) load(PageCursor.FirstPage) }
    if (rows.isEmpty() && !failed && next == null) return
    val title = onvoText("Follow requests", "طلبات المتابعة")
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
            Text(title + " (" + rows.size + if (next != null) "+)" else ")", color = OnvoTheme.colors.accent)
        }
        if (failed) TextButton(enabled = !busy, onClick = { scope.launch { load(PageCursor.FirstPage) } }) {
            Text(onvoText("Couldn’t update requests. Retry", "تعذّر تحديث الطلبات. أعد المحاولة"))
        }
        if (expanded) {
            for (user in rows) key(user.id) {
                UserRow(user, onClick = { onOpen(NotificationDestination.Profile(user.username, user.id)) })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (action in listOf(FollowerAction.Approve, FollowerAction.Decline)) {
                        val approve = action == FollowerAction.Approve
                        OutlinedButton(modifier = Modifier.weight(1f), enabled = !busy, onClick = {
                            scope.launch {
                                busy = true
                                failed = false
                                when (users.manageFollower(user.id, action)) {
                                    is AppResult.Success -> {
                                        rows = rows.filterNot { it.id == user.id }
                                        if (approve) interactions.relationshipsChanged()
                                        users.fetchCurrentUser()
                                    }
                                    is AppResult.Failure -> failed = true
                                }
                                busy = false
                            }
                        }) {
                            Text(if (approve) onvoText("Approve", "قبول") else onvoText("Decline", "رفض"),
                                color = if (approve) OnvoTheme.colors.accent else OnvoTheme.colors.onSurfaceVariant)
                        }
                    }
                }
            }
            next?.let { cursor ->
                TextButton(enabled = !busy, onClick = { scope.launch { load(cursor) } }) {
                    Text(onvoText("More requests", "المزيد من الطلبات"))
                }
            }
        }
    }
}

@Composable
internal fun RemoveFollower(user: User, users: UserRepository, onRemoved: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val interactions = koinInject<PostInteractionStore>()
    val remove = onvoText("Remove", "إزالة")
    TextButton(onClick = { confirm = true }) { Text(remove) }
    if (confirm) AlertDialog(
        onDismissRequest = { if (!busy) confirm = false },
        title = { Text(onvoText("Remove follower?", "إزالة المتابع؟")) },
        text = { Text(if (failed) onvoText("Couldn’t remove follower. Try again.", "تعذّرت الإزالة. أعد المحاولة.") else "@" + user.username) },
        dismissButton = { TextButton(enabled = !busy, onClick = { confirm = false }) { Text(onvoText("Cancel", "إلغاء")) } },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                scope.launch {
                    busy = true
                    when (users.manageFollower(user.id, FollowerAction.Remove)) {
                        is AppResult.Success -> {
                            interactions.relationshipsChanged()
                            users.fetchCurrentUser()
                            confirm = false
                            onRemoved()
                        }
                        is AppResult.Failure -> failed = true
                    }
                    busy = false
                }
            }) { Text(remove, color = OnvoTheme.colors.error) }
        },
    )
}
