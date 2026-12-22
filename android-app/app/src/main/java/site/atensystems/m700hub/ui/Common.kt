package site.atensystems.m700hub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import site.atensystems.m700hub.data.formatBytes
import site.atensystems.m700hub.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Runs [block] now and every [intervalMs], only while the screen is in the foreground. */
@Composable
internal fun PollWhileVisible(vararg keys: Any?, intervalMs: Long, block: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val latest by rememberUpdatedState(block)
    LaunchedEffect(owner, *keys) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                latest()
                delay(intervalMs)
            }
        }
    }
}

/** Like runCatching, but lets coroutine cancellation through. */
internal suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

internal fun bytesOrDash(bytes: Long?): String = if (bytes == null) "—" else formatBytes(bytes)

internal fun rate(bps: Double?): String = if (bps == null) "—" else "${formatBytes(bps.toLong())}/s"

internal fun count(n: Long?): String = if (n == null) "—" else "%,d".format(n)

internal fun decimal(v: Double?, unit: String = "", digits: Int = 1): String =
    if (v == null) "—" else "%.${digits}f".format(v) + unit

internal fun clockTime(ms: Long, pattern: String = "HH:mm"): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ms))

@Composable
internal fun SectionCard(
    title: String? = null,
    trailing: String? = null,
    border: Color = BorderSubtle,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(shape = RoundedCornerShape(20.dp), color = SurfaceDark, border = BorderStroke(1.dp, border), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                    if (trailing != null) Text(trailing, fontSize = 11.sp, color = TextSecondary)
                }
            }
            content()
        }
    }
}

@Composable
internal fun InfoRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.width(104.dp))
        Text(value.ifBlank { "—" }, fontSize = 12.sp, color = valueColor, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

/** Small labelled figures laid out in equal columns. */
@Composable
internal fun StatRow(vararg stats: Pair<String, String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        stats.forEach { (label, value) ->
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun UsageBar(fraction: Float, color: Color) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        color = color,
        trackColor = SurfaceElevated,
        drawStopIndicator = {},
        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
    )
}

@Composable
internal fun StatusDot(color: Color, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

/** Line without axes for recent readings. Nulls leave a gap. */
@Composable
internal fun Sparkline(values: List<Double?>, color: Color, modifier: Modifier = Modifier, maxValue: Double? = null) {
    Canvas(modifier) {
        val top = maxValue ?: values.filterNotNull().maxOrNull() ?: return@Canvas
        val scale = if (top <= 0.0) 1.0 else top
        if (values.size < 2) return@Canvas
        val stepX = size.width / (values.size - 1)
        val stroke = 1.5.dp.toPx()
        val path = Path()
        var drawing = false
        values.forEachIndexed { i, v ->
            if (v == null) {
                drawing = false
            } else {
                val y = size.height - stroke - ((v / scale).coerceIn(0.0, 1.0) * (size.height - 2 * stroke)).toFloat()
                val point = Offset(i * stepX, y)
                if (drawing) path.lineTo(point.x, point.y) else path.moveTo(point.x, point.y)
                drawing = true
            }
        }
        drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
internal fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option), fontSize = 12.sp) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
            ) { Text(label(option), fontSize = 12.sp, maxLines = 1) }
        }
    }
}

@Composable
internal fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, fontSize = 13.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth(),
    )
}
