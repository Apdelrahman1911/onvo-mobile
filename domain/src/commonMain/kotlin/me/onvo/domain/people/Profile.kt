package me.onvo.domain.people

import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** How the page of an account is drawn. */
enum class ProfileSkin(
    val wire: String,
) {
    Classic("classic"),
    Gamer("gamer"),
    ;

    companion object {
        fun of(wire: String?): ProfileSkin? = entries.firstOrNull { it.wire == wire }
    }
}

/**
 * One way the public page can look: a preview picture of this account's public page rendered by
 * the server (`GET /v3/settings` → `profile_looks`). Unknown skins are skipped gracefully.
 */
data class ProfileLook(
    val skin: ProfileSkin,
    val nameEn: String,
    val nameAr: String,
    val aboutEn: String,
    val aboutAr: String,
    val imageUrl: String,
    val imageWidth: Double = 0.0,
    val imageHeight: Double = 0.0,
) {
    val ratio: Float get() = if (imageWidth > 0.0 && imageHeight > 0.0) (imageWidth / imageHeight).toFloat() else 0.8f

    fun name(language: String): String = if (language.startsWith("ar", ignoreCase = true) && nameAr.isNotBlank()) nameAr else nameEn

    fun about(language: String): String = if (language.startsWith("ar", ignoreCase = true) && aboutAr.isNotBlank()) aboutAr else aboutEn
}

/** What stands at the top of a profile. */
enum class ProfileHeader(
    val wire: String,
) {
    None("none"),

    /** The game the creator pinned, if any. */
    Game("game"),
    Image("image"),
}

data class Profile(
    /** The person as lists show them, with the relationship filled in. */
    val author: Author,
    val status: Status = Status.Active,
    val givenName: String? = null,
    val country: String? = null,
    val gender: String? = null,
    val tagline: String? = null,
    val plusActive: Boolean = false,
    /** Public profile display language resolved by the server (`profile_language` override or owner's account language). */
    val profileLanguage: String? = null,
    val skin: ProfileSkin = ProfileSkin.Classic,
    val header: ProfileHeader = ProfileHeader.Game,
    val headerUrl: String? = null,
    val smallAvatar: Boolean = false,
    /** A story the viewer can open. */
    val storyId: String? = null,
    val createdAt: Instant? = null,
    val links: ImmutableList<ProfileLink> = persistentListOf(),
    val counts: Counts = Counts(),
    val isPrivate: Boolean = false,
    /** The viewer blocked this account. The API calls it muted. */
    val isBlocked: Boolean = false,
) {
    enum class Status { Active, Suspended, Deactivated, Deleted }

    data class Counts(
        val followers: Int = 0,
        val following: Int = 0,
        /** Own posts and answers. */
        val posts: Int = 0,
    )

    /** What the viewer gets to see below the header. */
    enum class Access { Open, Blocked, Locked, Requested }

    val id: String get() = author.id
    val username: String get() = author.username
    val name: String get() = author.name
    val avatarUrl: String? get() = author.avatarUrl
    val avatarUrlLarge: String? get() = author.avatarUrlLarge
    val isVerified: Boolean get() = author.isVerified
    val bio: String? get() = author.bio
    val follow: FollowState get() = author.follow
    val isAvailable: Boolean get() = status == Status.Active

    fun access(isSelf: Boolean): Access = when {
        isSelf -> Access.Open
        isBlocked -> Access.Blocked
        !isPrivate || follow == FollowState.Following -> Access.Open
        follow == FollowState.Requested -> Access.Requested
        else -> Access.Locked
    }

    /** Shows a tap at once, and the answer of the server after it. */
    fun with(next: FollowState): Profile {
        if (next == follow) return this
        val change =
            when {
                next == FollowState.Following -> 1
                follow == FollowState.Following -> -1
                else -> 0
            }
        return copy(
            author = author.with(next),
            counts = counts.copy(followers = (counts.followers + change).coerceAtLeast(0)),
            // Only private accounts answer with a request.
            isPrivate = isPrivate || next == FollowState.Requested,
        )
    }
}
