package site.atensystems.m700hub.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.ui.theme.*

/** Alarm and Pi-hole switches. */
class QuickControlsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetRepo.load(context)
        val accent = AccentPreset.fromKey(ConnectionStore(context).load().accentKey)
        provideContent {
            val f = rememberFrame(accent.color, accent.onColor)
            WidgetCard(padding = 10.dp) { Controls(f) }
        }
    }
}

@Composable
private fun Controls(f: WidgetFrame) {
    Column(GlanceModifier.fillMaxSize()) {
        AlarmButton(f, GlanceModifier.fillMaxWidth().defaultWeight())
        Spacer(GlanceModifier.height(8.dp))
        PiHoleButton(f, GlanceModifier.fillMaxWidth().defaultWeight())
        if (f.message != null) {
            Spacer(GlanceModifier.height(4.dp))
            Label(f.message, color = Amber)
        }
    }
}

class QuickControlsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickControlsWidget()
}
