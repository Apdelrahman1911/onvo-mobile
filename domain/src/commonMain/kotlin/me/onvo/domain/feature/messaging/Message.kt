package me.onvo.domain.feature.messaging

import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.PostContent

data class Conversation(
    val id: String,
    val otherUserId: String,
    val otherUsername: String,
    /** Display name (RN `sender.fullname`); falls back to the username when the backend omits it. */
    val otherFullName: String,
    val otherAvatarUrl: String?,
    val isArchived: Boolean,
    val isMuted: Boolean,
    val unreadCount: Int,
    val lastMessage: MessageSnippet?,
    val updatedAt: Instant,
    /** Anonymous sender ("ONVO Guest") — no real profile, so the name/avatar tap is suppressed. */
    val isAnonymous: Boolean = false,
    /**
     * Platform moderation flag (backend `flagged` on the inbox `MessageDto`): the inbound
     * question was auto-flagged as potentially harmful. The inbox card hides the body/media
     * behind a content warning until the recipient reveals it (matching the backend's intent
     * that the *recipient* chooses to reveal). [flaggedReason] is the category when supplied.
     */
    val flagged: Boolean = false,
    val flaggedReason: String? = null,
    val otherIsVerified: Boolean = false,
    /** Recipient-only hint authorized by the server; never derived from the raw guest alias. */
    val senderHint: InboxSenderHint? = null,
    val sentPostId: String? = null,
    val sentAnonymously: Boolean = false,
    val receipt: String? = null,
    val canUnsend: Boolean = false,
    /** Opaque block target for inbound questions only. Never display this value. */
    val moderationTarget: String? = null,
)

sealed interface InboxSenderHint {
    data object Locked : InboxSenderHint
    data class Revealed(val id: String?, val country: String?, val device: String?) : InboxSenderHint
}

data class MessageSnippet(
    val id: String,
    val text: String?,
    val isFromMe: Boolean,
    val createdAt: Instant,
    /**
     * Optional media preview URL for the latest message — RN renders message
     * media inline in the inbox card (see `MessageItem.jsx` + `MessageContent.jsx`).
     */
    val mediaUrl: String? = null,
    /**
     * Parent-message preview (RN `MessageContent.jsx` → `PostQoute.jsx`): the referenced
     * message a reply quotes, rendered as a bordered card (author header + text) AFTER the
     * body/media. Null when the message isn't a quote. Backend key is the misspelled `qoute`.
     */
    val quote: QuotedMessage? = null,
    /**
     * Rich media body for the latest message (RN `MessageContent.jsx` → `MediaRender`):
     * music/movie/draw/image inbox messages render as the same cards the feed uses.
     * Null when the message is plain text (then [text] is shown).
     */
    val content: PostContent? = null,
)

/**
 * The referenced message shown inside a quote preview (RN `components/posts/PostQoute.jsx`
 * + `PostHeader isQoute`). Backend `filterQoute` (`posts/main.js`) returns
 * `{ id, sender:{id,username,fullname,image,is_verified}, text, time_ago, is_anon }` — RN's
 * PostQoute renders ONLY the author header + the text (no media), so that is all we model.
 */
data class QuotedMessage(
    val id: String,
    val authorUsername: String,
    /** Display name (RN `sender.fullname`); falls back to the username. "ONVO Guest" when anonymous. */
    val authorFullName: String,
    val authorAvatarUrl: String?,
    val authorIsVerified: Boolean,
    val text: String?,
    val isAnonymous: Boolean,
    /** Pre-formatted relative time string from the backend (`time_ago`, e.g. "5m"). */
    val timeAgo: String?,
)

data class Message(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val senderUsername: String,
    val createdAt: Instant,
    val content: PostContent,
    val isAnonymous: Boolean,
    val isFromMe: Boolean,
    val replyToMessageId: String?,
)

/** Inbox filter rules screen — mirrors RN settings. */
data class InboxRules(
    val onlyRegistered: Boolean,
    val onlyVerified: Boolean,
    val filterProfanity: Boolean,
    val countryFilter: String?,
)

enum class InboxTab { Inbox, Archive, Sent }

data class InboxBucket(
    val tab: InboxTab,
    val conversations: ImmutableList<Conversation>,
    val hasMore: Boolean,
    /**
     * Keyset cursor for the NEXT (older) page. Production `/v2/posts/dm` paginates by `ls` = the oldest
     * loaded message's timestamp (`date < :ls`), NOT by offset — so the repo hands the VM the next
     * cursor to pass to load-more (same `fs`/`ls` scheme as the timeline). Null when there's no page.
     */
    val nextCursor: PageCursor? = null,
)
