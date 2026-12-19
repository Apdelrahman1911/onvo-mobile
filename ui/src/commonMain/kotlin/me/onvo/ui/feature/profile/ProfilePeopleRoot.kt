package me.onvo.ui.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import me.onvo.presentation.feature.profile.ProfilePeopleViewModel
import me.onvo.ui.common.PagesHeader
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ProfilePeopleRoot(userId: String, showFollowing: Boolean, onProfileClicked: (String) -> Unit, onBack: () -> Unit,
    viewModel: ProfilePeopleViewModel = koinViewModel()) {
    LaunchedEffect(userId) { viewModel.open(userId, showFollowing) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val page = state.page
    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= list.layoutInfo.totalItemsCount - 4 } }
    LaunchedEffect(nearEnd, page.cursor, state.following) { if (nearEnd && page.hasMore) viewModel.more() }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background).navigationBarsPadding()) {
        PagesHeader(onvoText("Connections", "المتابعات"), onBack = onBack)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(false, true).forEach { following ->
                TextButton(onClick = { viewModel.select(following) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(if (following) onvoText("Following", "يتابع") else onvoText("Followers", "المتابعون"),
                        color = if (state.following == following) OnvoTheme.colors.accent else OnvoTheme.colors.onSurfaceVariant)
                }
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f)) {
            if (page.rows.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (page.loading || (!page.loaded && !page.error)) CircularProgressIndicator(color = OnvoTheme.colors.accent)
                    else Text(if (page.error) onvoText("Couldn't load this list", "تعذر تحميل القائمة") else onvoText("No accounts here yet", "لا توجد حسابات هنا بعد"), color = OnvoTheme.colors.onSurfaceVariant)
                    if (page.error) TextButton(onClick = viewModel::retry) { Text(onvoText("Try again", "حاول مرة أخرى")) }
                }
            }
            items(page.rows, key = { it.id }) { user ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onProfileClicked(user.id) }.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(user.avatarUrl, null, modifier = Modifier.size(48.dp).clip(CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(user.fullName.ifBlank { user.username }, style = OnvoTheme.typography.bodyMedium, color = OnvoTheme.colors.onSurface, maxLines = 1)
                        Text("@${user.username}", style = OnvoTheme.typography.bodySmall, color = OnvoTheme.colors.onSurfaceVariant, maxLines = 1)
                        if (user.bio.isNotBlank()) Text(user.bio, style = OnvoTheme.typography.bodySmall, color = OnvoTheme.colors.onSurfaceVariant, maxLines = 2)
                    }
                }
            }
            if (page.rows.isNotEmpty()) item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    when {
                        page.loading -> CircularProgressIndicator(color = OnvoTheme.colors.accent)
                        page.error -> TextButton(onClick = viewModel::retry) { Text(onvoText("Couldn't load. Try again", "تعذر التحميل. حاول مجددًا")) }
                        page.hasMore -> TextButton(onClick = viewModel::more) { Text(onvoText("Load more", "عرض المزيد")) }
                        else -> TextButton(onClick = viewModel::refresh) { Text(onvoText("Refresh", "تحديث")) }
                    }
                }
            }
        }
    }
}
