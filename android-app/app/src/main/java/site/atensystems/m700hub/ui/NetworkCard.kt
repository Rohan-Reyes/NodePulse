package site.atensystems.m700hub.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.atensystems.m700hub.data.SystemInfo
import site.atensystems.m700hub.ui.theme.*

internal val SystemInfo.hasNetworkData: Boolean
    get() = netRxBps != null || netTxBps != null || netRxTotal != null || netTxTotal != null || nicSpeed != "—"

@Composable
internal fun NetworkCard(system: SystemInfo, live: List<LiveReading>, accent: Color) {
    val peak = live.flatMap { listOfNotNull(it.rx, it.tx) }.maxOrNull()
    SectionCard("Network", trailing = system.nicSpeed) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                Triple("Download (RX)", system.netRxBps to live.map { it.rx }, accent),
                Triple("Upload (TX)", system.netTxBps to live.map { it.tx }, Sky),
            ).forEach { (label, data, color) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(label, fontSize = 11.sp, color = TextSecondary)
                    Text(rate(data.first), fontSize = 16.sp, color = color)
                    Sparkline(data.second, color, Modifier.fillMaxWidth().height(32.dp), maxValue = peak)
                }
            }
        }
        StatRow(
            "Received since boot" to bytesOrDash(system.netRxTotal),
            "Sent since boot" to bytesOrDash(system.netTxTotal),
        )
    }
}
