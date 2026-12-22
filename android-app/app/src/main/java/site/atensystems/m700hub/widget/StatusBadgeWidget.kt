package site.atensystems.m700hub.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import site.atensystems.m700hub.R
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.ui.theme.*

/** One-row status pill. */
class StatusBadgeWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetRepo.load(context)
        val accent = AccentPreset.fromKey(ConnectionStore(context).load().accentKey)
        provideContent {
            val f = rememberFrame(accent.color, accent.onColor)
            WidgetCard(padding = 10.dp, wholeCardOpensApp = true) { Badge(f) }
        }
    }
}

@Composable
private fun Badge(f: WidgetFrame) {
    Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Icon(R.drawable.ic_widget_dot, f.state.health.color, 10.dp)
        Spacer(GlanceModifier.width(8.dp))
        Column(GlanceModifier.defaultWeight()) {
            Label(f.state.headline, 13.sp, TextPrimary, bold = true)
            Label(f.caption(LocalContext.current), 11.sp)
        }
        if (f.state.online) Label(tempLabel(f.state.tempC), 14.sp, TextPrimary, bold = true)
    }
}

class StatusBadgeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StatusBadgeWidget()
}
