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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.data.HubApiClient
import site.atensystems.m700hub.data.RouteKind

class StatusBadgeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val client = HubApiClient(ConnectionStore(context))
        val (route, base) = client.resolveEndpoint()
        val snap = if (route != RouteKind.OFFLINE) {
            runCatching { client.fetchSnapshot(base) }.getOrNull()
        } else {
            null
        }
        val up = snap != null
        val temp = snap?.system?.tempC?.let { "${"%.0f".format(it)}°C" } ?: "—"

        provideContent {
            GlanceTheme {
                Row(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .clickable(actionRunCallback<RefreshBadgeWidgetAction>()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (up) "● NodePulse UP" else "● NodePulse DOWN",
                        style = TextStyle(fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface),
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Text(
                        text = if (up) temp else "Tap",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant),
                    )
                }
            }
        }
    }
}

class RefreshBadgeWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        StatusBadgeWidget().update(context, glanceId)
    }
}

class StatusBadgeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StatusBadgeWidget()
}
