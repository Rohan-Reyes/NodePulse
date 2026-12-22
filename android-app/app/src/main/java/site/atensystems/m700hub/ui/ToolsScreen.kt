package site.atensystems.m700hub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import site.atensystems.m700hub.BuildConfig
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.monitor.ServerMonitorWorker
import site.atensystems.m700hub.ui.theme.*
import java.time.OffsetDateTime

private const val PROJECT_URL = "https://github.com/Rohan-Reyes/NodePulse"

@Composable
internal fun ToolsScreen(
    store: ConnectionStore,
    client: HubApiClient,
    baseUrl: String,
    snapshot: HubSnapshot?,
    accent: AccentPreset,
    readOnly: Boolean,
    onToast: (String) -> Unit,
    onPower: (String) -> Unit,
    onRouteModeChanged: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SpeedtestResult?>(null) }
    var monitorOn by remember { mutableStateOf(store.isMonitorEnabled()) }
    var routeMode by remember { mutableStateOf(store.getRouteMode()) }
    var pingTick by remember { mutableIntStateOf(0) }
    val lastState = remember(snapshot?.generatedAt, pingTick) {
        if (snapshot != null) {
            snapshot.monitorState()
        } else {
            store.getLastServerState().ifBlank { "unknown" }
        }
    }
    val lastTime = remember(snapshot?.generatedAt, pingTick) {
        val ms = store.getLastCheckTimeMs()
        if (ms > 0L) clockTime(ms) else "now"
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
    ) {
        Surface(shape = RoundedCornerShape(20.dp), color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Outage Monitor", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    val stColor = when (lastState) {
                        "up" -> accent.color
                        "slow" -> Amber
                        "down", "offline" -> Coral
                        else -> TextSecondary
                    }
                    Surface(shape = RoundedCornerShape(999.dp), color = stColor.copy(alpha = 0.16f)) {
                        Text("${lastState.uppercase()} • $lastTime", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = stColor, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                    }
                }
                Text("Pings your server every 15 min in background. Notifies on outage, recovery, degraded LAN, or no internet.", fontSize = 12.sp, color = TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Switch(
                        checked = monitorOn,
                        onCheckedChange = { enabled ->
                            monitorOn = enabled
                            store.setMonitorEnabled(enabled)
                            if (enabled) ServerMonitorWorker.schedule(ctx) else ServerMonitorWorker.cancel(ctx)
                            onToast(if (enabled) "Background ping enabled" else "Background ping paused")
                        },
                    )
                    Text(if (monitorOn) "Active" else "Paused", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        ServerMonitorWorker.runNow(ctx)
                        scope.launch {
                            delay(1200)
                            pingTick++
                        }
                        onToast("Ping queued & widgets refreshing")
                    }, shape = RoundedCornerShape(12.dp)) { Text("Ping Now") }
                }
            }
        }

        var speedHistory by remember(baseUrl) { mutableStateOf<List<SpeedtestRecord>?>(null) }
        var speedError by remember(baseUrl) { mutableStateOf<String?>(null) }
        var showAll by rememberSaveable { mutableStateOf(false) }
        if (baseUrl.isNotBlank()) {
            PollWhileVisible(baseUrl, intervalMs = 60_000) {
                attempt { client.fetchSpeedtestHistory(baseUrl) }
                    .onSuccess { r -> speedHistory = r.history.sortedByDescending { it.timestamp }; speedError = null }
                    .onFailure { speedError = it.message ?: "Request failed" }
            }
        }

        Surface(shape = RoundedCornerShape(20.dp), color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = Sky)
                    Text("Native Speedtest", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
                if (running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(99.dp)), color = Sky)
                result?.let { r ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpeedTile("Ping", "${"%.1f".format(r.pingMs)} ms", Amber, Modifier.weight(1f))
                        SpeedTile("Down", "${"%.0f".format(r.downloadMbps)} Mbps", accent.color, Modifier.weight(1f))
                        SpeedTile("Up", "${"%.0f".format(r.uploadMbps)} Mbps", Sky, Modifier.weight(1f))
                    }
                }
                Button(
                    enabled = !running,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    onClick = {
                        running = true
                        scope.launch {
                            attempt { client.runQuickSpeedtest() }
                                .onSuccess { result = it }
                                .onFailure { onToast("Speedtest failed: ${it.message}") }
                            running = false
                        }
                    },
                ) { Text(if (running) "Testing throughput…" else "Run Quick Speedtest", fontWeight = FontWeight.SemiBold) }

                Text("Server history", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                val records = speedHistory
                when {
                    baseUrl.isBlank() -> Text("Not connected", fontSize = 12.sp, color = TextSecondary)
                    records == null -> Text(speedError?.let { "History unavailable: $it" } ?: "Loading…", fontSize = 12.sp, color = TextSecondary)
                    records.isEmpty() -> Text("No saved results", fontSize = 12.sp, color = TextSecondary)
                    else -> {
                        records.take(if (showAll) 50 else 5).forEach { SpeedRecordRow(it) }
                        if (records.size > 5) {
                            TextButton(onClick = { showAll = !showAll }) {
                                Text(if (showAll) "Show fewer" else "Show more (${records.size} saved)", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        Hyper120Card(client, baseUrl, snapshot?.extras?.appDownloads, accent.color)

        SectionCard("Connection route") {
            Segments(RouteMode.entries, routeMode, { it.label }, {
                routeMode = it
                store.setRouteMode(it)
                onRouteModeChanged()
            })
            Text(
                if (routeMode == RouteMode.AUTO) "Tries LAN, then Tailscale, then Tunnel."
                else "Uses only the ${routeMode.label} URL." + if (routeMode == RouteMode.TUNNEL) " The tunnel is read-only." else "",
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }

        Surface(shape = RoundedCornerShape(20.dp), color = SurfaceDark, border = BorderStroke(1.dp, Coral.copy(alpha = 0.3f)), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = Coral)
                    Text("Host Power (Biometric Gated)", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(enabled = !readOnly, onClick = { onPower("reboot") }, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Amber.copy(alpha = 0.6f)), modifier = Modifier.weight(1f).height(46.dp)) {
                        Text("Reboot", color = Amber, fontWeight = FontWeight.SemiBold)
                    }
                    Button(enabled = !readOnly, onClick = { onPower("shutdown") }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Color.White), modifier = Modifier.weight(1f).height(46.dp)) {
                        Text("Shutdown", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        SectionCard("About") {
            InfoRow("App version", BuildConfig.VERSION_NAME)
            TextButton(onClick = { onOpen(PROJECT_URL) }) { Text("View project on GitHub", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun SpeedRecordRow(r: SpeedtestRecord) {
    val time = remember(r.timestamp) {
        runCatching { clockTime(OffsetDateTime.parse(r.timestamp).toInstant().toEpochMilli(), "d MMM HH:mm") }.getOrDefault("—")
    }
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(
                "↓ ${decimal(r.downloadMbps, "", 0)}  ↑ ${decimal(r.uploadMbps, "", 0)} Mbps",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(time, fontSize = 11.sp, color = TextSecondary)
        }
        Text(
            "Ping ${decimal(r.pingMs, " ms")} • jitter ${decimal(r.jitterMs, " ms")} • ${r.device.ifBlank { "—" }} • ${r.connectionType.ifBlank { "—" }}",
            fontSize = 11.sp,
            color = TextSecondary,
        )
    }
}

/** Release analytics. Nothing is drawn until the endpoint has answered once. */
@Composable
private fun Hyper120Card(client: HubApiClient, baseUrl: String, downloads: AppDownloads?, accent: Color) {
    var range by rememberSaveable { mutableStateOf("24h") }
    var data by remember(baseUrl) { mutableStateOf<Hyper120Response?>(null) }
    if (baseUrl.isNotBlank()) {
        PollWhileVisible(baseUrl, range, intervalMs = 300_000) {
            attempt { client.fetchHyper120(range, baseUrl) }
                .onSuccess { data = it }
                .onFailure {
                    // A failing longer range falls back to the one already shown; otherwise hide the card.
                    val shown = data?.range
                    if (shown != null && shown != range) range = shown else data = null
                }
        }
    }
    val summary = data?.summary ?: return
    val current = data?.range == range

    SectionCard("Hyper120 analytics", trailing = if (current) null else "Loading…") {
        ChipRow(listOf("24h", "7d", "30d"), range, { it }, { range = it })
        StatRow(
            "Total users" to count(summary.totalUsers),
            "Active 24h" to count(summary.active24h),
            "New today" to count(summary.newUsersToday),
        )
        StatRow(
            "New in ${data?.range.orEmpty()}" to count(summary.newUsersWindow),
            "GitHub downloads" to count(summary.ghTotal),
            "Site downloads" to count(summary.siteTotal),
        )
        downloads?.latestTag?.let { InfoRow("Latest release", "$it • ${count(downloads.githubLatest)} downloads") }

        val values = data?.days.orEmpty().map { it.newUsers }
        val peak = values.filterNotNull().maxOrNull() ?: 0L
        if (peak > 0L) {
            Text("New users per bucket (peak ${count(peak)})", fontSize = 11.sp, color = TextSecondary)
            Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                val slot = size.width / values.size
                values.forEachIndexed { i, v ->
                    if (v != null && v > 0L) {
                        val h = size.height * v / peak
                        drawRect(accent, Offset(i * slot, size.height - h), Size(slot * 0.7f, h))
                    }
                }
            }
        }
        if (summary.versions.isNotEmpty()) {
            Text("Top versions", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            val top = summary.versions.sortedByDescending { it.active24h ?: 0L }.take(5)
            val most = top.maxOf { it.active24h ?: 0L }.coerceAtLeast(1L)
            top.forEach { v ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    InfoRow("v${v.v}", "${count(v.active24h)} active • ${count(v.total)} total")
                    UsageBar((v.active24h ?: 0L).toFloat() / most, accent)
                }
            }
        }
    }
}

@Composable
private fun SpeedTile(label: String, value: String, color: Color, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(14.dp), color = SurfaceElevated, modifier = modifier) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 11.sp, color = TextSecondary)
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
