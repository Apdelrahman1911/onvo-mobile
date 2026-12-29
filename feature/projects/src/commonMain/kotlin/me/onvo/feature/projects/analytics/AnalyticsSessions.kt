package me.onvo.feature.projects.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
import me.onvo.design.controls.pressable
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.build.CreatorEngagement

@Composable
internal fun SessionsDetailSections(detail: CreatorEngagement) {
    if (detail.hourly.isNotEmpty()) {
        InsightSection(tr("insights.hourly")) {
            HourlyBarChart(detail.hourly)
        }
    }

    val average =
        if (detail.withTime > 0) {
            (detail.activeSeconds.toDouble() / detail.withTime.toDouble()).roundToInt()
        } else {
            0
        }
    InsightFactsSection(
        titleKey = "insights.sessionQuality",
        rows =
            listOf(
                "insights.readySessions" to InsightText.count(detail.sessions),
                "insights.withTime" to InsightText.fraction(detail.withTime, detail.sessions),
                "insights.meaningful" to InsightText.fraction(detail.meaningful, detail.sessions),
                "insights.recordedAverage" to if (detail.withTime > 0) InsightText.duration(average) else "—",
                "insights.sameDay" to InsightText.fraction(detail.replayers, detail.players),
            ),
        noteKey = "insights.sessionNote",
    )

    InsightFactsSection(
        titleKey = "insights.activeRange",
        rows =
            listOf(
                "insights.medianActive" to if (detail.withTime > 0) InsightText.duration(detail.activeP50Seconds) else "—",
                "insights.p90Active" to if (detail.withTime > 0) InsightText.duration(detail.activeP90Seconds) else "—",
                "insights.minutePeak" to if (detail.peakMinutePlayers > 0) InsightText.count(detail.peakMinutePlayers) else "—",
                "insights.minutePeakTime" to if (detail.peakMinutePlayers > 0) InsightText.utc(detail.peakMinuteAt) else "—",
            ),
        noteKey = "insights.peakNote",
    )

    val storage = detail.storage
    if (storage != null) {
        if (storage.read == 0 && storage.wrote == 0) {
            EmptyBreakdownSection("insights.storageUse", "insights.noSaves")
        } else {
            InsightFactsSection(
                titleKey = "insights.storageUse",
                rows =
                    listOf(
                        "insights.saveRead" to InsightText.count(storage.read),
                        "insights.saveWrote" to InsightText.count(storage.wrote),
                        "insights.saveBoth" to InsightText.count(storage.both),
                    ),
                noteKey = "insights.saveNote",
            )
        }
    }
}

@Composable
internal fun EngagementDetailSections(
    detail: CreatorEngagement,
    singleGame: Boolean,
) {
    detail.rooms?.let { MultiplayerSection(it) }

    InsightFactsSection(
        titleKey = "insights.launchHealth",
        rows =
            listOf(
                "insights.attempts" to InsightText.count(detail.attempted),
                "insights.ready" to InsightText.fraction(detail.ready, detail.attempted),
                "insights.failed" to InsightText.count(detail.failed),
                "insights.cancelled" to InsightText.count(detail.cancelled),
                "insights.unresolved" to InsightText.count(detail.unresolved),
            ),
        noteKey = "insights.launchNote",
    )

    InsightFactsSection(
        titleKey = "insights.loadSpeed",
        rows =
            listOf(
                "insights.timed" to InsightText.fraction(detail.timed, detail.sessions),
                "insights.readyMedian" to if (detail.timed > 0) InsightText.millis(detail.readyP50Ms) else "—",
                "insights.readyP95" to if (detail.timed > 0) InsightText.millis(detail.readyP95Ms) else "—",
                "insights.within2" to InsightText.fraction(detail.within2s, detail.timed),
                "insights.within5" to InsightText.fraction(detail.within5s, detail.timed),
                "insights.within10" to InsightText.fraction(detail.within10s, detail.timed),
            ),
        noteKey = "insights.loadNote",
    )

    detail.performance?.let { perf ->
        if (perf.samples > 0) {
            PerformanceSection(perf)
        } else {
            EmptyBreakdownSection("insights.sampleTiming", "insights.noPerformance")
        }
    }

    if (singleGame) {
        detail.milestones?.let { levels ->
            if (levels.isEmpty()) {
                EmptyBreakdownSection("insights.progress", "insights.noLevels")
            } else {
                MilestonesSection(levels)
            }
        }
    }

    InsightFactsSection(
        titleKey = "insights.sessionErrors",
        rows =
            listOf(
                "insights.network" to InsightText.count(detail.network),
                "insights.archive" to InsightText.count(detail.archive),
                "insights.runtime" to InsightText.count(detail.runtime),
                "insights.timeout" to InsightText.count(detail.timeout),
            ),
    )

    val unknown = max(0, detail.sessions - detail.web - detail.ios - detail.android - detail.desktop)
    InsightSection(tr("insights.platform")) {
        InsightRow(tr("insights.web"), InsightText.count(detail.web))
        InsightRow("iOS", InsightText.count(detail.ios))
        InsightRow("Android", InsightText.count(detail.android))
        InsightRow(tr("insights.desktop"), InsightText.count(detail.desktop))
        InsightRow(tr("insights.unattributed"), InsightText.count(unknown))
    }
}

@Composable
private fun MultiplayerSection(rooms: CreatorEngagement.Rooms) {
    val total = rooms.created + rooms.switches + rooms.closed + rooms.joins + rooms.leaves + rooms.reconnects + rooms.spectators
    if (total <= 0) {
        EmptyBreakdownSection("insights.roomHealth", "insights.noRooms")
        return
    }
    InsightFactsSection(
        titleKey = "insights.roomHealth",
        rows =
            listOf(
                "insights.hosted" to InsightText.count(rooms.created),
                "insights.switched" to InsightText.count(rooms.switches),
                "insights.reachedTwo" to InsightText.fraction(rooms.secondPlayer, rooms.created + rooms.switches),
                "insights.secondPlayer" to InsightText.millis(rooms.secondPlayerMs, samples = rooms.secondPlayer),
                "insights.roomTime" to InsightText.duration(rooms.playerSeconds),
            ),
        noteKey = "insights.roomNote",
    )
    InsightFactsSection(
        titleKey = "insights.roomReliability",
        rows =
            listOf(
                "insights.roomJoins" to InsightText.count(rooms.joins),
                "insights.roomSpectators" to InsightText.count(rooms.spectators),
                "insights.roomLeaves" to InsightText.count(rooms.leaves),
                "insights.roomWaits" to InsightText.count(rooms.approvalWaits),
                "insights.roomApproval" to InsightText.millis(rooms.approvalWaitMs, samples = rooms.approvalWaits),
                "insights.roomReconnect" to InsightText.count(rooms.reconnects),
                "insights.roomRecovered" to InsightText.count(rooms.recovered),
                "insights.roomRecovery" to InsightText.millis(rooms.recoveryMs, samples = rooms.recovered),
                "insights.roomClose" to InsightText.count(rooms.closed),
            ),
    )
}

@Composable
private fun PerformanceSection(perf: CreatorEngagement.Performance) {
    InsightFactsSection(
        titleKey = "insights.sampleTiming",
        rows =
            listOf(
                "insights.sampleCount" to InsightText.count(perf.samples),
                "insights.sampleDownload" to InsightText.millis(perf.downloadMs, samples = perf.samples),
                "insights.sampleVerify" to InsightText.millis(perf.verifyMs, samples = perf.samples),
                "insights.sampleMount" to InsightText.millis(perf.mountMs, samples = perf.samples),
                "insights.sampleArchive" to InsightText.bytes(perf.archiveBytes / perf.samples.coerceAtLeast(1)),
            ),
        noteKey = "insights.sampleNote",
    )
    if (perf.frameSamples > 0 || perf.taskSamples > 0) {
        InsightFactsSection(
            titleKey = "insights.sampleHealth",
            rows =
                listOf(
                    "insights.sampleFrames" to InsightText.fraction(perf.slowFrames, perf.frameSamples),
                    "insights.sampleTasks" to InsightText.fraction(perf.slowTasks, perf.taskSamples),
                ),
            noteKey = "insights.sampleHealthNote",
        )
    }
}

@Composable
private fun HourlyBarChart(rows: List<CreatorEngagement.Hour>) {
    var selectedIdx by remember(rows) { mutableIntStateOf(rows.lastIndex.coerceAtLeast(0)) }
    val peak = max(rows.maxOfOrNull { it.players } ?: 1, 1)
    val colors = OnvoTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md)) {
        Row(
            Modifier.fillMaxWidth().height(120.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            rows.forEachIndexed { idx, row ->
                val heightFraction = (row.players.toFloat() / peak.toFloat()).coerceIn(0.06f, 1f)
                val isSelected = idx == selectedIdx
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressable(onClick = { selectedIdx = idx }),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(heightFraction)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(if (isSelected) colors.ring else colors.ring.copy(alpha = 0.45f)),
                    )
                }
            }
        }
        val active = rows.getOrNull(selectedIdx)
        if (active != null) {
            InsightRow(
                label = "${InsightText.utc(active.at)} UTC",
                value = "${InsightText.count(active.players)} · ${tr("studio.store.details.players")}",
            )
            InsightFacts(
                listOf(
                    "insights.attempts" to InsightText.count(active.attempts),
                    "insights.errors" to InsightText.count(active.errors),
                ),
            )
        }
    }
}
