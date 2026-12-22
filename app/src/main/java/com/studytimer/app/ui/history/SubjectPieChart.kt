package com.studytimer.app.ui.history

import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.studytimer.app.i18n.localized
import com.studytimer.app.ui.theme.StudyColors
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val RADIUS_FRACTION = 0.28f

@Composable
internal fun SubjectPieChart(
    model: SubjectDonutModel,
    colors: List<Color>,
    labels: List<String>,
    selection: Int?,
    dailyAverageMs: Long?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = StudyColors.TextPrimary
    val paint = remember { TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }
    val times = model.slices.map { formatCompactBarValue(it.durationMs) }
    val vectors = remember(model) {
        model.slices.map {
            val angle = Math.toRadians((it.startDegrees + it.endDegrees) / 2.0)
            Offset(sin(angle).toFloat(), -cos(angle).toFloat())
        }
    }
    Canvas(
        modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(1.6f)
            .pointerInput(model, onSelect) {
                detectTapGestures { point ->
                    val radius = size.width * RADIUS_FRACTION
                    if (radius > 0f) {
                        onSelect(model.sliceAt(
                            (point.x - size.width / 2f) / radius,
                            (point.y - size.height / 2f) / radius,
                            solid = true,
                        ))
                    }
                }
            },
    ) {
        val radius = size.width * RADIUS_FRACTION
        val diameter = Size(radius * 2, radius * 2)
        val fills = colors.mapIndexed { i, color ->
            lerp(color, Color.White, if (selection == null || selection == i) 0.24f else 0.68f)
        }
        model.slices.forEachIndexed { i, slice ->
            drawArc(
                color = fills[i],
                startAngle = slice.startDegrees.toFloat() - 90f,
                sweepAngle = slice.sweepDegrees.toFloat(),
                useCenter = true,
                topLeft = center - Offset(radius, radius),
                size = diameter,
            )
        }

        val textSize = minOf(12.sp.toPx(), size.width * 0.041f)
        val labelWidth = size.width * 0.185f
        val gap = size.width * 0.01f
        val ys = spreadPieLabels(vectors.map { it.y * radius }, vectors.map { it.x >= 0f },
            center.y - textSize, textSize * 1.5f)
        model.slices.forEachIndexed { i, slice ->
            val direction = vectors[i]
            val sign = if (direction.x >= 0f) 1f else -1f
            val start = center + direction * (radius * 0.90f)
            val end = Offset(center.x + sign * (center.x - labelWidth - gap), center.y + ys[i])
            val bend = Offset(center.x + direction.x * (radius * 1.03f), end.y)
            val line = ink.copy(alpha = 0.65f)
            drawLine(line, start, bend, 1.dp.toPx())
            drawLine(line, bend, end, 1.dp.toPx())

            drawIntoCanvas { canvas ->
                fun caption(text: String, position: Offset, color: Color) {
                    paint.color = color.toArgb()
                    canvas.nativeCanvas.drawText(text, position.x,
                        position.y - (paint.ascent() + paint.descent()) / 2f, paint)
                }
                paint.textSize = textSize
                paint.isFakeBoldText = selection == i
                paint.textSize *= minOf(1f, labelWidth / paint.measureText(times[i]))
                caption(times[i], Offset(end.x + sign * (gap + labelWidth / 2), end.y), ink)

                // Inscribe each caption within its own sector. Tiny slices keep
                // their external time and the fully labelled, tappable row below.
                paint.textSize = textSize
                val single = model.slices.size == 1
                val halfAngle = Math.toRadians(minOf(180.0, slice.sweepDegrees) / 2)
                // The largest inscribed circle touches both rays and the outer arc.
                // Narrow slices place their text closer to the rim.
                val distance = if (single) 0f else radius / (1f + sin(halfAngle).toFloat())
                val clearance = radius - distance - 1.dp.toPx()
                val halfHeight = textSize * 0.6f
                val width = 2f * sqrt((clearance * clearance - halfHeight * halfHeight).coerceAtLeast(0f))
                if (width >= textSize * 1.35f) {
                    paint.textSize *= (width / paint.measureText(labels[i])).coerceIn(0.85f, 1f)
                    val label = TextUtils.ellipsize(labels[i], paint, width, TextUtils.TruncateAt.END)
                    caption(label.toString(), center + direction * distance,
                        if (fills[i].luminance() > 0.18f) Color.Black else Color.White)
                }
            }
        }
    }
    val total = localized("Total", "合计") + " " + formatReadableDuration(model.totalMs)
    val average = dailyAverageMs?.let { "    " + localized("Daily avg", "日均") + " " + formatReadableDuration(it) }
    Text(total + average.orEmpty(), color = ink, style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center)
}
