package com.studytimer.app.ui.history

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studytimer.app.R
import com.studytimer.app.domain.stats.SubjectBreakdownItem
import com.studytimer.app.ui.theme.StudyColors

@Composable
internal fun SubjectDistributionChart(
    items: List<SubjectBreakdownItem>,
    rangeLabel: String,
    solid: Boolean,
    dailyAverageMs: Long?,
) {
    val model = remember(items) { SubjectDonutModel(items) }
    if (model.slices.isEmpty()) return

    var selection by remember(model, rangeLabel) { mutableStateOf<Int?>(null) }
    fun select(index: Int?) {
        selection = index?.takeUnless { it == selection }
    }

    val otherColor = if (StudyColors.IsDark) Color(0xFFB8A598) else Color(0xFF978477)
    val colors = model.slices.map { it.members.singleOrNull()?.let { item -> Color(item.colorHex) } ?: otherColor }
    val labels = model.slices.map {
        it.members.singleOrNull()?.subjectName ?: stringResource(R.string.ui_donut_others, it.members.size)
    }
    val active = selection?.let { model.slices[it] }
    val reveal = remember(model, rangeLabel) { Animatable(0f) }
    LaunchedEffect(reveal) { reveal.animateTo(1f, tween(320)) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (solid) {
            SubjectPieChart(
                model, colors, labels, selection, dailyAverageMs, ::select,
                modifier = Modifier.graphicsLayer { alpha = reveal.value },
            )
        } else Box(
            modifier = Modifier
                .widthIn(max = 224.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer {
                    alpha = reveal.value
                    scaleX = 0.94f + 0.06f * reveal.value
                    scaleY = scaleX
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(model, rangeLabel) {
                    detectTapGestures { point ->
                        val radius = minOf(size.width, size.height) / 2f
                        if (radius > 0f) {
                            select(model.sliceAt((point.x - size.width / 2f) / radius, (point.y - size.height / 2f) / radius))
                        }
                    }
                },
            ) {
                val diameter = size.minDimension
                val arcSize = diameter * 0.80f
                val inset = (diameter - arcSize) / 2f
                model.slices.forEachIndexed { index, slice ->
                    val highlighted = selection == index
                    val color = colors[index]
                    val sweep = slice.sweepDegrees.toFloat()
                    // Never erase a very short session with a fixed-width separator.
                    val gap = if (model.slices.size == 1) 0f else minOf(1.8f, sweep * 0.15f)
                    drawArc(
                        color = color,
                        alpha = if (selection == null || highlighted) 1f else 0.38f,
                        startAngle = slice.startDegrees.toFloat() - 90f + gap / 2f,
                        sweepAngle = sweep - gap,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(arcSize, arcSize),
                        style = Stroke(diameter * if (highlighted) 0.165f else 0.135f),
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(0.55f).semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = selection?.let { labels[it] } ?: stringResource(R.string.ui_donut_total),
                    style = MaterialTheme.typography.labelMedium,
                    color = StudyColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    text = formatReadableDuration(active?.durationMs ?: model.totalMs),
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = StudyColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    ),
                    autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 22.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (active != null) {
                    Text(model.percentage(active.durationMs), style = MaterialTheme.typography.labelLarge, color = StudyColors.TextSecondary)
                }
            }
        }

        Column(Modifier.fillMaxWidth()) {
            model.slices.forEachIndexed { index, slice ->
                val isSelected = selection == index
                DonutLegendRow(
                    name = labels[index],
                    color = colors[index],
                    durationMs = slice.durationMs,
                    percentage = model.percentage(slice.durationMs),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) StudyColors.FocusAccentDim else Color.Transparent)
                        .clickable { select(index) }
                        .semantics { selected = isSelected }
                        .heightIn(min = 48.dp),
                )
                if (slice.members.size > 1) {
                    slice.members.forEach { item ->
                        DonutLegendRow(
                            name = item.subjectName,
                            color = Color(item.colorHex),
                            durationMs = item.totalDurationMs,
                            percentage = model.percentage(item.totalDurationMs),
                            modifier = Modifier.padding(start = 16.dp).heightIn(min = 36.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DonutLegendRow(
    name: String,
    color: Color,
    durationMs: Long,
    percentage: String,
    modifier: Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(
            text = name,
            modifier = Modifier.weight(1f),
            color = StudyColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatReadableDuration(durationMs),
            color = StudyColors.TextSecondary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = percentage,
            modifier = Modifier.widthIn(min = 54.dp),
            color = StudyColors.TextPrimary,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
        )
    }
}
