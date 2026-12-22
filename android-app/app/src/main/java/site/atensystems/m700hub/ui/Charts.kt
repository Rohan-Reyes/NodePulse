package site.atensystems.m700hub.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.ui.theme.*

private const val CHART_POINTS = 180

/** Time series card with current, min, average and max. Touch or drag to read one value. */
@Composable
internal fun HistoryChartCard(title: String, unit: String, samples: List<Sample>, windowMs: Long, color: Color) {
    val stats = remember(samples) { seriesStats(samples) }
    val gapMs = remember(samples) { gapThresholdMs(samples) }
    var picked by remember(windowMs) { mutableStateOf<Long?>(null) }

    SectionCard(title, trailing = decimal(stats.current, unit)) {
        if (samples.none { it.v != null }) {
            Text("No readings in this period", fontSize = 12.sp, color = TextSecondary)
            return@SectionCard
        }
        val end = samples.last().t
        val start = end - windowMs
        val lines = remember(samples, windowMs) {
            segments(samples, gapMs).map { downsample(it, windowMs / CHART_POINTS) }
        }
        val low = stats.min ?: 0.0
        val high = stats.max ?: 1.0
        val pad = ((high - low) * 0.1).coerceAtLeast(0.5)
        val floor = (low - pad).coerceAtLeast(0.0)
        val ceiling = high + pad

        val reading = picked?.let { t -> nearestSample(samples, t, gapMs.coerceAtMost(windowMs)) }
        Text(
            when {
                picked == null -> "Touch the chart to read a value"
                reading == null -> "${clockTime(picked!!)} • —"
                else -> "${clockTime(reading.t)} • ${decimal(reading.v, unit)}"
            },
            fontSize = 11.sp,
            color = if (picked == null) TextSecondary else color,
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .pointerInput(start, end) {
                    detectTapGestures { picked = timeAt(it.x, size.width, start, end) }
                }
                .pointerInput(start, end) {
                    detectHorizontalDragGestures { change, _ ->
                        picked = timeAt(change.position.x, size.width, start, end)
                        change.consume()
                    }
                },
        ) {
            fun x(t: Long) = ((t - start).toDouble() / windowMs * size.width).toFloat()
            fun y(v: Double) = (size.height - (v - floor) / (ceiling - floor) * size.height).toFloat()

            listOf(0f, 0.5f, 1f).forEach {
                drawLine(BorderSubtle, Offset(0f, size.height * it), Offset(size.width, size.height * it), 1.dp.toPx())
            }
            lines.forEach { line ->
                if (line.size == 1) {
                    drawCircle(color, 1.5.dp.toPx(), Offset(x(line[0].t), y(line[0].v ?: floor)))
                } else {
                    val path = Path()
                    line.forEachIndexed { i, s ->
                        val v = s.v ?: floor
                        if (i == 0) path.moveTo(x(s.t), y(v)) else path.lineTo(x(s.t), y(v))
                    }
                    drawPath(path, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            reading?.v?.let { v ->
                drawLine(TextSecondary, Offset(x(reading.t), 0f), Offset(x(reading.t), size.height), 1.dp.toPx())
                drawCircle(color, 4.dp.toPx(), Offset(x(reading.t), y(v)))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clockTime(start), fontSize = 11.sp, color = TextSecondary)
            Text(clockTime(end), fontSize = 11.sp, color = TextSecondary)
        }
        StatRow(
            "Current" to decimal(stats.current, unit),
            "Min" to decimal(stats.min, unit),
            "Avg" to decimal(stats.avg, unit),
            "Max" to decimal(stats.max, unit),
        )
    }
}

private fun timeAt(x: Float, width: Int, start: Long, end: Long): Long =
    start + ((x / width.coerceAtLeast(1)).coerceIn(0f, 1f).toDouble() * (end - start)).toLong()
