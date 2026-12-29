package me.onvo.domain.build

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Creator game analytics from `GET /v3/creator/analytics?days=7|30|90&game=...`. */
data class CreatorReport(
    val online: Int = 0,
    val totals: Metrics = Metrics(),
    val timing: Timing? = null,
    val previous: Metrics = Metrics(),
    val daily: ImmutableList<Day> = persistentListOf(),
    val sources: ImmutableList<Source> = persistentListOf(),
    val retention: ImmutableList<Retention> = persistentListOf(),
    val games: ImmutableList<GameRank> = persistentListOf(),
    val campaigns: ImmutableList<Campaign> = persistentListOf(),
    val versions: ImmutableList<Version> = persistentListOf(),
) {
    val hasPlaytime: Boolean get() = totals.seconds > 0
    val isEmpty: Boolean get() = totals == Metrics() && online == 0 && campaigns.isEmpty()

    /**
     * Only starts in this period with measured activity. Total time also includes
     * sessions that started before the first day.
     */
    data class Timing(
        val measuredStarts: Int,
        val measuredSeconds: Int,
    ) {
        fun fits(totals: Metrics): Boolean =
            measuredStarts >= 0 &&
                measuredStarts <= totals.starts &&
                measuredSeconds >= measuredStarts &&
                measuredSeconds <= totals.seconds &&
                (measuredStarts > 0 || measuredSeconds == 0)
    }

    data class Metrics(
        val opens: Int = 0,
        val starts: Int = 0,
        val players: Int = 0,
        val seconds: Int = 0,
        val guests: Int = 0,
        val free: Int = 0,
        val plus: Int = 0,
        val creators: Int = 0,
        val multiplayer: Int = 0,
        val memberLikes: Int = 0,
        val rooms: Int = 0,
        val joins: Int = 0,
        val errors: Int = 0,
        val impressions: Int = 0,
        val returning: Int = 0,
        val saves: Int = 0,
        val ratings: Int = 0,
        val shares: Int = 0,
    )

    data class Day(
        val day: String,
        val metrics: Metrics,
    )

    data class Source(
        val source: String,
        val opens: Int,
        val starts: Int,
        val players: Int? = null,
    )

    data class GameRank(
        val game: String,
        val starts: Int = 0,
        val players: Int = 0,
        val seconds: Int = 0,
    )

    data class Campaign(
        val id: String,
        val impressions: Int = 0,
        val interactions: Int = 0,
        val reach: Int = 0,
        val visits: Int = 0,
    )

    data class Version(
        val game: String = "",
        val version: Int,
        val starts: Int = 0,
        val seconds: Int = 0,
        val errors: Int = 0,
    )

    data class Retention(
        val day: Int,
        val cohort: Int,
        val retained: Int,
    ) {
        val share: Double? get() = if (cohort > 0) retained.toDouble() / cohort.toDouble() else null
    }

    enum class Period(
        val days: Int,
    ) {
        Week(7),
        Month(30),
        Quarter(90),
    }
}
