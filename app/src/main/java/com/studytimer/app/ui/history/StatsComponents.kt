// Modified for TickNest by cybai6767. See NOTICE for upstream attribution.
package com.studytimer.app.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studytimer.app.R
import com.studytimer.app.domain.learning.WeeklyGoalProgress
import com.studytimer.app.domain.stats.ChartGranularity
import com.studytimer.app.domain.stats.ChartVisualStyle
import com.studytimer.app.domain.stats.StatsPeriodMode
import com.studytimer.app.domain.stats.StatsRange
import com.studytimer.app.domain.stats.StudyStatisticsCalculator
import com.studytimer.app.domain.stats.StudyStatisticsSnapshot
import com.studytimer.app.domain.stats.SubjectBreakdownItem
import com.studytimer.app.domain.stats.TimeBucket
import com.studytimer.app.i18n.localized
import com.studytimer.app.ui.theme.StudyColors
import kotlin.math.roundToInt

@Composable
fun StatsRangeSelector(
    selectedRange: StatsRange,
    periodMode: StatsPeriodMode = StatsPeriodMode.CALENDAR,
    onSelectRange: (StatsRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(StatsRange.entries, key = { it.name }) { range ->
            FilterChip(
                selected = range == selectedRange,
                onClick = { onSelectRange(range) },
                label = { Text(range.labelFor(periodMode), maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = StudyColors.FocusAccentDim,
                    selectedLabelColor = StudyColors.TextPrimary,
                    containerColor = StudyColors.Surface,
                    labelColor = StudyColors.TextSecondary,
                ),
            )
        }
    }
}

@Composable
fun StatsSummarySection(
    stats: StudyStatisticsSnapshot,
    weeklyGoalProgress: WeeklyGoalProgress,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Clean total card with exact range date window so Mon–Sun rollover is immediately legible
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudyColors.Surface,
            border = BorderStroke(1.dp, StudyColors.BorderSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stats.rangeLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = StudyColors.TextSecondary,
                    )
                    Text(
                        text = stats.rangeDateLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = if (stats.totalDurationMs == 0L) stringResource(R.string.ui_zero_minutes) else formatReadableDuration(stats.totalDurationMs),
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 32.sp),
                    color = StudyColors.FocusAccent,
                )
            }
        }

        // Plain KPIs: saved Sessions count & Average duration
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MetricTile(
                label = stringResource(R.string.ui_sessions),
                value = stats.savedSessionCount.toString(),
                subtitle = null,
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                label = stringResource(R.string.ui_average),
                value = if (stats.savedSessionCount > 0) {
                    formatReadableDuration(stats.averageSessionDurationMs)
                } else {
                    "—"
                },
                subtitle = null,
                modifier = Modifier.weight(1f),
            )
        }

        // Only display weekly goal progress once WeeklyGoalProgressCalculator returns Computed.
        if (weeklyGoalProgress is WeeklyGoalProgress.Computed) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudyColors.Surface,
                border = BorderStroke(1.dp, StudyColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.ui_weekly_goal),
                            style = MaterialTheme.typography.labelLarge,
                            color = StudyColors.TextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.ui_weekly_progress, weeklyGoalProgress.actualWeeklyMinutes, weeklyGoalProgress.targetWeeklyMinutes, weeklyGoalProgress.percentComplete),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (weeklyGoalProgress.isGoalMet) StudyColors.BreakAccent else StudyColors.FocusAccent,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (weeklyGoalProgress.percentComplete / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (weeklyGoalProgress.isGoalMet) StudyColors.BreakAccent else StudyColors.FocusAccent,
                        trackColor = StudyColors.SurfaceElevated,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = StudyColors.TextSecondary)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = StudyColors.TextPrimary)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StatsChartCard(
    stats: StudyStatisticsSnapshot,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    var monthGranularity by rememberSaveable { mutableStateOf(ChartGranularity.DAILY) }
    var allTimeGranularity by rememberSaveable { mutableStateOf(ChartGranularity.WEEKLY) }
    var visualStyle by rememberSaveable { mutableStateOf(ChartVisualStyle.BARS) }

    val effectiveGranularity = when (stats.range) {
        StatsRange.TODAY -> ChartGranularity.DAILY
        StatsRange.THIS_WEEK -> ChartGranularity.DAILY
        StatsRange.THIS_MONTH -> monthGranularity
        StatsRange.ALL_TIME -> allTimeGranularity
    }

    val series = remember(stats, effectiveGranularity, visualStyle) {
        StudyStatisticsCalculator.resolveChartSeries(
            stats = stats,
            granularity = effectiveGranularity,
            visualStyle = visualStyle,
        )
    }
    val buckets = series.buckets
    val caption = series.caption

    val maxDurationMs = remember(buckets) {
        buckets.maxOfOrNull { it.totalDurationMs } ?: 0L
    }
    val hasAnyStudyTime = maxDurationMs > 0L
    val bucketSetKey = remember(stats.range, stats.periodMode, effectiveGranularity, visualStyle, buckets) {
        listOf(
            stats.range.name,
            stats.periodMode.name,
            effectiveGranularity.name,
            visualStyle.name,
            buckets.map { it.bucketKey },
        )
    }
    val defaultSelectedIndex = remember(bucketSetKey, hasAnyStudyTime) {
        StudyStatisticsCalculator.defaultHighlightedBucketIndex(buckets)
    }
    var selectedIndex by remember(bucketSetKey, hasAnyStudyTime) {
        mutableStateOf(defaultSelectedIndex)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ui_study_activity),
                        style = MaterialTheme.typography.titleMedium,
                        color = StudyColors.TextPrimary,
                    )
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChartVisualStyle.entries.forEach { style ->
                        val selected = visualStyle == style
                        FilterChip(
                            selected = selected,
                            onClick = { visualStyle = style },
                            label = { Text(style.label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudyColors.FocusAccentDim,
                                selectedLabelColor = StudyColors.TextPrimary,
                                containerColor = StudyColors.Canvas,
                                labelColor = StudyColors.TextSecondary,
                            ),
                        )
                    }
                }
            }

            // Range-scoped granularity controls:
            // - Today: always Hourly (no toggle)
            // - This week: always Daily Mon–Sun (no toggle, no prev-week spill)
            // - This month: Daily vs Weekly in Bars mode
            // - All time: Weekly vs Monthly in both Bars and Line views
            val granularityOptions = when {
                stats.range == StatsRange.THIS_MONTH && visualStyle == ChartVisualStyle.BARS ->
                    listOf(ChartGranularity.DAILY, ChartGranularity.WEEKLY)
                stats.range == StatsRange.ALL_TIME ->
                    listOf(ChartGranularity.WEEKLY, ChartGranularity.MONTHLY)
                else -> emptyList()
            }
            if (granularityOptions.isNotEmpty()) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    granularityOptions.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = effectiveGranularity == item,
                            onClick = {
                                if (stats.range == StatsRange.THIS_MONTH) {
                                    monthGranularity = item
                                } else if (stats.range == StatsRange.ALL_TIME) {
                                    allTimeGranularity = item
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = granularityOptions.size,
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = StudyColors.SurfaceElevated,
                                activeContentColor = StudyColors.TextPrimary,
                                inactiveContainerColor = StudyColors.Canvas,
                                inactiveContentColor = StudyColors.TextSecondary,
                                activeBorderColor = StudyColors.BorderSubtle,
                                inactiveBorderColor = StudyColors.BorderSubtle,
                            ),
                        ) {
                            Text(item.label)
                        }
                    }
                }
            }

            if (!hasAnyStudyTime || buckets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.ui_no_study_time_recorded_for, stats.rangeDateLabel),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudyColors.TextMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                // Selected bucket detail strip (accessible numeric readout)
                val highlighted = selectedIndex?.let { idx -> buckets.getOrNull(idx) }
                if (highlighted != null) {
                    val valueText = if (highlighted.totalDurationMs == 0L) {
                        stringResource(R.string.ui_zero_minutes)
                    } else {
                        formatReadableDuration(highlighted.totalDurationMs)
                    }
                    val sessionCount = highlighted.sessionCount
                    val sessionText = if (sessionCount == 1) stringResource(R.string.ui_1_session) else stringResource(R.string.ui_sessions_2, sessionCount)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = StudyColors.SurfaceElevated,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "${highlighted.detailLabel} · $valueText · $sessionText",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudyColors.TextPrimary,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .clearAndSetSemantics {
                                    contentDescription = resources.getString(R.string.ui_chart_summary, highlighted.accessibleLabel, valueText, sessionText)
                                },
                        )
                    }
                }

                if (series.isLineChart) {
                    ActivityLineChart(
                        buckets = buckets,
                        maxDurationMs = maxDurationMs,
                        selectedIndex = selectedIndex,
                        defaultSelectedIndex = defaultSelectedIndex,
                        bucketSetKey = bucketSetKey,
                        onSelectIndex = { selectedIndex = it },
                    )
                } else if (buckets.size <= 7) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        buckets.forEachIndexed { index, bucket ->
                            ChartBarColumn(
                                bucket = bucket,
                                maxDurationMs = maxDurationMs,
                                selected = selectedIndex == index,
                                onSelect = { selectedIndex = index },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                } else {
                    val initialAnchor = remember(bucketSetKey, hasAnyStudyTime) {
                        StudyStatisticsCalculator.initialScrollAnchorIndex(
                            selectedIndex = defaultSelectedIndex,
                            bucketCount = buckets.size,
                        )
                    }
                    val listState = rememberLazyListState(
                        initialFirstVisibleItemIndex = initialAnchor,
                    )
                    LaunchedEffect(bucketSetKey) {
                        listState.scrollToItem(initialAnchor)
                    }
                    LazyRow(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(156.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        itemsIndexed(buckets, key = { _, b -> b.bucketKey }) { index, bucket ->
                            ChartBarColumn(
                                bucket = bucket,
                                maxDurationMs = maxDurationMs,
                                selected = selectedIndex == index,
                                onSelect = { selectedIndex = index },
                                modifier = Modifier.width(44.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityLineChart(
    buckets: List<TimeBucket>,
    maxDurationMs: Long,
    selectedIndex: Int?,
    defaultSelectedIndex: Int?,
    bucketSetKey: Any,
    onSelectIndex: (Int) -> Unit,
) {
    val accent = StudyColors.FocusAccent
    val accentSoft = StudyColors.FocusAccent.copy(alpha = 0.20f)
    val mutedDot = StudyColors.SurfaceElevated
    val baselineColor = StudyColors.BorderSubtle
    val dotCenter = StudyColors.Surface

    if (buckets.size <= 7) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            buckets.forEachIndexed { index, bucket ->
                val prevFraction = buckets.getOrNull(index - 1)?.let {
                    if (maxDurationMs > 0L) (it.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) else 0f
                }
                val nextFraction = buckets.getOrNull(index + 1)?.let {
                    if (maxDurationMs > 0L) (it.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) else 0f
                }
                LinePointColumn(
                    bucket = bucket,
                    fraction = if (maxDurationMs > 0L) (bucket.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                    prevFraction = prevFraction,
                    nextFraction = nextFraction,
                    selected = selectedIndex == index,
                    accent = accent,
                    accentSoft = accentSoft,
                    mutedDot = mutedDot,
                    baselineColor = baselineColor,
                    dotCenter = dotCenter,
                    onSelect = { onSelectIndex(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    } else {
        val initialAnchor = remember(bucketSetKey) {
            StudyStatisticsCalculator.initialScrollAnchorIndex(
                selectedIndex = defaultSelectedIndex,
                bucketCount = buckets.size,
            )
        }
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialAnchor)
        LaunchedEffect(bucketSetKey) {
            listState.scrollToItem(initialAnchor)
        }
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            itemsIndexed(buckets, key = { _, b -> "line_${b.bucketKey}" }) { index, bucket ->
                val prevFraction = buckets.getOrNull(index - 1)?.let {
                    if (maxDurationMs > 0L) (it.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) else 0f
                }
                val nextFraction = buckets.getOrNull(index + 1)?.let {
                    if (maxDurationMs > 0L) (it.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) else 0f
                }
                LinePointColumn(
                    bucket = bucket,
                    fraction = if (maxDurationMs > 0L) (bucket.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                    prevFraction = prevFraction,
                    nextFraction = nextFraction,
                    selected = selectedIndex == index,
                    accent = accent,
                    accentSoft = accentSoft,
                    mutedDot = mutedDot,
                    baselineColor = baselineColor,
                    dotCenter = dotCenter,
                    onSelect = { onSelectIndex(index) },
                    modifier = Modifier.width(44.dp),
                )
            }
        }
    }
}

@Composable
private fun LinePointColumn(
    bucket: TimeBucket,
    fraction: Float,
    prevFraction: Float?,
    nextFraction: Float?,
    selected: Boolean,
    accent: Color,
    accentSoft: Color,
    mutedDot: Color,
    baselineColor: Color,
    dotCenter: Color,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val valueLabel = if (bucket.totalDurationMs == 0L) "" else formatCompactBarValue(bucket.totalDurationMs)
    val a11yValue = if (bucket.totalDurationMs == 0L) stringResource(R.string.ui_0_minutes) else formatReadableDuration(bucket.totalDurationMs)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onSelect)
            .semantics(mergeDescendants = true) {
                contentDescription = resources.getString(R.string.ui_bucket_summary, bucket.accessibleLabel, a11yValue, bucket.sessionCount)
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp),
            color = if (selected) StudyColors.TextPrimary else StudyColors.TextMuted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.height(16.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val topPad = 10.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baseY = size.height - bottomPad
                val midX = size.width / 2f

                fun yFor(f: Float): Float = baseY - (f.coerceIn(0f, 1f) * usableHeight)

                val currY = yFor(fraction)

                // Subtle horizontal baseline
                drawLine(
                    color = baselineColor,
                    start = Offset(0f, baseY),
                    end = Offset(size.width, baseY),
                    strokeWidth = 1.dp.toPx(),
                )

                val strokeWidth = 2.5.dp.toPx()
                if (prevFraction != null) {
                    val leftEdgeY = (yFor(prevFraction) + currY) / 2f
                    val fillPath = Path().apply {
                        moveTo(0f, baseY)
                        lineTo(0f, leftEdgeY)
                        lineTo(midX, currY)
                        lineTo(midX, baseY)
                        close()
                    }
                    drawPath(fillPath, color = accentSoft)
                    drawLine(
                        color = accent,
                        start = Offset(0f, leftEdgeY),
                        end = Offset(midX, currY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                    )
                }
                if (nextFraction != null) {
                    val rightEdgeY = (currY + yFor(nextFraction)) / 2f
                    val fillPath = Path().apply {
                        moveTo(midX, baseY)
                        lineTo(midX, currY)
                        lineTo(size.width, rightEdgeY)
                        lineTo(size.width, baseY)
                        close()
                    }
                    drawPath(fillPath, color = accentSoft)
                    drawLine(
                        color = accent,
                        start = Offset(midX, currY),
                        end = Offset(size.width, rightEdgeY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                    )
                }

                // Point dot (highlighted ring when selected)
                val center = Offset(midX, currY)
                if (selected) {
                    drawCircle(
                        color = accent.copy(alpha = 0.28f),
                        radius = 8.5.dp.toPx(),
                        center = center,
                    )
                }
                val dotRadius = if (selected) 5.dp.toPx() else if (bucket.totalDurationMs > 0L) 4.dp.toPx() else 3.dp.toPx()
                val dotFill = when {
                    selected -> accent
                    bucket.totalDurationMs > 0L -> accent
                    else -> mutedDot
                }
                drawCircle(
                    color = dotFill,
                    radius = dotRadius,
                    center = center,
                )
                if (bucket.totalDurationMs == 0L && !selected) {
                    drawCircle(
                        color = baselineColor,
                        radius = dotRadius,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                } else if (selected) {
                    drawCircle(
                        color = dotCenter,
                        radius = 2.dp.toPx(),
                        center = center,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = bucket.shortLabel,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (selected || bucket.isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected || bucket.isCurrent) StudyColors.TextPrimary else StudyColors.TextSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ChartBarColumn(
    bucket: TimeBucket,
    maxDurationMs: Long,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val fraction = if (maxDurationMs > 0L) {
        (bucket.totalDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val valueLabel = if (bucket.totalDurationMs == 0L) "" else formatCompactBarValue(bucket.totalDurationMs)
    val a11yValue = if (bucket.totalDurationMs == 0L) stringResource(R.string.ui_0_minutes) else formatReadableDuration(bucket.totalDurationMs)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onSelect)
            .semantics(mergeDescendants = true) {
                contentDescription = resources.getString(R.string.ui_bucket_summary, bucket.accessibleLabel, a11yValue, bucket.sessionCount)
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.sp),
            color = if (selected) StudyColors.TextPrimary else StudyColors.TextMuted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.height(16.dp),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val barHeightDp = if (bucket.totalDurationMs == 0L) {
                4.dp
            } else {
                (fraction * 92f).dp.coerceAtLeast(8.dp)
            }
            val barColor = when {
                bucket.totalDurationMs == 0L -> StudyColors.SurfaceElevated
                selected -> StudyColors.FocusAccent
                bucket.isCurrent -> StudyColors.FocusAccent.copy(alpha = 0.8f)
                else -> StudyColors.FocusAccent.copy(alpha = 0.55f)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(barHeightDp)
                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                    .background(barColor)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = bucket.shortLabel,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 11.sp,
                fontWeight = if (selected || bucket.isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected || bucket.isCurrent) StudyColors.TextPrimary else StudyColors.TextSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun SubjectBreakdownCard(
    items: List<SubjectBreakdownItem>,
    rangeLabel: String,
    dailyAverageMs: Long?,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    var chart by rememberSaveable { mutableIntStateOf(0) }
    val hasTime = items.any { it.totalDurationMs > 0L }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = StudyColors.Surface,
        border = BorderStroke(1.dp, StudyColors.BorderSubtle),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.ui_subject_breakdown),
                style = MaterialTheme.typography.titleMedium,
                color = StudyColors.TextPrimary,
            )

            if (hasTime) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val charts = listOf(R.string.ui_subject_pie, R.string.ui_subject_donut, R.string.ui_subject_bars)
                    charts.forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = chart == index,
                            onClick = { chart = index },
                            icon = {},
                            shape = SegmentedButtonDefaults.itemShape(index, charts.size),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = StudyColors.FocusAccentDim,
                                activeContentColor = StudyColors.TextPrimary,
                                inactiveContainerColor = StudyColors.Canvas,
                                inactiveContentColor = StudyColors.TextSecondary,
                                activeBorderColor = StudyColors.BorderSubtle,
                                inactiveBorderColor = StudyColors.BorderSubtle,
                            ),
                        ) { Text(stringResource(label)) }
                    }
                }
            }

            if (!hasTime) {
                Text(
                    text = stringResource(R.string.ui_no_study_sessions_recorded_for, rangeLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudyColors.TextMuted,
                )
            } else if (chart != 2) {
                SubjectDistributionChart(items, rangeLabel, solid = chart == 0, dailyAverageMs = dailyAverageMs)
            } else {
                items.forEach { item ->
                    val pct = (item.shareFraction * 100f).roundToInt()
                    val durationText = formatReadableDuration(item.totalDurationMs)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                contentDescription = resources.getString(R.string.ui_subject_summary, item.subjectName, durationText, pct, item.sessionCount)
                            },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(item.colorHex))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item.subjectName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = StudyColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$durationText • $pct%",
                                style = MaterialTheme.typography.labelLarge,
                                color = StudyColors.TextSecondary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { item.shareFraction.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = Color(item.colorHex),
                            trackColor = StudyColors.SurfaceElevated,
                        )
                        Text(
                            text = stringResource(R.string.ui_session_count, item.sessionCount),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = StudyColors.TextMuted,
                        )
                    }
                }
            }
        }
    }
}

internal fun formatCompactBarValue(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0L) / 1000L
    if (totalSeconds < 60L) return localized("${totalSeconds}s", "${totalSeconds}秒")
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes == 0L -> localized("${hours}h", "${hours}小时")
        hours > 0L -> localized("${hours}h${minutes}m", "${hours}时${minutes}分")
        else -> localized("${minutes}m", "${minutes}分钟")
    }
}
