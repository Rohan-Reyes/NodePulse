package site.atensystems.m700hub.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.ui.theme.*

private enum class ServicesView(val label: String) { SERVICES("Services"), RUNNING("Running"), PROCESSES("Processes") }

private fun ServiceItem.statusColor(): Color =
    if (active == "active") Emerald else if (standby) TextSecondary else Coral

@Composable
internal fun ServiceRowCard(
    s: ServiceItem,
    isPinned: Boolean,
    onTogglePin: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val dotColor = s.statusColor()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, if (s.isFault) Coral.copy(alpha = 0.45f) else BorderSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatusDot(dotColor, 10)
            Column(Modifier.weight(1f)) {
                Text(s.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(s.unit, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    s.port?.let { Text(":$it", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Sky) }
                }
                Text(
                    "CPU ${decimal(s.cpuPercent, "%")} • ${bytesOrDash(s.memory)} • up ${formatUptime(s.uptimeS)}",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onTogglePin != null) {
                IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (isPinned) Icons.Default.Star else Icons.Default.StarOutline,
                        contentDescription = "Pin service",
                        tint = if (isPinned) Amber else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Surface(shape = RoundedCornerShape(999.dp), color = dotColor.copy(alpha = 0.14f)) {
                Text(if (s.standby) "standby" else s.active, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = dotColor, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

@Composable
internal fun ServicesScreen(
    client: HubApiClient,
    baseUrl: String,
    services: List<ServiceItem>,
    pinnedNames: Set<String>,
    onTogglePin: (String) -> Unit,
    onSelect: (ServiceItem) -> Unit,
) {
    var view by rememberSaveable { mutableStateOf(ServicesView.SERVICES) }
    var activity by remember(baseUrl) { mutableStateOf<ActivityResponse?>(null) }
    var error by remember(baseUrl) { mutableStateOf<String?>(null) }

    if (view != ServicesView.SERVICES && baseUrl.isNotBlank()) {
        PollWhileVisible(baseUrl, view, intervalMs = 5_000) {
            attempt { client.fetchActivity(baseUrl) }
                .onSuccess { activity = it; error = null }
                .onFailure { error = it.message ?: "Request failed" }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Segments(ServicesView.entries, view, { it.label }, { view = it }, Modifier.padding(top = 10.dp))
        when (view) {
            ServicesView.SERVICES -> ServiceList(services, pinnedNames, onTogglePin, onSelect)
            ServicesView.RUNNING -> RunningList(activity, if (baseUrl.isBlank()) "not connected" else error)
            ServicesView.PROCESSES -> ProcessList(activity, if (baseUrl.isBlank()) "not connected" else error)
        }
    }
}

@Composable
private fun ServiceList(
    services: List<ServiceItem>,
    pinnedNames: Set<String>,
    onTogglePin: (String) -> Unit,
    onSelect: (ServiceItem) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All") }
    val cats = listOf("All", ISSUES_FILTER, "Web apps", "ATEN", "Network", "Infra")
    val filtered = filterServices(services, category, query)
        .distinctBy { "${it.group}-${it.unit}-${it.name}" }

    SearchField(query, { query = it }, "Search ${services.size} services…", Modifier.padding(vertical = 8.dp))
    ChipRow(cats, category, { "$it (${filterServices(services, it, "").size})" }, { category = it }, Modifier.padding(bottom = 10.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
        if (filtered.isEmpty()) {
            item(key = "none") {
                Text(if (category == ISSUES_FILTER && query.isBlank()) "No issues" else "No matching services", fontSize = 12.sp, color = TextSecondary)
            }
        }
        items(filtered, key = { "${it.group}-${it.unit}-${it.name}" }) { s ->
            ServiceRowCard(
                s = s,
                isPinned = s.name in pinnedNames,
                onTogglePin = { onTogglePin(s.name) },
                onClick = { onSelect(s) },
            )
        }
    }
}

@Composable
private fun LoadingText(error: String?) {
    Text(
        error?.let { "Activity unavailable: $it" } ?: "Loading…",
        fontSize = 12.sp,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = 12.dp),
    )
}

@Composable
private fun CompactRow(title: String, detail: String, right: String, dot: Color) {
    Surface(shape = RoundedCornerShape(14.dp), color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusDot(dot)
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) Text(detail, fontSize = 11.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (right.isNotBlank()) Text(right, fontSize = 11.sp, color = TextSecondary)
        }
    }
}

@Composable
private fun SectionLabel(text: String, color: Color = TextSecondary) {
    Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = color, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun RunningList(activity: ActivityResponse?, error: String?) {
    val running = activity?.running
    if (running == null) {
        LoadingText(error)
        return
    }
    val failed = running.failed.distinct()
    val units = running.systemd.distinctBy { it.unit }
    val containers = running.containers.distinctBy { it.name }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "failed-title") { SectionLabel("Failed units (${failed.size})", if (failed.isEmpty()) TextSecondary else Coral) }
        items(failed, key = { "failed-$it" }) { CompactRow(it, "", "failed", Coral) }
        if (containers.isNotEmpty()) {
            item(key = "containers-title") { SectionLabel("Containers (${containers.size})") }
            items(containers, key = { "container-${it.name}" }) {
                CompactRow(it.name, "${it.status} • ${it.image}", it.ports.joinToString { p -> ":$p" }, if (it.isOk) Emerald else Coral)
            }
        }
        item(key = "units-title") { SectionLabel("Systemd units (${units.size})") }
        items(units, key = { "unit-${it.unit}" }) {
            CompactRow(
                title = it.unit,
                detail = "${it.desc}\nPID ${it.pid ?: "—"} • up ${formatUptime(it.uptimeS)}",
                right = bytesOrDash(it.memory),
                dot = Emerald,
            )
        }
    }
}

@Composable
private fun ProcessList(activity: ActivityResponse?, error: String?) {
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(ProcessSort.CPU) }
    val info = activity?.processes
    if (info == null) {
        LoadingText(error)
        return
    }
    val rows = filterProcesses(info.list, query, sort)

    SearchField(query, { query = it }, "Search ${info.list.size} processes…", Modifier.padding(vertical = 8.dp))
    ChipRow(ProcessSort.entries, sort, { "Sort by ${it.label}" }, { sort = it })
    Text(
        "${info.total ?: "—"} processes • ${info.threads ?: "—"} threads • ${info.running ?: "—"} running",
        fontSize = 11.sp,
        color = TextSecondary,
        modifier = Modifier.padding(vertical = 6.dp),
    )
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
        items(rows, key = { it.pid }) { p ->
            CompactRow(
                title = p.name,
                detail = "PID ${p.pid} • ${p.user} • ${p.threads ?: "—"} threads • up ${formatUptime(p.ageS)}\n${p.cmd}",
                right = if (sort == ProcessSort.CPU) "${decimal(p.cpu, "%")}\n${bytesOrDash(p.rss)}" else "${bytesOrDash(p.rss)}\n${decimal(p.cpu, "%")}",
                dot = if (p.state == "R") Emerald else if (p.state == "Z") Coral else TextSecondary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServiceControlSheet(
    service: ServiceItem,
    isPinned: Boolean,
    logsText: String,
    loadingLogs: Boolean,
    logLines: Int,
    visitors: VisitorStats?,
    openUrl: String?,
    publicUrl: String?,
    readOnly: Boolean,
    onTogglePin: () -> Unit,
    onDismiss: () -> Unit,
    onRefreshLogs: () -> Unit,
    onLogLines: (Int) -> Unit,
    onOpen: (String) -> Unit,
    onAction: (String) -> Unit,
) {
    val isProtected = service.unit in STOP_BLOCKED_UNITS
    var confirmAction by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    val shown = remember(logsText, filter) {
        if (filter.isBlank()) logsText
        else logsText.lineSequence().filter { it.contains(filter, true) }.joinToString("\n")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(service.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("${service.unit} • ${service.group}", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = TextSecondary)
                }
                IconButton(onClick = onTogglePin) {
                    Icon(if (isPinned) Icons.Default.Star else Icons.Default.StarOutline, contentDescription = "Pin", tint = if (isPinned) Amber else TextSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Surface(shape = RoundedCornerShape(14.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val status = if (service.standby) "Standby (stopped on purpose)" else listOf(service.active, service.sub).filter { it.isNotBlank() }.joinToString("/")
                    InfoRow("Status", status, service.statusColor())
                    val port = service.port?.let {
                        ":$it " + when (service.portOpen) { true -> "open"; false -> "closed"; null -> "" }
                    }.orEmpty()
                    StatRow("PID" to (service.pid?.toString() ?: "—"), "Port" to port.ifBlank { "—" }, "Restarts" to (service.restarts?.toString() ?: "—"))
                    StatRow("CPU" to decimal(service.cpuPercent, "%"), "Memory" to bytesOrDash(service.memory), "Uptime" to formatUptime(service.uptimeS))
                    InfoRow("Availability", decimal(service.availability, "%", 2))
                    if (visitors != null) {
                        InfoRow("Visitors today", "${count(visitors.todayVisitors)} (${count(visitors.todayViews)} views)")
                        InfoRow("Visitors total", "${count(visitors.uniqueVisitors)} (${count(visitors.totalViews)} views)")
                    }
                    InfoRow("Description", service.desc)
                }
            }
            if (openUrl != null || publicUrl != null) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (openUrl != null) {
                        FilledTonalButton(onClick = { onOpen(openUrl) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Open") }
                    }
                    if (publicUrl != null) {
                        FilledTonalButton(onClick = { onOpen(publicUrl) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Open public") }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(enabled = !readOnly, onClick = { onAction("start") }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color(0xFF032217)), modifier = Modifier.weight(1f)) { Text("Start", fontWeight = FontWeight.SemiBold) }
                Button(enabled = !readOnly, onClick = { if (isProtected) confirmAction = "restart" else onAction("restart") }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = Color(0xFF2B1900)), modifier = Modifier.weight(1f)) { Text("Restart", fontWeight = FontWeight.SemiBold) }
                Button(enabled = !readOnly && !isProtected, onClick = { confirmAction = "stop" }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Color.White), modifier = Modifier.weight(1f)) { Text("Stop", fontWeight = FontWeight.SemiBold) }
            }
            if (isProtected) {
                Spacer(Modifier.height(6.dp))
                Text("Protected unit: Stop is blocked to prevent self-lockout.", fontSize = 11.sp, color = Amber)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("journalctl logs", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { clipboard.setText(AnnotatedString(shown)) }, enabled = !loadingLogs && shown.isNotBlank()) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy logs", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "${service.unit} logs")
                            .putExtra(Intent.EXTRA_TEXT, shown)
                        ctx.startActivity(Intent.createChooser(send, "Share logs"))
                    },
                    enabled = !loadingLogs && shown.isNotBlank(),
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share logs", modifier = Modifier.size(18.dp))
                }
                TextButton(onClick = onRefreshLogs, enabled = !loadingLogs) { Text(if (loadingLogs) "Loading…" else "Refresh") }
            }
            ChipRow(listOf(100, 300, 500), logLines, { "$it lines" }, onLogLines)
            SearchField(filter, { filter = it }, "Filter logs…", Modifier.padding(bottom = 8.dp))
            Surface(color = BgDark, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 300.dp)) {
                Text(
                    if (shown.isBlank() && filter.isNotBlank()) "No matching lines" else shown,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = Color(0xFFD4D4D8),
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    confirmAction?.let { act ->
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text("${act.replaceFirstChar { it.uppercase() }} ${service.name}?") },
            text = { Text("This runs systemctl $act ${service.unit} on the host.") },
            confirmButton = {
                Button(onClick = { confirmAction = null; onAction(act) }, colors = ButtonDefaults.buttonColors(containerColor = if (act == "stop") Coral else Amber)) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text("Cancel") } },
        )
    }
}
