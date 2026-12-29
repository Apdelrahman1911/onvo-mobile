package me.onvo.feature.projects.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import me.onvo.core.format.OnvoCountry
import me.onvo.design.components.CountryFlag
import me.onvo.design.text.tr
import me.onvo.design.theme.LocalLanguage
import me.onvo.design.theme.OnvoSpacing
import me.onvo.domain.build.CreatorEngagement
import me.onvo.domain.build.CreatorReport

@Composable
internal fun GeographySections(detail: CreatorEngagement) {
    val language = LocalLanguage.current
    val countries = detail.countries?.filter { it.visible }?.sortedByDescending { it.players }
    val regions = detail.regions?.filter { it.visible }?.sortedByDescending { it.players }

    if (countries != null) {
        InsightSection(tr("insights.countries")) {
            if (countries.isEmpty()) {
                InsightNote("insights.geoEmpty")
            } else {
                val peak = countries.first().players
                InsightList<CreatorEngagement.Country>(rows = countries, keyOf = { it.country }) { row ->
                    val countryInfo = OnvoCountry.byCode[row.country.uppercase()]
                    InsightExpandableRow(
                        key = row.country,
                        header = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
                            ) {
                                if (countryInfo != null) {
                                    CountryFlag(countryInfo.id)
                                }
                                InsightBar(
                                    label = countryInfo?.name(language) ?: row.country,
                                    value = row.players,
                                    maximum = peak,
                                )
                            }
                        },
                        detail = {
                            InsightFacts(
                                listOf(
                                    "studio.insights.plays" to InsightText.count(row.starts),
                                    "studio.insights.returning" to InsightText.fraction(row.returning, row.players),
                                    "studio.insights.playtime" to if (row.withTime > 0) InsightText.duration(row.seconds) else "—",
                                    "studio.insights.withTime" to InsightText.fraction(row.withTime, row.starts),
                                ),
                            )
                            InsightNote("insights.countryTiming")
                        },
                    )
                }
            }
            InsightNote("insights.geoNote")
        }
    }

    if (regions != null && (regions.isNotEmpty() || countries == null)) {
        InsightSection(tr("insights.regions")) {
            if (regions.isEmpty()) {
                InsightNote("insights.geoEmpty")
            } else {
                val peak = regions.first().players
                regions.forEach { region ->
                    InsightBar(
                        label = InsightText.regionName(region.area),
                        value = region.players,
                        maximum = peak,
                    )
                }
            }
            if (countries == null) InsightNote("insights.regionOnly")
        }
    }
}

@Composable
internal fun PlayersDetailSections(detail: CreatorEngagement) {
    InsightFactsSection(
        titleKey = "insights.recentPlayers",
        rows =
            listOf(
                "insights.today" to InsightText.count(detail.dau),
                "insights.trailing7" to InsightText.count(detail.wau),
                "insights.trailing30" to InsightText.count(detail.mau),
                "insights.stickiness" to if (detail.mau > 0) InsightText.percent(detail.dau.toDouble() / detail.mau.toDouble()) else "—",
            ),
        noteKey = "insights.audienceNote",
    )
    InsightFactsSection(
        titleKey = "insights.backWithin",
        rows =
            listOf(
                "insights.firstWeek" to InsightText.fraction(detail.back7, detail.mature7),
                "insights.firstMonth" to InsightText.fraction(detail.back30, detail.mature30),
                "insights.memberPlayers" to InsightText.count(detail.members),
                "insights.memberTime" to if (detail.memberSeconds > 0) InsightText.duration(detail.memberSeconds) else "—",
            ),
        noteKey = "insights.cohortNote",
    )
}

@Composable
internal fun DevicesSections(devices: List<CreatorEngagement.Device>) {
    val families =
        listOf(
            "device" to "insights.devices",
            "os" to "insights.os",
            "browser" to "insights.browsers",
        )
    val eligible = devices.filter { it.starts >= CreatorEngagement.MINIMUM_AUDIENCE }
    families.forEach { (family, titleKey) ->
        val rows = eligible.filter { it.family == family }.sortedByDescending { it.starts }
        if (rows.isNotEmpty() || (family == "device" && eligible.isEmpty())) {
            InsightSection(tr(titleKey)) {
                if (rows.isEmpty()) {
                    InsightNote("insights.geoEmpty")
                } else {
                    val peak = rows.first().starts
                    InsightList(rows = rows, keyOf = { it.id }) { row ->
                        InsightBar(label = deviceName(row.name), value = row.starts, maximum = peak)
                    }
                }
                InsightNote("insights.deviceNote")
            }
        }
    }
}

@Composable
private fun deviceName(name: String): String =
    when (name) {
        "Mobile" -> tr("insights.deviceMobile")
        "Tablet" -> tr("insights.deviceTablet")
        "Desktop" -> tr("insights.deviceDesktop")
        else -> name
    }

@Composable
internal fun TopGamesSection(
    games: List<CreatorReport.GameRank>,
    titles: Map<String, String>,
) {
    val sorted = games.sortedByDescending { it.starts }
    InsightSection(tr("insights.topGames")) {
        InsightList<CreatorReport.GameRank>(rows = sorted, keyOf = { it.game }) { game ->
            InsightExpandableRow(
                key = game.game,
                header = {
                    InsightRow(
                        label = titles[game.game] ?: game.game,
                        value = "${InsightText.count(game.starts)} · ${tr("studio.insights.plays")}",
                    )
                },
                detail = {
                    InsightFacts(
                        listOf(
                            "studio.store.details.players" to InsightText.count(game.players),
                            "studio.insights.playtime" to if (game.seconds > 0) InsightText.duration(game.seconds) else "—",
                        ),
                    )
                },
            )
        }
    }
}
