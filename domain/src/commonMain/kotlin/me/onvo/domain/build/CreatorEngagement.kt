package me.onvo.domain.build

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import me.onvo.core.format.OnvoCountry

/**
 * One report from `GET /v3/creator/analytics/engagement`.
 * An all-games report is calculated by the service so a player who played two games still counts
 * once for the creator. Matches `apps/ios/Sources/Core/Models/CreatorEngagement.swift`.
 */
data class CreatorEngagement(
    val asOf: Int = 0,
    val sessions: Int = 0,
    val withTime: Int = 0,
    val activeP50Seconds: Int = 0,
    val activeP90Seconds: Int = 0,
    val activeSeconds: Int = 0,
    val meaningful: Int = 0,
    val peakMinutePlayers: Int = 0,
    val peakMinuteAt: Long = 0L,
    val members: Int = 0,
    val memberSeconds: Int = 0,
    val players: Int = 0,
    val replayers: Int = 0,
    val dau: Int = 0,
    val wau: Int = 0,
    val mau: Int = 0,
    val mature7: Int = 0,
    val back7: Int = 0,
    val mature30: Int = 0,
    val back30: Int = 0,
    val attempted: Int = 0,
    val ready: Int = 0,
    val failed: Int = 0,
    val cancelled: Int = 0,
    val unresolved: Int = 0,
    val timed: Int = 0,
    val readyP50Ms: Int = 0,
    val readyP95Ms: Int = 0,
    val within2s: Int = 0,
    val within5s: Int = 0,
    val within10s: Int = 0,
    val web: Int = 0,
    val ios: Int = 0,
    val android: Int = 0,
    val desktop: Int = 0,
    val network: Int = 0,
    val archive: Int = 0,
    val runtime: Int = 0,
    val timeout: Int = 0,
    val exposures: Int = 0,
    val opened: Int = 0,
    val converted: Int = 0,
    val hourly: ImmutableList<Hour> = persistentListOf(),
    // A missing breakdown is disabled or unsupported. An empty list means the report ran and no
    // rows qualified. Neither means zero players.
    val countries: ImmutableList<Country>? = null,
    val regions: ImmutableList<Region>? = null,
    val devices: ImmutableList<Device>? = null,
    val rooms: Rooms? = null,
    val storage: Storage? = null,
    val invites: ImmutableList<Invite>? = null,
    val performance: Performance? = null,
    val milestones: ImmutableList<Milestone>? = null,
    val releases: ImmutableList<Release>? = null,
) {
    /** Launch failures can be the only activity. They still belong in the panel. */
    val hasActivity: Boolean
        get() =
            sessions > 0 ||
                attempted > 0 ||
                exposures > 0 ||
                players > 0 ||
                mau > 0 ||
                hourly.any { it.attempts > 0 || it.errors > 0 || it.players > 0 } ||
                (rooms?.joins ?: 0) > 0 ||
                (invites?.any { it.sent > 0 } == true)

    data class Hour(
        val at: Long,
        val players: Int = 0,
        val attempts: Int = 0,
        val errors: Int = 0,
    )

    data class Country(
        val country: String,
        val players: Int = 0,
        val starts: Int = 0,
        val returning: Int = 0,
        val seconds: Int = 0,
        val withTime: Int = 0,
    ) {
        val visible: Boolean
            get() =
                OnvoCountry.byCode[country.uppercase()] != null &&
                    players >= MINIMUM_AUDIENCE &&
                    starts >= players &&
                    returning in 0..players &&
                    withTime in 0..starts &&
                    seconds >= withTime &&
                    (withTime > 0 || seconds == 0)
    }

    data class Region(
        val area: String,
        val players: Int = 0,
    ) {
        val visible: Boolean
            get() = area in ALLOWED_REGIONS && players >= MINIMUM_AUDIENCE
    }

    data class Device(
        val family: String,
        val name: String,
        val starts: Int = 0,
    ) {
        val id: String get() = "$family/$name"
    }

    data class Rooms(
        val created: Int = 0,
        val switches: Int = 0,
        val closed: Int = 0,
        val joins: Int = 0,
        val spectators: Int = 0,
        val leaves: Int = 0,
        val reconnects: Int = 0,
        val secondPlayer: Int = 0,
        val secondPlayerMs: Int = 0,
        val approvalWaits: Int = 0,
        val approvalWaitMs: Int = 0,
        val recovered: Int = 0,
        val recoveryMs: Int = 0,
        val playerSeconds: Int = 0,
    )

    data class Storage(
        val read: Int = 0,
        val wrote: Int = 0,
        val both: Int = 0,
    )

    data class Invite(
        val channel: String,
        val sent: Int = 0,
        val interested: Int = 0,
        val joined: Int = 0,
    )

    data class Performance(
        val samples: Int = 0,
        val downloadMs: Int = 0,
        val verifyMs: Int = 0,
        val mountMs: Int = 0,
        val archiveBytes: Long = 0L,
        val frameSamples: Int = 0,
        val slowFrames: Int = 0,
        val taskSamples: Int = 0,
        val slowTasks: Int = 0,
    )

    data class Milestone(
        val slot: Int,
        val started: Int = 0,
        val completed: Int = 0,
        val failed: Int = 0,
        val objectives: Int = 0,
        val tutorials: Int = 0,
    )

    data class Release(
        val version: Int,
        val guests: Int = 0,
        val free: Int = 0,
        val plus: Int = 0,
        val creators: Int = 0,
    )

    companion object {
        const val MINIMUM_AUDIENCE = 20
        val ALLOWED_REGIONS: Set<String> = setOf("002", "019", "142", "150", "009")
    }
}
