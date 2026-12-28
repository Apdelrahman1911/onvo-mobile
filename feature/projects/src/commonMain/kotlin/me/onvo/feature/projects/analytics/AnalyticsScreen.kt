package me.onvo.feature.projects.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.format.OnvoFormat
import me.onvo.core.result.AppResult
import me.onvo.design.components.Card
import me.onvo.design.components.ChipBar
import me.onvo.design.components.Choice
import me.onvo.design.components.EmptyState
import me.onvo.design.components.ErrorState
import me.onvo.design.components.SectionHeader
import me.onvo.design.components.SegmentedPills
import me.onvo.design.components.SkeletonBox
import me.onvo.design.components.skeleton
import me.onvo.design.controls.OnvoPage
import me.onvo.design.controls.OnvoTopBar
import me.onvo.design.controls.pressable
import me.onvo.design.controls.rememberTopBarState
import me.onvo.design.haptics.rememberHaptics
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tabular
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoRadius
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSize
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.build.BuildRepository
import me.onvo.domain.build.CreatorReport
import me.onvo.domain.build.ProjectBoard
import me.onvo.feature.projects.StudioText
import me.onvo.navigation.LocalNavigator
import org.koin.compose.koinInject

private enum class AnalyticsMetric(
    val key: String,
) {
    Plays("studio.insights.plays"),
    Players("studio.store.details.players"),
    Playtime("studio.insights.playtime"),
    Opens("studio.insights.opens"),
    ;

    fun value(metrics: CreatorReport.Metrics): Int =
        when (this) {
            Plays -> metrics.starts
            Players -> metrics.players
            Playtime -> metrics.seconds
            Opens -> metrics.opens
        }

    fun format(value: Int): String =
        when (this) {
            Playtime -> formatDuration(value)
            else -> OnvoFormat.compact(value)
        }
}

/** Creator analytics dashboard for all studio games or one selected project (`Route.Analytics`). */
@Composable
internal fun AnalyticsRoot(
    initialGameId: String?,
    builds: BuildRepository = koinInject(),
    board: ProjectBoard = koinInject(),
) {
    val navigator = LocalNavigator.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val boardState by board.state.collectAsStateWithLifecycle()

    var selectedGameId by remember(initialGameId) { mutableStateOf(initialGameId) }
    var period by remember { mutableStateOf(CreatorReport.Period.Month) }
    var metric by remember { mutableStateOf(AnalyticsMetric.Plays) }
    var report by remember { mutableStateOf<CreatorReport?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<AppError?>(null) }

    val sharedGames = remember(boardState.projects) { boardState.projects.filter { it.live != null || it.link != null } }

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = builds.report(selectedGameId, period)) {
            is AppResult.Success -> {
                report = res.value
                isLoading = false
            }
            is AppResult.Failure -> {
                error = res.error
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (boardState.projects.isEmpty()) board.refresh()
    }
    LaunchedEffect(selectedGameId, period) { load() }

    OnvoPage(
        topBar = {
            OnvoTopBar(
                title = tr("studio.tab.analytics"),
                onBack = navigator::back,
                state = rememberTopBarState(scroll),
                isLarge = false,
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(padding)
                .padding(vertical = OnvoSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (initialGameId == null && sharedGames.size > 1) {
                val choices =
                    buildList {
                        add(Choice<String?>(null, tr("studio.list.filter.all")))
                        sharedGames.forEach { add(Choice<String?>(it.id, StudioText.title(it))) }
                    }.toImmutableList()
                ChipBar(
                    selection = selectedGameId,
                    choices = choices,
                    onSelect = { selectedGameId = it },
                    label = tr("studio.list.filter"),
                    modifier = Modifier.widthIn(max = OnvoSize.readable).fillMaxWidth().padding(bottom = OnvoSpacing.md),
                )
            }
            Column(
                Modifier
                    .widthIn(max = OnvoSize.readable)
                    .fillMaxWidth()
                    .padding(horizontal = OnvoSpacing.page)
                    .padding(bottom = OnvoSpacing.section),
                verticalArrangement = Arrangement.spacedBy(OnvoSpacing.section),
            ) {
                SegmentedPills(
                    selection = period,
                    choices =
                        persistentListOf(
                            Choice(CreatorReport.Period.Week, "7d"),
                            Choice(CreatorReport.Period.Month, "30d"),
                            Choice(CreatorReport.Period.Quarter, "90d"),
                        ),
                    onSelect = {
                        haptics.select()
                        period = it
                    },
                    fullWidth = true,
                    label = tr("studio.tab.analytics"),
                )

                when {
                    isLoading -> AnalyticsSkeleton()
                    error != null -> ErrorState(error, onRetry = { scope.launch { load() } })
                    report == null || report?.isEmpty == true ->
                        EmptyState(
                            title = tr("studio.insights.empty"),
                            message = tr("studio.insights.empty.body"),
                            icon = OnvoIcon.Chart,
                        )
                    else -> {
                        val loaded = report ?: return@Column
                        val selectedMetric = if (metric == AnalyticsMetric.Playtime && !loaded.hasPlaytime) AnalyticsMetric.Plays else metric
                        Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                            AnalyticsMetric.entries.chunked(2).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                                    row.forEach { item ->
                                        val missing = item == AnalyticsMetric.Playtime && !loaded.hasPlaytime
                                        MetricTile(
                                            metric = item,
                                            now = item.value(loaded.totals),
                                            before = if (missing) 0 else item.value(loaded.previous),
                                            selected = item == selectedMetric,
                                            missing = missing,
                                            onClick = {
                                                haptics.select()
                                                metric = item
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                            val timing = loaded.timing
                            if (timing != null && loaded.totals.starts > 0) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = OnvoSpacing.sm),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        tr("studio.insights.withTime"),
                                        style = OnvoTheme.type.callout,
                                        color = OnvoTheme.colors.textSecondary,
                                    )
                                    Text(
                                        "\u2066${OnvoFormat.grouped(timing.measuredStarts)} / ${OnvoFormat.grouped(loaded.totals.starts)}\u2069",
                                        style = OnvoTheme.type.callout.tabular(),
                                        color = OnvoTheme.colors.text,
                                    )
                                }
                            }
                            DailyChartCard(loaded, selectedMetric)
                        }
                        AudienceSection(loaded.totals)
                        if (loaded.sources.any { it.starts > 0 }) {
                            SourcesSection(loaded.sources)
                        }
                        if (loaded.retention.any { it.share != null }) {
                            RetentionSection(loaded.retention)
                        }
                        HabitsSection(loaded.totals)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    metric: AnalyticsMetric,
    now: Int,
    before: Int,
    selected: Boolean,
    missing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OnvoTheme.colors
    val share = if (before > 0) (now - before).toDouble() / before else null
    Column(
        modifier
            .clip(OnvoShape.xl)
            .background(colors.card)
            .border(1.6.dp, if (selected) colors.ring else Color.Transparent, OnvoShape.xl)
            .pressable(shape = OnvoShape.xl, enabled = !missing, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(tr(metric.key), style = OnvoTheme.type.meta, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(if (missing) "—" else metric.format(now), style = OnvoTheme.type.title.tabular(), color = colors.text, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (share != null && abs(share) >= 0.005) {
                val up = share > 0
                val tint = if (up) colors.accent else colors.textSecondary
                Icon(if (up) OnvoIcon.ArrowUp else OnvoIcon.ArrowDown, null, size = 13.dp, tint = tint)
                Text(formatPercent(abs(share)), style = OnvoTheme.type.caption.copy(fontWeight = FontWeight.SemiBold).tabular(), color = tint)
            } else {
                Text(if (before == 0) " " else "0%", style = OnvoTheme.type.caption.tabular(), color = colors.textSecondary)
            }
        }
    }
}

@Composable
private fun DailyChartCard(
    report: CreatorReport,
    metric: AnalyticsMetric,
) {
    val colors = OnvoTheme.colors
    val values =
        remember(report.daily, metric) {
            report.daily.map { day ->
                val raw = metric.value(day.metrics)
                if (metric == AnalyticsMetric.Playtime) raw / 60f else raw.toFloat()
            }
        }
    val peak = max(values.maxOrNull() ?: 1f, 1f)

    Card(Modifier.fillMaxWidth(), padding = OnvoSpacing.lg) {
        Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
            Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                val n = values.size
                if (n < 2) return@Canvas
                val gridColor = colors.hairline
                for (i in 0..2) {
                    val y = size.height * (i / 2f)
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                val dx = size.width / (n - 1).coerceAtLeast(1)
                val linePath = Path()
                val fillPath = Path()
                values.forEachIndexed { idx, v ->
                    val x = idx * dx
                    val y = size.height - (v / peak) * (size.height * 0.92f) - size.height * 0.04f
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, size.height)
                        fillPath.lineTo(x, y)
                    } else {
                        val prevX = (idx - 1) * dx
                        val prevY = size.height - (values[idx - 1] / peak) * (size.height * 0.92f) - size.height * 0.04f
                        val midX = (prevX + x) / 2f
                        linePath.cubicTo(midX, prevY, midX, y, x, y)
                        fillPath.cubicTo(midX, prevY, midX, y, x, y)
                    }
                    if (idx == n - 1) {
                        fillPath.lineTo(x, size.height)
                        fillPath.close()
                    }
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(colors.action.copy(alpha = 0.45f), colors.action.copy(alpha = 0.02f))),
                )
                drawPath(
                    path = linePath,
                    color = colors.ring,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            if (report.daily.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(report.daily.first().day.takeLast(5), style = OnvoTheme.type.caption.tabular(), color = colors.textTertiary)
                    Text(report.daily.last().day.takeLast(5), style = OnvoTheme.type.caption.tabular(), color = colors.textTertiary)
                }
            }
        }
    }
}

@Composable
private fun AudienceSection(totals: CreatorReport.Metrics) {
    val colors = OnvoTheme.colors
    val groups =
        listOf(
            Triple(tr("studio.insights.guests"), totals.guests, if (colors.isDark) Color(0xFF6FD3E0) else Color(0xFF4DB6C4)),
            Triple(tr("studio.insights.free"), totals.free, colors.text),
            Triple("Plus", totals.plus, colors.ring),
            Triple("Creator", totals.creators, if (colors.isDark) Color(0xFFAE97FF) else Color(0xFF8A6CF0)),
        )
    val total = max(groups.sumOf { it.second }, 1)
    AnalyticsSection(tr("studio.insights.audience")) {
        Row(
            Modifier.fillMaxWidth().height(12.dp).clip(OnvoShape.pill),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            groups.filter { it.second > 0 }.forEach { (_, count, tint) ->
                Box(Modifier.weight(count.toFloat()).fillMaxHeight().background(tint, OnvoShape.pill))
            }
        }
        groups.forEach { (name, count, tint) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).background(tint, CircleShape))
                Text(name, style = OnvoTheme.type.callout, color = colors.text, modifier = Modifier.weight(1f))
                Text(OnvoFormat.compact(count), style = OnvoTheme.type.callout.tabular(), color = colors.text)
                Text(
                    formatPercent(count.toDouble() / total),
                    style = OnvoTheme.type.callout.tabular(),
                    color = colors.textSecondary,
                    modifier = Modifier.widthIn(min = 44.dp),
                )
            }
        }
    }
}

@Composable
private fun SourcesSection(sources: List<CreatorReport.Source>) {
    val colors = OnvoTheme.colors
    val rows = remember(sources) { sources.filter { it.starts > 0 }.sortedByDescending { it.starts }.take(6) }
    val most = max(rows.firstOrNull()?.starts ?: 1, 1)
    AnalyticsSection(tr("studio.insights.sources")) {
        rows.forEach { row ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(sourceLabel(row.source), style = OnvoTheme.type.callout, color = colors.text)
                    Text(OnvoFormat.compact(row.starts), style = OnvoTheme.type.callout.tabular(), color = colors.textSecondary)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).clip(OnvoShape.pill).background(colors.fill)) {
                    Box(
                        Modifier
                            .fillMaxWidth((row.starts.toFloat() / most).coerceIn(0.04f, 1f))
                            .fillMaxHeight()
                            .background(colors.ring, OnvoShape.pill),
                    )
                }
            }
        }
    }
}

@Composable
private fun RetentionSection(retention: List<CreatorReport.Retention>) {
    val colors = OnvoTheme.colors
    AnalyticsSection(tr("studio.insights.retention")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
            retention.forEach { row ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(OnvoShape.lg)
                        .background(colors.fill)
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        row.share?.let(::formatPercent) ?: "–",
                        style = OnvoTheme.type.title.tabular(),
                        color = colors.text,
                    )
                    Text(
                        tr("studio.insights.day", "number" to row.day),
                        style = OnvoTheme.type.caption,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        Text(tr("studio.insights.retention.note"), style = OnvoTheme.type.meta, color = colors.textSecondary)
    }
}

@Composable
private fun HabitsSection(totals: CreatorReport.Metrics) {
    val colors = OnvoTheme.colors
    val rows =
        listOf(
            "studio.insights.returning" to totals.returning,
            "studio.insights.rooms" to totals.rooms,
            "studio.insights.joins" to totals.joins,
            "studio.insights.saves" to totals.saves,
            "studio.insights.shares" to totals.shares,
            "studio.insights.ratings" to totals.ratings,
            "studio.insights.impressions" to totals.impressions,
            "studio.insights.errors" to totals.errors,
        )
    AnalyticsSection(tr("studio.insights.habits")) {
        rows.forEach { (key, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(tr(key), style = OnvoTheme.type.callout, color = colors.text)
                Text(
                    OnvoFormat.compact(value),
                    style = OnvoTheme.type.callout.tabular(),
                    color = if (key.endsWith("errors") && value > 0) colors.danger else colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun AnalyticsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md)) {
        SectionHeader(title)
        Card(Modifier.fillMaxWidth(), padding = OnvoSpacing.lg) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun AnalyticsSkeleton() {
    Column(Modifier.skeleton(), verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md)) {
        repeat(2) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                SkeletonBox(Modifier.weight(1f).height(92.dp), radius = OnvoRadius.xl)
                SkeletonBox(Modifier.weight(1f).height(92.dp), radius = OnvoRadius.xl)
            }
        }
        SkeletonBox(Modifier.fillMaxWidth().height(230.dp), radius = OnvoRadius.card)
    }
}

@Composable
private fun sourceLabel(source: String): String =
    tr(
        when (source) {
            "store" -> "studio.section.store"
            "story" -> "studio.insights.from.story"
            "dm" -> "studio.insights.from.dm"
            "room" -> "studio.insights.from.room"
            "timeline" -> "studio.insights.from.timeline"
            "profile" -> "studio.insights.from.profile"
            "link" -> "studio.insights.from.link"
            "external" -> "studio.insights.from.external"
            else -> "studio.insights.from.direct"
        },
    )

private fun formatPercent(share: Double): String = "${(share * 100.0).roundToInt()}%"

private fun formatDuration(seconds: Int): String =
    when {
        seconds >= 3600 -> "${seconds / 3600}h"
        seconds >= 60 -> "${seconds / 60}m"
        else -> "${seconds}s"
    }
