package me.onvo.design.badges

import androidx.compose.runtime.Immutable

/** The artwork of a seal next to a name. */
enum class BadgeArtwork(
    val wireName: String,
) {
    Plus("plus"),
    Creator("creator"),
    Onvo("onvo"),
    Arcade("arcade"),
    Crown("crown"),
    Play("play"),

    /** The check of a business, in gold. Nobody can pick it. */
    Business("business"),

    /** The gold crest of somebody who leads a crew. */
    Crew("crew"),
    ;

    companion object {
        /** Null for names from a newer server. */
        fun of(name: String?): BadgeArtwork? = entries.firstOrNull { it.wireName == name }
    }
}

enum class BadgeMeaning(
    val key: String,
) {
    Plus("badge.plus"),
    Creator("badge.creator"),
    Onvo("badge.onvo"),
    Arcade("badge.arcade"),
    Crown("badge.crown"),
    Play("badge.play"),
    Verified("badge.verified"),
    Business("badge.business"),
    Crew("badge.crew"),
    Affiliate("badge.affiliate"),
}

/** The business or crew a person belongs to, drawn as a small square logo after their seals. */
@Immutable
data class BadgeAffiliation(
    val id: String,
    val username: String,
    val name: String,
    val avatarUrl: String? = null,
)

/**
 * One seal and what it says about the account. The two differ: a creator picks the artwork, and it
 * still means "verified game creator".
 */
@Immutable
data class BadgeMark(
    val artwork: BadgeArtwork,
    val meaning: BadgeMeaning,
    val business: BadgeAffiliation? = null,
) {
    /** A seal with its own meaning. */
    constructor(artwork: BadgeArtwork) : this(artwork, BadgeMeaning.valueOf(artwork.name))

    companion object {
        val Verified = BadgeMark(BadgeArtwork.Plus, BadgeMeaning.Verified)

        /**
         * The seals of an account, in order:
         *
         * 1. A business gets the gold check; a crew leader gets the gold crest.
         * 2. The seals the server lists in `badges` (excluding legacy `onvo`, `business`, `crew`).
         * 3. The seal of the membership (Creators may have picked other artwork for theirs).
         * 4. An account that is only verified gets the check, without claiming a paid plan.
         * 5. The logo of the business or crew the person belongs to, always last.
         */
        fun marks(
            membership: String? = null,
            creatorStyle: String? = null,
            badges: List<String> = emptyList(),
            hasPlus: Boolean = false,
            isVerified: Boolean = false,
            isBusiness: Boolean = false,
            affiliation: BadgeAffiliation? = null,
        ): List<BadgeMark> {
            val logo = affiliation?.let { listOf(BadgeMark(BadgeArtwork.Plus, BadgeMeaning.Affiliate, business = it)) }.orEmpty()
            val tier = BadgeArtwork.of(membership ?: if (hasPlus) "plus" else null)
            val restricted = setOf(BadgeArtwork.Onvo, BadgeArtwork.Business, BadgeArtwork.Crew)
            val picked = BadgeArtwork.of(creatorStyle)?.takeIf { it !in restricted }
            val leads = !isBusiness && BadgeArtwork.Crew.wireName in badges
            val own =
                when {
                    leads -> null
                    tier == BadgeArtwork.Creator -> picked ?: BadgeArtwork.Creator
                    isBusiness -> null
                    else -> tier
                }
            val gold =
                when {
                    isBusiness -> listOf(BadgeMark(BadgeArtwork.Business))
                    leads -> listOf(BadgeMark(BadgeArtwork.Crew))
                    else -> emptyList()
                }
            val goldOnly = setOf(BadgeArtwork.Business, BadgeArtwork.Crew)
            val artworks =
                (badges.mapNotNull { BadgeArtwork.of(it)?.takeIf { art -> art !in goldOnly } } + listOfNotNull(own)).distinct()
            if (artworks.isEmpty()) {
                val base = if (isVerified && gold.isEmpty()) listOf(Verified) else gold
                return base + logo
            }
            val middle =
                artworks.map {
                    if (it == own && tier == BadgeArtwork.Creator) BadgeMark(it, BadgeMeaning.Creator) else BadgeMark(it)
                }
            return gold + middle + logo
        }
    }
}
