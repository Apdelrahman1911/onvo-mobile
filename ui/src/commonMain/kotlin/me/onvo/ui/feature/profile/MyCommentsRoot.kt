package me.onvo.ui.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.onvo.presentation.feature.profile.MyCommentsViewModel
import me.onvo.ui.common.PagesHeader
import me.onvo.ui.common.onvoText
import me.onvo.ui.feature.home.PostThreadColumn
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun MyCommentsRoot(onBack: () -> Unit, onConversation: (String, String?) -> Unit, viewModel: MyCommentsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.resume() }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { viewModel.resume() }
    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= list.layoutInfo.totalItemsCount - 4 } }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd && state.hasMore && !state.error) viewModel.load(true) }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background).navigationBarsPadding()) {
        PagesHeader(onvoText("My comments", "تعليقاتي"), onBack = onBack)
        Text(onvoText("Only you can see this list. Your comments stay in their conversations.", "هذه القائمة خاصة بك. تعليقاتك تظل ظاهرة داخل محادثاتها."),
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = OnvoTheme.colors.onSurfaceVariant,
            style = OnvoTheme.typography.bodySmall)
        LazyColumn(state = list, modifier = Modifier.weight(1f)) {
            items(state.items, key = { it.id }) { post ->
                PostThreadColumn(post = post, showActions = false, onPostClick = { onConversation(post.id, post.threadId) },
                    onAuthorClick = {}, onLike = {}, onBookmark = {}, onReply = {}, onShare = {})
                TextButton(onClick = { onConversation(post.id, post.threadId) }, modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(onvoText("View conversation", "عرض المحادثة"))
                }
                HorizontalDivider(color = OnvoTheme.colors.threadBorder)
            }
            item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        state.loading -> CircularProgressIndicator(color = OnvoTheme.colors.accent)
                        state.error -> TextButton(onClick = viewModel::retry) { Text(onvoText("Couldn't load. Try again", "تعذر التحميل. حاول مجددًا")) }
                        state.items.isEmpty() -> Text(onvoText("Your comments will appear here", "ستظهر تعليقاتك هنا"), color = OnvoTheme.colors.onSurfaceVariant)
                        state.hasMore -> TextButton(onClick = { viewModel.load(true) }) { Text(onvoText("Load more", "عرض المزيد")) }
                    }
                }
            }
        }
    }
}
