package com.studytimer.app.ui.history

import com.studytimer.app.domain.stats.SubjectBreakdownItem
import java.util.Locale
import kotlin.math.atan2

// Preserve the vertical order on each side so leader lines never swap labels.
internal fun spreadPieLabels(y: List<Float>, right: List<Boolean>, limit: Float, gap: Float): List<Float> {
    val result = y.toMutableList()
    for (side in listOf(false, true)) {
        val indices = y.indices.filter { right[it] == side }.sortedBy { y[it] }
        var lower = -limit
        indices.forEachIndexed { order, index ->
            val upper = limit - gap * (indices.lastIndex - order)
            result[index] = y[index].coerceIn(lower, maxOf(lower, upper))
            lower = result[index] + gap
        }
    }
    return result
}

// Angles are clockwise from twelve o'clock, as are the rows in the legend.
internal data class SubjectSlice(
    val members: List<SubjectBreakdownItem>,
    val durationMs: Long,
    val startDegrees: Double,
    val endDegrees: Double,
) {
    val sweepDegrees get() = endDegrees - startDegrees
}

internal class SubjectDonutModel(items: List<SubjectBreakdownItem>) {
    val totalMs: Long
    val slices: List<SubjectSlice>

    init {
        val active = items.filter { it.totalDurationMs > 0 }.sortedByDescending { it.totalDurationMs }
        totalMs = active.sumOf { it.totalDurationMs }
        // Reserve the last slot for a group only if more than seven subjects are active.
        val maxSlices = 7
        val individualCount = if (active.size > maxSlices) maxSlices - 1 else active.size
        val groups = active.take(individualCount).map { listOf(it) }.toMutableList()
        if (active.size > individualCount) groups.add(active.drop(individualCount))

        // Use cumulative durations, not rounded percentages, so the last arc ends at 360°.
        var elapsed = 0L
        slices = groups.map { members ->
            val duration = members.sumOf { it.totalDurationMs }
            val start = elapsed.toDouble() / totalMs * 360.0
            elapsed += duration
            SubjectSlice(members, duration, start, elapsed.toDouble() / totalMs * 360.0)
        }
    }

    // Offsets are relative to the chart centre, in units of the canvas radius.
    fun sliceAt(x: Float, y: Float, solid: Boolean = false): Int? {
        val distanceSquared = x * x + y * y
        if (distanceSquared > 1f || (!solid && distanceSquared < 0.36f)) return null
        val angle = (Math.toDegrees(atan2(x.toDouble(), -y.toDouble())) + 360.0) % 360.0
        return slices.indexOfFirst { angle < it.endDegrees }.takeIf { it >= 0 }
    }

    fun percentage(durationMs: Long): String {
        if (totalMs == 0L || durationMs <= 0L) return "0%"
        val percent = durationMs.toDouble() / totalMs * 100.0
        return when {
            percent < 0.1 -> "<0.1%"
            percent > 99.9 && durationMs < totalMs -> ">99.9%"
            else -> String.format(Locale.ROOT, "%.1f", percent).removeSuffix(".0") + "%"
        }
    }
}
