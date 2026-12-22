package site.atensystems.m700hub.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.ui.theme.*

private enum class Window(val label: String, val ms: Long) {
    H1("1h", 3_600_000L), H6("6h", 6 * 3_600_000L), H24("24h", 24 * 3_600_000L)
}

@Composable
internal fun MonitorScreen(
    client: HubApiClient,
    baseUrl: String,
    snapshot: HubSnapshot?,
    live: List<LiveReading>,
    accent: AccentPreset,
) {
    var window by rememberSaveable { mutableStateOf(Window.H1) }
    var history by remember(baseUrl) { mutableStateOf<List<HistoryPoint>?>(null) }
    var historyError by remember(baseUrl) { mutableStateOf<String?>(null) }
    var activity by remember(baseUrl) { mutableStateOf<ActivityResponse?>(null) }

    if (baseUrl.isNotBlank()) {
        PollWhileVisible(baseUrl, intervalMs = 60_000) {
            attempt { client.fetchHistory(baseUrl) }
                .onSuccess { history = it.points; historyError = null }
                .onFailure { historyError = it.message ?: "Request failed" }
        }
        PollWhileVisible(baseUrl, intervalMs = 5_000) {
            attempt { client.fetchActivity(baseUrl) }.onSuccess { activity = it }
        }
    }

    val sys = snapshot?.system

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "window") {
            Segments(Window.entries, window, { it.label }, { window = it })
        }

        val points = history
        if (points.isNullOrEmpty()) {
            item(key = "history-empty") {
                SectionCard("History") {
                    Text(
                        if (baseUrl.isBlank()) "Not connected" else historyError?.let { "History unavailable: $it" }
                            ?: if (points == null) "Loading history…" else "No history yet",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                }
            }
        } else {
            fun chart(key: String, title: String, unit: String, color: Color, value: (HistoryPoint) -> Double?) {
                if (points.none { value(it) != null }) return
                item(key = key) {
                    val samples = remember(points, window) {
                        lastWindow(points.map { Sample(it.t, value(it)) }, window.ms)
                    }
                    HistoryChartCard(title, unit, samples, window.ms, color)
                }
            }
            chart("cpu", "CPU", "%", accent.color) { it.cpu }
            chart("mem", "Memory", "%", Sky) { it.mem }
            chart("temp", "Temperature", "°C", Amber) { it.temp }
            chart("watts", "Power", " W", Violet) { it.watts }
        }

        if (sys != null && sys.hasNetworkData) {
            item(key = "network") { NetworkCard(sys, live, accent.color) }
        }

        snapshot?.hardware?.let { hw ->
            val energy = hw.energy
            if (energy != null) item(key = "energy") { EnergyCard(energy, hw.pmic) }
        }

        if (sys != null && sys.storageTiers.isNotEmpty()) {
            item(key = "storage") { StorageCard(sys.storageTiers, accent.color) }
        }

        if (sys != null && sys.drives.isNotEmpty()) {
            item(key = "drives") { DrivesCard(sys.drives, accent.color) }
        }

        activity?.disk?.takeIf { it.disks.isNotEmpty() }?.let { disk ->
            item(key = "disk-activity") { DiskActivityCard(disk) }
        }

        val containers = activity?.running?.containers.orEmpty()
        if (containers.isNotEmpty()) {
            item(key = "containers") {
                SectionCard("Docker containers", trailing = "${containers.count { it.isOk }}/${containers.size} healthy") {
                    containers.forEach { ContainerRow(it) }
                }
            }
        } else if (sys != null && sys.dockerSummary.isNotEmpty()) {
            item(key = "docker-summary") {
                SectionCard("Docker containers") {
                    sys.dockerSummary.forEach {
                        ContainerLine(it.name, it.status, when (it.healthy) { true -> Emerald; false -> Coral; null -> TextSecondary })
                    }
                }
            }
        }

        if (sys != null) {
            item(key = "host") { HostCard(sys) }
        }
    }
}

@Composable
private fun EnergyCard(e: EnergyInfo, now: PowerNow?) {
    fun cost(v: Double?) = if (v == null) "—" else e.currency + "%.2f".format(v)
    SectionCard("Energy", trailing = e.since?.let { "since ${clockTime(it.toLong(), "d MMM")}" }) {
        StatRow(
            "CPU package now" to decimal(now?.watts, " W"),
            "Est. at wall" to decimal(now?.estWallW, " W"),
            "Total used" to decimal(e.kwh, " kWh", 2),
        )
        StatRow(
            "Average" to decimal(e.avgW, " W"),
            "Peak" to decimal(e.peakW, " W"),
            "Lowest" to decimal(e.minW, " W"),
        )
        StatRow("24h average" to decimal(e.avg24hW, " W"), "24h peak" to decimal(e.peak24hW, " W"), "Peak at" to (e.peakTs?.let { clockTime(it.toLong(), "d MMM HH:mm") } ?: "—"))
        InfoRow("Per day", "${decimal(e.dailyKwh, " kWh", 3)} • ${cost(e.dailyCost)}")
        InfoRow("Per month", "${decimal(e.monthlyKwh, " kWh", 2)} • ${cost(e.monthlyCost)}")
        InfoRow("Per year", "${decimal(e.yearlyKwh, " kWh")} • ${cost(e.yearlyCost)}")
        if (e.wallMonthlyKwh != null) {
            InfoRow("Wall per month", "${decimal(e.wallMonthlyKwh, " kWh")} • ${cost(e.wallMonthlyCost)}")
        }
        e.costPerKwh?.let { InfoRow("Rate", "${e.currency}${"%.3f".format(it)} per kWh") }
    }
}

@Composable
private fun StorageCard(tiers: List<StorageTier>, accent: Color) {
    SectionCard("Storage") {
        tiers.forEach { t ->
            val fraction = if (t.total > 0L) t.used.toDouble() / t.total else 0.0
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(t.label.ifBlank { t.path }, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(if (t.total > 0L) "${"%.0f".format(fraction * 100)}%" else "—", fontSize = 12.sp, color = TextSecondary)
                }
                UsageBar(fraction.toFloat(), if (fraction >= 0.9) Coral else if (fraction >= 0.75) Amber else accent)
                Text("${t.path} • ${formatBytes(t.used)} of ${formatBytes(t.total)} • ${bytesOrDash(t.free)} free", fontSize = 11.sp, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun DrivesCard(drives: List<DriveInfo>, accent: Color) {
    SectionCard("Drives (SMART)") {
        drives.forEach { d ->
            val status = when (d.passed) { true -> "Passed"; false -> "Failed"; null -> "—" }
            val color = when (d.passed) { true -> accent; false -> Coral; null -> TextSecondary }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusDot(color)
                    Text(d.model.ifBlank { d.dev }, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(status, fontSize = 12.sp, color = color)
                }
                Text("${d.dev} • ${d.kind} • ${bytesOrDash(d.capacity)}", fontSize = 11.sp, color = TextSecondary)
                StatRow(
                    "Temperature" to decimal(d.tempC, "°C", 0),
                    "Power-on" to decimal(d.powerOnHours, " h", 0),
                    "Written" to decimal(d.tbwGb?.let { it / 1000.0 }, " TB"),
                )
                StatRow(
                    "Wear left" to decimal(d.wearRemainingPct, "%", 0),
                    "Reallocated" to count(d.reallocated),
                    "Pending" to count(d.pending),
                )
            }
        }
    }
}

@Composable
private fun DiskActivityCard(disk: DiskActivity) {
    SectionCard("Disk activity", trailing = disk.sampleSec?.let { "every ${"%.0f".format(it)}s" }) {
        disk.disks.forEach { d ->
            val series = remember(disk.history, d.dev) { disk.throughput(d.dev) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(d.label.ifBlank { d.dev }, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    listOf(d.dev, d.mounts.joinToString(", ")).filter { it.isNotBlank() }.joinToString(" • "),
                    fontSize = 11.sp,
                    color = TextSecondary,
                )
                StatRow("Read" to rate(d.readBps), "Write" to rate(d.writeBps), "Busy" to decimal(d.busyPct, "%"))
                StatRow("Read IOPS" to decimal(d.readIops), "Write IOPS" to decimal(d.writeIops))
                Sparkline(series.map { it.v }, Violet, Modifier.fillMaxWidth().height(28.dp))
            }
        }
    }
}

@Composable
internal fun ContainerRow(c: ContainerInfo) {
    val detail = buildString {
        append(c.status.ifBlank { c.state })
        if (c.image.isNotBlank()) append(" • ${c.image}")
        if (c.ports.isNotEmpty()) append(" • ${c.ports.joinToString { ":$it" }}")
    }
    ContainerLine(c.name, detail, if (c.isOk) Emerald else Coral)
}

@Composable
private fun ContainerLine(name: String, detail: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatusDot(color)
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail.ifBlank { "—" }, fontSize = 11.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun HostCard(s: SystemInfo) {
    SectionCard("Host") {
        InfoRow("Hostname", s.hostname)
        InfoRow("Model", s.model)
        InfoRow("CPU", s.cpuModel)
        InfoRow("Cores", s.cores?.toString().orEmpty())
        InfoRow("Max clock", decimal(s.maxMhz, " MHz", 0))
        InfoRow("Distro", s.distro)
        InfoRow("Kernel", s.kernel)
        InfoRow("Architecture", s.arch)
        InfoRow(
            "Swap",
            s.swapTotal?.takeIf { it > 0L }?.let { "${bytesOrDash(s.swapUsed)} of ${formatBytes(it)}" }.orEmpty(),
        )
        InfoRow("Cached memory", bytesOrDash(s.memCached))
        InfoRow("Load (1/5/15m)", s.load.joinToString(" / ") { "%.2f".format(it) })
    }
}
