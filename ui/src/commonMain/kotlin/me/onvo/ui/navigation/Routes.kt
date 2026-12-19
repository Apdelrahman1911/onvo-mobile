package me.onvo.ui.navigation

/**
 * Navigation 3 route keys.
 *
 * These are plain data classes/objects used as [androidx.navigation3.ui.NavDisplay] keys via the
 * flattened [TopLevelBackStack] (`SnapshotStateList<OnvoRoute>`). Nav3 keys entries by their type
 * ([androidx.navigation3.runtime.entryProvider] `entry<T>`) and the saveable-state / ViewModel-store
 * decorators key off the route's identity — NOTHING serializes a route object (the back stack is an
 * in-memory `SnapshotStateList`, not a `rememberSaveable` with a kotlinx-serialization Saver).
 *
 * They were previously `@Serializable` (a carry-over from the pre-Nav3 design). That annotation was
 * unused — no `OnvoRoute.serializer()` / encode / decode call exists anywhere — and the generated
 * `$Companion`/`$$serializer` inner classes were pure dead weight. A stale/dirty incremental build
 * once packaged a recompiled `Followers.class` without its sibling `Followers$Companion.class`,
 * producing a `NoClassDefFoundError` at `Followers.<clinit>`. Dropping `@Serializable` removes the
 * generated companions entirely, so that failure surface no longer exists. If back-stack persistence
 * across process death is ever needed, reintroduce serialization at that single boundary instead of
 * annotating every route.
 */
sealed interface OnvoRoute

// ─── Signed-out flow ────────────────────────────────────────────────────────────

data object Onboarding : OnvoRoute

data object Login : OnvoRoute

/** Step 2 of the RN two-step login flow — opened after `/v2/auth/check` resolves. */
data class LoginPassword(
    val candidateId: String,
    val username: String? = null,
    val fullname: String? = null,
    val avatarUrl: String? = null,
    val emailOrPhone: String? = null,
) : OnvoRoute

data object Signup : OnvoRoute

data object ForgotPassword : OnvoRoute

// ─── Signed-in tab destinations ─────────────────────────────────────────────────

data object Home : OnvoRoute

data object Discovery : OnvoRoute

data object Messages : OnvoRoute

data object DirectMessages : OnvoRoute

data class DirectThread(val userId: String, val username: String? = null) : OnvoRoute

data object Notifications : OnvoRoute

data object Search : OnvoRoute

// ─── Shared destinations across tabs ────────────────────────────────────────────

data class Profile(
    val userId: String? = null,
    val username: String? = null,
) : OnvoRoute

data class PostDetails(
    /** A selected message. A post-only notification opens the root without selecting a comment. */
    val postId: String?,
    val threadId: String? = null,
) : OnvoRoute {
    init { require(!postId.isNullOrBlank() || !threadId.isNullOrBlank()) }
}

data class Followers(
    val userId: String,
    val showFollowing: Boolean = false,
) : OnvoRoute

data object Bookmarks : OnvoRoute
data object MyComments : OnvoRoute

// ─── Drawer-routed destinations ─────────────────────────────────────────────────

data object Settings : OnvoRoute

data object SettingsYourAccount : OnvoRoute

data object SettingsSafety : OnvoRoute

data object SettingsInbox : OnvoRoute

data object SettingsNotifications : OnvoRoute

data object IdQr : OnvoRoute

/**
 * RN parity — `components/web-id/QRCode.jsx`. The QR card screen routed
 * separately from [IdQr] (which renders the "Account Control" hub). RN
 * collapses both behind a single swipeable tab; KMP exposes [QrCard] as a
 * pushable destination off the hub's avatar bubble so the card has a real
 * route in the back-stack.
 */
data object QrCard : OnvoRoute

// ─── Modals ─────────────────────────────────────────────────────────────────────

data class StoryViewer(
    val authorId: String,
    val startIndex: Int = 0,
) : OnvoRoute

data class NotificationStory(val storyId: String) : OnvoRoute

data class NotificationInboxMessage(val messageId: String) : OnvoRoute

data object AddStory : OnvoRoute

data class SendBox(
    val toUserId: String? = null,
    val replyToPostId: String? = null,
    val threadId: String? = null,
    val quotePostId: String? = null,
    val inboxMessageId: String? = null,
    val initialTool: String? = null,
) : OnvoRoute

data class Conversation(
    val userId: String,
    val username: String? = null,
) : OnvoRoute

data class Reply(
    val targetId: String,
    val threadId: String? = null,
) : OnvoRoute

data object Music : OnvoRoute

data object Movies : OnvoRoute

data object BoardDrawing : OnvoRoute

data class Browser(
    val url: String,
) : OnvoRoute

data class Report(
    val targetId: String,
    // What [targetId] refers to, so the report is filed against the right backend table
    // (`POST /v3/reports` requires `target_type`). Defaults to Message — the common "report this
    // post" case; profile→User and story→Story openers pass the matching type.
    val targetType: me.onvo.domain.repository.ReportTarget = me.onvo.domain.repository.ReportTarget.Message,
) : OnvoRoute

data object Premium : OnvoRoute

data object Coder : OnvoRoute

data object PlayerFullScreen : OnvoRoute

data object ProfileEdit : OnvoRoute

data object UsernameEdit : OnvoRoute

data object PasswordEdit : OnvoRoute

data object EmailEdit : OnvoRoute

data object PhoneEdit : OnvoRoute
