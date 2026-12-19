package me.onvo.ui.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.domain.feature.auth.AuthState
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.messaging.Conversation
import me.onvo.domain.feature.stories.Story
import me.onvo.domain.feature.stories.StoryGroup
import me.onvo.domain.repository.AuthRepository
import me.onvo.domain.repository.UserRepository
import me.onvo.domain.repository.MessagingRepository
import me.onvo.domain.repository.StoriesRepository
import me.onvo.presentation.feature.generic.StoriesContract
import me.onvo.presentation.feature.generic.StoriesViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.PagesHeader
import me.onvo.ui.common.onvoText
import me.onvo.ui.feature.generic.asComposeContext
import me.onvo.ui.feature.messages.InboxMessageCard
import me.onvo.ui.feature.stories.StoryViewerRoot
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

/** Resolve the exact owned question, including Archive, without changing Inbox list preferences. */
@Composable
fun NotificationInboxRoot(
    messageId: String, onBack: () -> Unit, onAnswer: (String) -> Unit,
    onProfile: (String) -> Unit, onPost: (String) -> Unit, onUpgrade: () -> Unit,
    onReport: (String) -> Unit,
    repository: MessagingRepository = koinInject(),
    users: UserRepository = koinInject(),
    interactions: PostInteractionStore = koinInject(),
    dispatchers: DispatcherProvider = koinInject(),
) {
    val account by users.currentUser.collectAsStateWithLifecycle(initialValue = null)
    var question by remember(messageId) { mutableStateOf<Conversation?>(null) }
    var loading by remember(messageId) { mutableStateOf(true) }
    var failed by remember(messageId) { mutableStateOf(false) }
    var retry by remember(messageId) { mutableIntStateOf(0) }
    LaunchedEffect(messageId, retry) {
        loading = true; failed = false
        try {
            withContext(dispatchers.io) { repository.fetchInboxMessage(messageId) }
                .onSuccess { question = it }.onFailure { failed = true }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        PagesHeader(title = onvoText("Message", "رسالة"), onBack = onBack)
        val current = question
        if (loading || failed || current == null) {
            TargetStatus(loading, failed) { retry++ }
        } else {
            LaunchedEffect(current.id) {
                if (current.unreadCount > 0) {
                    withContext(dispatchers.io) { repository.markSeen(listOf(current.id)) }
                        .onSuccess { question = current.copy(unreadCount = 0) }
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (current.isArchived) Text(onvoText("Archived message", "رسالة مؤرشفة"),
                    modifier = Modifier.padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.sm),
                    color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodySmall)
                val answer = {
                    interactions.seed(listOf(current.asComposeContext()))
                    onAnswer(current.lastMessage?.id ?: current.id)
                }
                InboxMessageCard(current, onClick = answer, onReplyClicked = answer,
                    onProfileClicked = { if (!current.isAnonymous && current.otherUserId.isNotBlank()) onProfile(current.otherUserId) },
                    isPlus = account?.permissions?.isPlusSubscriber == true,
                    onReport = { onReport(current.id) },
                    onChanged = onBack, onQuoteClicked = onPost, onUpgradeClicked = onUpgrade)
            }
        }
    }
}

/** A story notification always opens this story, never the first available author in the feed. */
@Composable
fun NotificationStoryRoot(
    storyId: String, onBack: () -> Unit, onReport: (String) -> Unit, onProfile: (String) -> Unit,
    viewModel: StoriesViewModel,
    repository: StoriesRepository = koinInject(), auth: AuthRepository = koinInject(),
    dispatchers: DispatcherProvider = koinInject(),
) {
    var story by remember(storyId) { mutableStateOf<Story?>(null) }
    var loading by remember(storyId) { mutableStateOf(true) }
    var failed by remember(storyId) { mutableStateOf(false) }
    var retry by remember(storyId) { mutableIntStateOf(0) }
    val session by auth.authState.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.effect) { if (it is StoriesContract.Effect.StoryDeleted) onBack() }
    LaunchedEffect(storyId, retry) {
        loading = true; failed = false
        try {
            withContext(dispatchers.io) { repository.fetchStory(storyId) }
                .onSuccess { story = it }.onFailure { failed = true }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    val current = story
    if (loading || failed || current == null) {
        Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
            PagesHeader(onvoText("Story", "قصة"), onBack = onBack)
            TargetStatus(loading, failed) { retry++ }
        }
    } else {
        val group = remember(current) { StoryGroup(current.authorId, current.authorUsername, current.authorFullname,
            current.authorAvatarUrl, persistentListOf(current), !current.viewerHasViewed) }
        StoryViewerRoot(group, isSelf = (session as? AuthState.Authenticated)?.userId == current.authorId,
            onClose = onBack, onReport = onReport, onOpenProfile = onProfile,
            onLikeToggle = { id, liked -> viewModel.onIntent(StoriesContract.Intent.StoryLiked(id, liked)) },
            onViewed = { viewModel.onIntent(StoriesContract.Intent.StoryViewed(it)) },
            onDelete = { viewModel.onIntent(StoriesContract.Intent.StoryDeleted(it)) })
    }
}

@Composable
private fun TargetStatus(loading: Boolean, failed: Boolean, retry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(OnvoTheme.spacing.xl), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        if (loading) CircularProgressIndicator(color = OnvoTheme.colors.accent)
        else {
            Text(if (failed) onvoText("Couldn’t load this content. Try again.", "تعذّر تحميل المحتوى. حاول مرة أخرى.")
                else onvoText("This content is no longer available.", "هذا المحتوى لم يعد متاحًا."),
                color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodyMedium)
            if (failed) TextButton(onClick = retry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(onvoText("Try again", "حاول مرة أخرى"), color = OnvoTheme.colors.accent)
            }
        }
    }
}
