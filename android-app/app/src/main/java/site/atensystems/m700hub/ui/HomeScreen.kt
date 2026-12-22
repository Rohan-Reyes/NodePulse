package site.atensystems.m700hub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.ui.theme.*

@Composable
internal fun HomeScreen(
    snapshot: HubSnapshot?,
    route: RouteKind,
    accent: AccentPreset,
    hasAnyUrl: Boolean,
    hasToken: Boolean,
    pinnedNames: Set<String>,
    error: String?,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit,
    onSelectService: (ServiceItem) -> Unit,
    onToggleAlarm: (Boolean) -> Unit,
    onTestAlarm: () -> Unit,
    onPausePihole: (Boolean) -> Unit,
    live: List<LiveReading>,
    onOpenMonitor: () -> Unit,
) {
    val sys = snapshot?.system
    val alarm = snapshot?.lanAlarm
    val ph = snapshot?.extras?.pihole
    val svcs = snapshot?.services.orEmpty()
    val failing = svcs.filter { it.isFault }.distinctBy { "${it.unit}-${it.name}" }
    val standbyCount = svcs.count { it.standby }
    val expectedCount = svcs.size - standbyCount
    val activeCount = expectedCount - failing.size

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (!hasAnyUrl) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, accent.color.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Router, contentDescription = null, tint = accent.color, modifier = Modifier.size(32.dp))
                        Text("Welcome to NodePulse", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "Configure your LAN URL, Tailscale URL, or Cloudflare Tunnel URL (and optional Bearer token) in Settings to connect.",
                            fontSize = 13.sp,
                            color = TextSecondary,
                        )
                        Button(onClick = onOpenSettings, shape = RoundedCornerShape(12.dp)) {
                            Text("Configure Server", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            return@LazyColumn
        }

        if (error != null && snapshot == null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Coral.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Coral.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Coral)
                        Column(Modifier.weight(1f)) {
                            Text("Connection Issue", fontWeight = FontWeight.Bold, color = Coral, fontSize = 13.sp)
                            Text(error, fontSize = 12.sp, color = TextSecondary)
                        }
                        TextButton(onClick = onRetry) { Text("Retry", color = Coral) }
                    }
                }
            }
        }

        if (!hasToken) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Amber.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Amber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenSettings() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                        Text(
                            "Add Bearer token in Settings to enable controls & logs",
                            fontSize = 12.sp,
                            color = Amber,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Hero Host Card
        item {
            val allHealthy = snapshot != null && failing.isEmpty() && alarm?.linkFault != true && alarm?.internetDown != true
            val dotColor = when {
                snapshot == null -> TextSecondary
                allHealthy -> accent.color
                alarm?.state == "down" || alarm?.internetDown == true -> Coral
                else -> Amber
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(11.dp).clip(CircleShape).background(dotColor))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    snapshot == null -> "Connecting…"
                                    allHealthy -> "All Systems Healthy"
                                    alarm?.state == "down" -> "LAN Disconnected"
                                    alarm?.internetDown == true -> "Internet Unreachable"
                                    else -> "Attention Needed"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = TextPrimary,
                            )
                            Text(
                                text = sys?.let { "${it.hostname} • ${it.distro.ifBlank { it.model }}" } ?: "Homelab Node",
                                fontSize = 12.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        MetaPill("Uptime", formatUptime(sys?.uptimeS))
                        MetaPill("NIC", sys?.nicSpeed ?: "—")
                        MetaPill("Services", if (svcs.isNotEmpty()) "$activeCount/$expectedCount" else "—")
                        sys?.dockerSummary?.takeIf { it.isNotEmpty() }?.let { list ->
                            MetaPill("Containers", "${list.count { it.healthy == true }}/${list.size} healthy")
                        }
                        if (standbyCount > 0) MetaPill("Standby", "$standbyCount • TV off")
                        if (sys?.load?.isNotEmpty() == true) {
                            MetaPill("Load", "%.2f".format(sys.load[0]))
                        }
                    }
                }
            }
        }

        // 2x2 Bento Telemetry Gauges
        item {
            val cpuPct = sys?.cpuPercent?.coerceIn(0.0, 100.0)
            val memPct = sys?.takeIf { it.memTotal > 0L }?.let { (it.memUsed * 100.0 / it.memTotal).coerceIn(0.0, 100.0) }
            val diskPct = sys?.takeIf { it.diskTotal > 0L }?.let { (it.diskUsed * 100.0 / it.diskTotal).coerceIn(0.0, 100.0) }
            val tempC = sys?.tempC
            val tempColor = when {
                tempC == null -> TextSecondary
                tempC >= 80 -> Coral
                tempC >= 65 -> Amber
                else -> accent.color
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GaugeCard("CPU", decimal(cpuPct, "%"), sys?.cores?.let { "$it cores" } ?: "—", ((cpuPct ?: 0.0) / 100.0).toFloat(), accent.color, Icons.Default.Memory, Modifier.weight(1f), onOpenMonitor, live.map { it.cpu })
                    GaugeCard("Memory", decimal(memPct, "%", 0), memPct?.let { "${formatBytes(sys?.memUsed)} / ${formatBytes(sys?.memTotal)}" } ?: "—", ((memPct ?: 0.0) / 100.0).toFloat(), Sky, Icons.Default.Storage, Modifier.weight(1f), onOpenMonitor, live.map { it.memPct })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GaugeCard("CPU Temp", decimal(tempC, "°C"), if (tempC != null && tempC < 65) "Normal" else if (tempC != null && tempC < 80) "Warm" else if (tempC != null) "Hot" else "—", ((tempC ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), tempColor, Icons.Default.DeviceThermostat, Modifier.weight(1f), onOpenMonitor)
                    GaugeCard("Storage", decimal(diskPct, "%", 0), diskPct?.let { "${formatBytes(sys?.diskUsed)} / ${formatBytes(sys?.diskTotal)}" } ?: "—", ((diskPct ?: 0.0) / 100.0).toFloat(), Violet, Icons.Default.SdStorage, Modifier.weight(1f), onOpenMonitor)
                }
            }
        }

        if (sys != null && sys.hasNetworkData) {
            item { NetworkCard(sys, live, accent.color) }
        }

        // Quick Controls Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Quick Controls", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TextPrimary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val alarmOn = alarm?.enabled != false
                        Button(
                            onClick = { onToggleAlarm(!alarmOn) },
                            enabled = !route.readOnly,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (alarmOn) accent.color else SurfaceElevated,
                                contentColor = if (alarmOn) accent.onColor else TextPrimary,
                            ),
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(if (alarmOn) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (alarmOn) "Alarm ON" else "Alarm OFF", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onTestAlarm,
                            enabled = !route.readOnly,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.Default.Campaign, contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test", color = TextPrimary)
                        }
                    }
                    Text(
                        when {
                            alarm == null -> "Sounds on the server speaker"
                            alarm.internet == null -> "Alarm service is not reporting"
                            alarm.quiet -> "Silent for the night until ${alarm.quietEnd}"
                            else -> "Sounds when the LAN drops or the internet is unreachable. Silent ${alarm.quietStart}–${alarm.quietEnd}."
                        },
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )

                    Surface(shape = RoundedCornerShape(14.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            val phOn = ph?.blocking == "enabled"
                            Icon(if (phOn) Icons.Default.Shield else Icons.Default.GppMaybe, contentDescription = null, tint = if (phOn) accent.color else Amber, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Pi-hole DNS", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(ph?.let { "${decimal(it.percent, "%")} blocked • ${count(it.queries)} queries" } ?: if (snapshot == null) "Loading…" else "—", fontSize = 11.sp, color = TextSecondary)
                                ph?.let { Text("${count(it.domains)} on blocklist • ${it.clients ?: "—"} clients", fontSize = 11.sp, color = TextSecondary) }
                            }
                            FilledTonalButton(
                                onClick = { onPausePihole(!phOn) },
                                enabled = !route.readOnly,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(if (phOn) "Pause 5m" else "Resume", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // User-pinned services
        val pinned = svcs.filter { it.name in pinnedNames }.distinctBy { "${it.unit}-${it.name}" }
        if (pinned.isNotEmpty()) {
            item { Text("Pinned Services (${pinned.size})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextSecondary) }
            items(pinned, key = { "pin-${it.unit}-${it.name}" }) { s ->
                ServiceRowCard(s, isPinned = true, onTogglePin = null, onClick = { onSelectService(s) })
            }
        }

        if (failing.isNotEmpty()) {
            item { Text("Inactive Services (${failing.size})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Coral) }
            items(failing, key = { "fail-${it.unit}-${it.name}" }) { s ->
                ServiceRowCard(s, isPinned = s.name in pinnedNames, onTogglePin = null, onClick = { onSelectService(s) })
            }
        }
    }
}

@Composable
private fun MetaPill(label: String, value: String) {
    Surface(shape = RoundedCornerShape(999.dp), color = SurfaceElevated, border = BorderStroke(1.dp, BorderSubtle)) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, fontSize = 11.sp, color = TextSecondary)
            Text(value, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
        }
    }
}

@Composable
private fun GaugeCard(
    title: String,
    value: String,
    sub: String,
    progress: Float,
    accent: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    trend: List<Double?>? = null,
) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle), modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(title, fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
            }
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(sub, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (trend != null) Sparkline(trend, accent, Modifier.fillMaxWidth().height(24.dp), maxValue = 100.0)
            UsageBar(progress, accent)
        }
    }
}
