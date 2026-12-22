package site.atensystems.m700hub.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import site.atensystems.m700hub.MainActivity
import site.atensystems.m700hub.R
import site.atensystems.m700hub.ui.theme.Amber
import site.atensystems.m700hub.ui.theme.BorderSubtle
import site.atensystems.m700hub.ui.theme.Coral
import site.atensystems.m700hub.ui.theme.Emerald
import site.atensystems.m700hub.ui.theme.TextPrimary
import site.atensystems.m700hub.ui.theme.TextSecondary
import java.util.Date

/** Everything a widget needs for one frame. */
internal data class WidgetFrame(
    val state: WidgetState,
    val busy: Boolean,
    val message: String?,
    val accent: Color,
    val onAccent: Color,
)

@Composable
internal fun rememberFrame(accent: Color, onAccent: Color): WidgetFrame {
    val context = LocalContext.current
    val state by WidgetRepo.state.collectAsState()
    val busy by WidgetRepo.busy.collectAsState()
    val message by WidgetRepo.message.collectAsState()
    LaunchedEffect(Unit) { WidgetRepo.refreshInBackground(context, onlyIfStale = true) }
    return WidgetFrame(state, busy, message, accent, onAccent)
}

internal val Health.color: Color
    get() = when (this) {
        Health.OK -> Emerald
        Health.WARN -> Amber
        Health.DOWN -> Coral
        Health.UNKNOWN -> TextSecondary
    }

/** Where the reading came from and when, e.g. "LAN · 4:43 PM". */
internal fun WidgetFrame.caption(context: Context): String {
    fun time(ms: Long) = DateFormat.getTimeFormat(context).format(Date(ms))
    return when {
        message != null -> message
        busy -> "Updating…"
        state.checkedAt == 0L -> "Tap to open"
        state.online -> "${state.route} · ${time(state.readAt)}"
        state.readAt > 0L -> "Last seen ${time(state.readAt)}"
        else -> "Tap to set up"
    }
}

internal fun pct(v: Double?): String = if (v == null) "—" else "%.0f%%".format(v)

internal fun tempLabel(v: Double?): String = if (v == null) "—" else "%.0f°C".format(v)

/** Green until [warn], amber until [bad], then red. */
internal fun levelColor(v: Double?, warn: Double, bad: Double): Color = when {
    v == null -> TextSecondary
    v >= bad -> Coral
    v >= warn -> Amber
    else -> Emerald
}

@Composable
internal fun Label(text: String, size: TextUnit = 12.sp, color: Color = TextSecondary, bold: Boolean = false, modifier: GlanceModifier = GlanceModifier) {
    Text(
        text = text,
        maxLines = 1,
        style = TextStyle(
            color = ColorProvider(color),
            fontSize = size,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        ),
        modifier = modifier,
    )
}

@Composable
internal fun Icon(@DrawableRes res: Int, tint: Color, size: Dp = 18.dp, description: String? = null) {
    Image(
        provider = ImageProvider(res),
        contentDescription = description,
        colorFilter = ColorFilter.tint(ColorProvider(tint)),
        modifier = GlanceModifier.size(size),
    )
}

internal fun GlanceModifier.opensApp(): GlanceModifier = clickable(actionStartActivity<MainActivity>())

/**
 * Dark rounded card. Only a card without buttons may be tappable as a whole: the HyperOS launcher
 * ran a nested button's action when the card around it was tapped. Others use [opensApp] on their text.
 */
@Composable
internal fun WidgetCard(padding: Dp = 14.dp, wholeCardOpensApp: Boolean = false, content: @Composable () -> Unit) {
    val base = GlanceModifier.fillMaxSize().background(ImageProvider(R.drawable.widget_bg))
    Box(
        modifier = (if (wholeCardOpensApp) base.opensApp() else base).padding(padding),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Status dot, headline, caption and the refresh button. */
@Composable
internal fun Header(f: WidgetFrame, headlineSize: TextUnit = 16.sp) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(GlanceModifier.defaultWeight().opensApp(), verticalAlignment = Alignment.CenterVertically) {
            Icon(R.drawable.ic_widget_dot, f.state.health.color, 10.dp)
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Label(f.state.headline, headlineSize, TextPrimary, bold = true)
                Label(f.caption(LocalContext.current))
            }
        }
        RefreshButton(f)
    }
}

@Composable
internal fun RefreshButton(f: WidgetFrame) {
    Box(
        modifier = GlanceModifier.size(40.dp).clickable(actionRunCallback<RefreshAction>()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(R.drawable.ic_widget_refresh, if (f.busy) BorderSubtle else f.accent, 20.dp, "Refresh")
    }
}

/** Label, value and a level bar. Readings from before an outage are dimmed. */
@Composable
internal fun Meter(label: String, value: String, level: Double?, color: Color, live: Boolean, modifier: GlanceModifier) {
    Column(modifier) {
        Label(label, 11.sp)
        Label(value, 18.sp, if (live) TextPrimary else TextSecondary, bold = true)
        Spacer(GlanceModifier.height(5.dp))
        LinearProgressIndicator(
            progress = ((level ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat(),
            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
            color = ColorProvider(if (live) color else TextSecondary),
            backgroundColor = ColorProvider(BorderSubtle),
        )
    }
}

/** A switch-like button: filled with the accent when on, outlined when off, plain when unavailable. */
@Composable
internal fun ToggleButton(
    f: WidgetFrame,
    @DrawableRes icon: Int,
    title: String,
    status: String,
    on: Boolean?,
    action: Action,
    modifier: GlanceModifier,
) {
    val enabled = on != null && f.state.canControl && !f.busy
    val filled = on == true && f.state.canControl
    val main = if (filled) f.onAccent else if (enabled) TextPrimary else TextSecondary
    Row(
        modifier = modifier
            .background(
                ImageProvider(if (filled) R.drawable.widget_button_on else R.drawable.widget_button_off),
                colorFilter = if (filled) ColorFilter.tint(ColorProvider(f.accent)) else null,
            )
            .clickable(if (enabled) action else actionRunCallback<RefreshAction>())
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, main, 18.dp)
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            Label(title, 13.sp, main, bold = true)
            Label(status, 11.sp, if (filled) f.onAccent else TextSecondary)
        }
    }
}

@Composable
internal fun AlarmButton(f: WidgetFrame, modifier: GlanceModifier) {
    val on = f.state.alarmOn
    ToggleButton(
        f, R.drawable.ic_widget_bell, "Alarm",
        status = when {
            !f.state.online || on == null -> "Unavailable"
            f.state.readOnly -> "View only"
            on && f.state.quiet -> "On · quiet hours"
            on -> "On"
            else -> "Off"
        },
        on = on,
        action = actionRunCallback<SetAlarmAction>(actionParametersOf(TargetKey to (on != true))),
        modifier = modifier,
    )
}

@Composable
internal fun PiHoleButton(f: WidgetFrame, modifier: GlanceModifier) {
    val on = f.state.piholeOn
    ToggleButton(
        f, R.drawable.ic_widget_shield, "Pi-hole",
        status = when {
            !f.state.online || on == null -> "Unavailable"
            f.state.readOnly -> "View only"
            on -> "Tap: pause 5 min"
            else -> "Paused · resume"
        },
        on = on,
        action = actionRunCallback<SetPiHoleAction>(actionParametersOf(TargetKey to (on != true))),
        modifier = modifier,
    )
}

/** The state the button promised when it was drawn, so a double tap cannot flip it back. */
internal val TargetKey = ActionParameters.Key<Boolean>("target")

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) =
        WidgetRepo.refresh(context)
}

class SetAlarmAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val target = parameters[TargetKey] ?: return
        WidgetRepo.control(context) { it.toggleLanAlarm(target) }
    }
}

class SetPiHoleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val target = parameters[TargetKey] ?: return
        WidgetRepo.control(context) { it.setPiHoleBlocking(blocking = target, timer = if (target) null else 300) }
    }
}
