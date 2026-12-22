package site.atensystems.m700hub.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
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

class QuickControlsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val client = HubApiClient(ConnectionStore(context))
        val snap = runCatching {
            val (_, base) = client.resolveEndpoint()
            client.fetchSnapshot(base)
        }.getOrNull()
        val alarmOn = snap?.lanAlarm?.enabled != false
        val phOn = snap?.extras?.pihole?.blocking == "enabled"

        provideContent {
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.surface)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (snap != null) "NodePulse" else "NodePulse • Offline",
                        style = TextStyle(fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface),
                    )
                    Spacer(modifier = GlanceModifier.height(8.dp))
                    Button(
                        text = if (alarmOn) "Alarm: ON" else "Alarm: OFF",
                        onClick = actionRunCallback<ToggleAlarmWidgetAction>(),
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Button(
                        text = if (phOn) "Pause Pi-hole 5m" else "Resume Pi-hole",
                        onClick = actionRunCallback<TogglePiHoleWidgetAction>(),
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

class ToggleAlarmWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            val client = HubApiClient(ConnectionStore(context))
            val (_, base) = client.resolveEndpoint()
            val cur = client.fetchSnapshot(base).lanAlarm?.enabled != false
            client.toggleLanAlarm(!cur)
        }
        QuickControlsWidget().update(context, glanceId)
    }
}

class TogglePiHoleWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        runCatching {
            val client = HubApiClient(ConnectionStore(context))
            val (_, base) = client.resolveEndpoint()
            val phOn = client.fetchSnapshot(base).extras?.pihole?.blocking == "enabled"
            client.setPiHoleBlocking(blocking = !phOn, timer = if (phOn) 300 else null)
        }
        QuickControlsWidget().update(context, glanceId)
    }
}

class QuickControlsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickControlsWidget()
}
