package site.atensystems.m700hub.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.data.HubApiClient

class HubWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val client = HubApiClient(ConnectionStore(context))
        val snap = runCatching {
            val (_, base) = client.resolveEndpoint()
            client.fetchSnapshot(base)
        }.getOrNull()

        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.surface)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (snap != null) "NodePulse • Online" else "NodePulse • Offline",
                            style = TextStyle(fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface),
                        )
                        Spacer(modifier = GlanceModifier.defaultWeight())
                        Text(
                            text = "Refresh",
                            style = TextStyle(color = GlanceTheme.colors.primary),
                            modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>()),
                        )
                    }
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Text(
                        text = if (snap != null) {
                            "CPU ${snap.system.cpuPercent?.let { "%.1f%%".format(it) } ?: "—"}  •  ${snap.system.tempC?.let { "%.0f°C".format(it) } ?: "—"}"
                        } else {
                            "Tap Refresh to reconnect"
                        },
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = if (snap != null) {
                            "${snap.system.nicSpeed}  •  Pi-hole: ${snap.extras?.pihole?.blocking ?: "—"}"
                        } else {
                            "—"
                        },
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                    )
                }
            }
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        HubWidget().update(context, glanceId)
    }
}

class HubWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HubWidget()
}
