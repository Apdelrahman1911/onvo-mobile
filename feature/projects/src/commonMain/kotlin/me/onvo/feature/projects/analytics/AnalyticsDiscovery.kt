package me.onvo.feature.projects.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.max
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.build.CreatorEngagement
import me.onvo.domain.build.CreatorReport

@Composable
internal fun DiscoveryDetailSections(detail: CreatorEngagement) {
    InsightFactsSection(
        titleKey = "insights.coverJourney",
        rows =
            listOf(
                "insights.qualified" to InsightText.count(detail.exposures),
                "insights.opened" to InsightText.fraction(detail.opened, detail.exposures),
                "insights.converted" to InsightText.fraction(detail.converted, detail.opened),
            ),
        noteKey = "insights.journeyNote",
    )

    InsightFactsSection(
        titleKey = "insights.coverConversion",
        rows =
            listOf(
                "insights.ready" to InsightText.fraction(detail.converted, detail.exposures),
                "insights.noOpen" to InsightText.count(max(0, detail.exposures - detail.opened)),
                "insights.noStart" to InsightText.count(max(0, detail.opened - detail.converted)),
            ),
        noteKey = "insights.limits",
    )

    val invites = detail.invites
    if (invites != null) {
        if (invites.all { it.sent == 0 && it.interested == 0 && it.joined == 0 }) {
            EmptyBreakdownSection("insights.inviteSummary", "insights.noInvites")
        } else {
            InsightSection(tr("insights.inviteSummary")) {
                invites.forEach { invite ->
                    Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xs)) {
                        Text(
                            text = InsightText.sourceLabel(invite.channel),
                            style = OnvoTheme.type.callout.copy(fontWeight = FontWeight.SemiBold),
                            color = OnvoTheme.colors.text,
                        )
                        InsightFacts(
                            listOf(
                                "insights.inviteSent" to InsightText.count(invite.sent),
                                "insights.inviteInterest" to InsightText.count(invite.interested),
                                "insights.inviteJoined" to InsightText.count(invite.joined),
                            ),
                        )
                    }
                }
                InsightNote("insights.inviteNote")
            }
        }
    }
}

@Composable
internal fun CampaignsSection(campaigns: List<CreatorReport.Campaign>) {
    InsightFactsSection(
        titleKey = "insights.sponsoredPlacements",
        rows =
            listOf(
                "insights.campaignsWithActivity" to InsightText.count(campaigns.size),
                "studio.insights.impressions" to InsightText.count(campaigns.sumOf { it.impressions }),
                "post.interactions" to InsightText.count(campaigns.sumOf { it.interactions }),
                "insights.outboundClicks" to InsightText.count(campaigns.sumOf { it.visits }),
            ),
    )
}

@Composable
internal fun MilestonesSection(levels: List<CreatorEngagement.Milestone>) {
    InsightSection(tr("insights.progress")) {
        InsightList(rows = levels, keyOf = { it.slot }) { level ->
            Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xs)) {
                Text(
                    text = tr("insights.level", "slot" to InsightText.count(level.slot)),
                    style = OnvoTheme.type.callout.copy(fontWeight = FontWeight.SemiBold),
                    color = OnvoTheme.colors.text,
                )
                if (level.started > 0) {
                    InsightRow(tr("insights.cleared"), InsightText.fraction(level.completed, level.started))
                    InsightRow(tr("insights.missed"), InsightText.count(level.failed))
                }
                if (level.objectives > 0) {
                    InsightRow(tr("insights.objectives"), InsightText.count(level.objectives))
                }
                if (level.tutorials > 0) {
                    InsightRow(tr("insights.tutorials"), InsightText.count(level.tutorials))
                }
            }
        }
        InsightNote("insights.levelNote")
    }
}

@Composable
internal fun VersionsSections(
    versions: List<CreatorReport.Version>,
    releases: List<CreatorEngagement.Release>,
) {
    if (versions.isEmpty()) {
        EmptyBreakdownSection("insights.gameVersions", "insights.noVersions")
    } else {
        InsightSection(tr("insights.gameVersions")) {
            InsightList<CreatorReport.Version>(rows = versions, keyOf = { "${it.game}/${it.version}" }) { build ->
                InsightExpandableRow(
                    key = "${build.game}/${build.version}",
                    header = {
                        InsightRow(
                            label = "v${build.version}",
                            value = "${InsightText.count(build.starts)} · ${tr("studio.insights.plays")}",
                        )
                    },
                    detail = {
                        InsightFacts(
                            listOf(
                                "studio.insights.playtime" to if (build.seconds > 0) InsightText.duration(build.seconds) else "—",
                                "studio.insights.errors" to InsightText.count(build.errors),
                            ),
                        )
                    },
                )
            }
        }
    }

    if (releases.isNotEmpty()) {
        InsightSection(tr("insights.releaseAudience")) {
            InsightList<CreatorEngagement.Release>(rows = releases, keyOf = { it.version }) { row ->
                InsightExpandableRow(
                    key = row.version,
                    header = {
                        InsightRow(
                            label = "v${row.version}",
                            value = InsightText.count(row.guests + row.free + row.plus + row.creators),
                        )
                    },
                    detail = {
                        InsightRow(tr("studio.insights.guests"), InsightText.count(row.guests))
                        InsightRow(tr("studio.insights.free"), InsightText.count(row.free))
                        InsightRow("Plus", InsightText.count(row.plus))
                        InsightRow("Creator", InsightText.count(row.creators))
                    },
                )
            }
            InsightNote("insights.releaseNote")
        }
    }
}
