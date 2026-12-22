package site.atensystems.m700hub.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import site.atensystems.m700hub.R
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.ui.rate
import site.atensystems.m700hub.ui.theme.*

private val SMALL = DpSize(120.dp, 90.dp)
private val WIDE = DpSize(240.dp, 90.dp)
private val SWITCHES = DpSize(240.dp, 172.dp)
private val TALL = DpSize(240.dp, 208.dp)

/** Server overview. Shows more as it gets bigger: status, then all four meters, then the switches, then services and network. */
class HubWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE, SWITCHES, TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetRepo.load(context)
        val accent = AccentPreset.fromKey(ConnectionStore(context).load().accentKey)
        provideContent {
            val f = rememberFrame(accent.color, accent.onColor)
            val size = LocalSize.current
            WidgetCard(wholeCardOpensApp = size.width < WIDE.width) {
                when {
                    size.width < WIDE.width -> SmallOverview(f)
                    size.height < SWITCHES.height -> WideOverview(f)
                    else -> TallOverview(f, details = size.height >= TALL.height)
                }
            }
        }
    }
}

@Composable
private fun SmallOverview(f: WidgetFrame) {
    val s = f.state
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(R.drawable.ic_widget_dot, s.health.color, 9.dp)
            Spacer(GlanceModifier.width(8.dp))
            Label(s.headline, 14.sp, TextPrimary, bold = true)
        }
        Label(f.caption(LocalContext.current), 11.sp)
        Spacer(GlanceModifier.height(10.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            Meter("CPU", pct(s.cpu), s.cpu, levelColor(s.cpu, 75.0, 90.0), s.online, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(12.dp))
            Meter("Temp", tempLabel(s.tempC), s.tempC, levelColor(s.tempC, 70.0, 85.0), s.online, GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun WideOverview(f: WidgetFrame) {
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Header(f)
        Spacer(GlanceModifier.height(8.dp))
        Meters(f)
    }
}

@Composable
private fun TallOverview(f: WidgetFrame, details: Boolean) {
    val s = f.state
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Header(f)
        Spacer(GlanceModifier.height(8.dp))
        Meters(f)
        if (details && s.online) {
            Spacer(GlanceModifier.height(12.dp))
            Row(GlanceModifier.fillMaxWidth().opensApp()) {
                Label("${s.servicesUp}/${s.servicesTotal} services", modifier = GlanceModifier.defaultWeight())
                Label("↓ ${rate(s.rxBps)}  ↑ ${rate(s.txBps)}")
            }
        }
        Spacer(GlanceModifier.height(12.dp))
        Row(GlanceModifier.fillMaxWidth().height(48.dp)) {
            AlarmButton(f, GlanceModifier.defaultWeight().fillMaxHeight())
            Spacer(GlanceModifier.width(8.dp))
            PiHoleButton(f, GlanceModifier.defaultWeight().fillMaxHeight())
        }
    }
}

@Composable
private fun Meters(f: WidgetFrame) {
    val s = f.state
    Row(GlanceModifier.fillMaxWidth().opensApp()) {
        Meter("CPU", pct(s.cpu), s.cpu, levelColor(s.cpu, 75.0, 90.0), s.online, GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(12.dp))
        Meter("Memory", pct(s.memPct), s.memPct, levelColor(s.memPct, 80.0, 92.0), s.online, GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(12.dp))
        Meter("Temp", tempLabel(s.tempC), s.tempC, levelColor(s.tempC, 70.0, 85.0), s.online, GlanceModifier.defaultWeight())
        Spacer(GlanceModifier.width(12.dp))
        Meter("Storage", pct(s.diskPct), s.diskPct, levelColor(s.diskPct, 80.0, 92.0), s.online, GlanceModifier.defaultWeight())
    }
}

class HubWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HubWidget()
}
