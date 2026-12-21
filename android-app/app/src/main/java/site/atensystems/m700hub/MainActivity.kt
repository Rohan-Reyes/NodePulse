package site.atensystems.m700hub

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.monitor.ServerMonitorWorker
import site.atensystems.m700hub.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        val store = ConnectionStore(applicationContext)
        val client = HubApiClient(store)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        if (store.isMonitorEnabled()) {
            ServerMonitorWorker.schedule(applicationContext)
        }

        setContent {
            var config by remember { mutableStateOf(store.load()) }
            val accent = AccentPreset.fromKey(config.accentKey)
            NodePulseTheme(accent = accent) {
                NodePulseApp(
                    store = store,
                    client = client,
                    config = config,
                    accent = accent,
                    onConfigChanged = {
                        store.save(it)
                        config = it
                    },
                    onBiometricPower = { action, onAuthorized ->
                        promptBiometric(action, onAuthorized)
                    },
                )
            }
        }
    }

    private fun promptBiometric(action: String, onAuthorized: () -> Unit) {
        val manager = BiometricManager.from(this)
        val canAuth = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onAuthorized()
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onAuthorized()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Confirm host $action")
            .setSubtitle("Authenticate to send $action to your server")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    SERVICES("Services", Icons.Default.Layers),
    APPS("Apps", Icons.Default.Apps),
    TOOLS("Tools", Icons.Default.Build),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NodePulseApp(
    store: ConnectionStore,
    client: HubApiClient,
    config: ConnectionConfig,
    accent: AccentPreset,
    onConfigChanged: (ConnectionConfig) -> Unit,
    onBiometricPower: (String, () -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val ctx = LocalContext.current
    val svgImageLoader = remember(ctx) {
        ImageLoader.Builder(ctx)
            .components { add(SvgDecoder.Factory()) }
            .crossfade(true)
            .build()
    }

    var tab by remember { mutableStateOf(Tab.HOME) }
    var route by remember { mutableStateOf(RouteKind.OFFLINE) }
    var baseUrl by remember { mutableStateOf("") }
    var snapshot by remember { mutableStateOf<HubSnapshot?>(null) }
    var isLiveStream by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var selectedService by remember { mutableStateOf<ServiceItem?>(null) }
    var logsText by remember { mutableStateOf("") }
    var loadingLogs by remember { mutableStateOf(false) }
    var reconnectTick by remember { mutableIntStateOf(0) }
    var pinnedServices by remember { mutableStateOf(store.getPinnedServices()) }

    val hasAnyUrl = config.lanUrl.isNotBlank() || config.tailscaleUrl.isNotBlank() || config.tunnelUrl.isNotBlank()
    val hasToken = config.bearerToken.isNotBlank()

    LaunchedEffect(config.lanUrl, config.tailscaleUrl, config.tunnelUrl, reconnectTick) {
        fetchError = null
        isLiveStream = false
        if (!hasAnyUrl) {
            route = RouteKind.OFFLINE
            baseUrl = ""
            snapshot = null
            fetchError = "No server URL configured yet. Tap Settings to connect."
            return@LaunchedEffect
        }
        val (r, u) = client.resolveEndpoint()
        route = r
        baseUrl = u
        if (r == RouteKind.OFFLINE) {
            fetchError = "Unreachable on configured LAN, Tailscale, and Tunnel URLs"
            return@LaunchedEffect
        }
        runCatching { client.fetchSnapshot(u) }
            .onSuccess {
                snapshot = it
                fetchError = null
                val st = if (it.lanAlarm?.state in setOf("slow", "down")) "slow" else "up"
                store.recordMonitorResult(st)
            }
            .onFailure { fetchError = it.message ?: "Failed to load status" }

        while (true) {
            val sseErr = runCatching {
                client.streamSnapshots(u).collect { s ->
                    snapshot = s
                    isLiveStream = true
                    fetchError = null
                    val st = if (s.lanAlarm?.state in setOf("slow", "down")) "slow" else "up"
                    store.recordMonitorResult(st)
                }
            }.exceptionOrNull()
            isLiveStream = false
            if (sseErr != null) {
                runCatching { client.fetchSnapshot(u) }
                    .onSuccess {
                        snapshot = it
                        fetchError = null
                    }
                    .onFailure { fetchError = it.message }
            }
            delay(3000)
        }
    }

    fun toast(msg: String) {
        scope.launch { snack.showSnackbar(msg) }
    }

    fun loadLogsFor(svc: ServiceItem) {
        loadingLogs = true
        logsText = "Fetching journalctl…"
        scope.launch {
            logsText = runCatching { client.fetchServiceLogs(svc.unit, 100) }
                .getOrElse { "Error loading logs: ${it.message}" }
            loadingLogs = false
        }
    }

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.height(18.dp),
                        ) {
                            Box(Modifier.width(4.dp).height(9.dp).clip(RoundedCornerShape(2.dp)).background(accent.color))
                            Box(Modifier.width(4.dp).height(13.dp).clip(RoundedCornerShape(2.dp)).background(Sky))
                            Box(Modifier.width(4.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(Violet))
                        }
                        Column {
                            Text(config.serverName, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (isLiveStream) "Live SSE • 2s" else if (route != RouteKind.OFFLINE) "Polling • 3s" else "Offline",
                                fontSize = 11.sp,
                                color = if (isLiveStream) accent.color else TextSecondary,
                                lineHeight = 13.sp,
                            )
                        }
                    }
                },
                actions = {
                    val badgeColor = when (route) {
                        RouteKind.LAN -> accent.color
                        RouteKind.TAILSCALE -> Sky
                        RouteKind.TUNNEL -> Amber
                        RouteKind.OFFLINE -> Coral
                    }
                    Surface(
                        onClick = { reconnectTick++ },
                        shape = RoundedCornerShape(999.dp),
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(badgeColor))
                            Text(route.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = badgeColor)
                        }
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = if (hasToken && hasAnyUrl) TextPrimary else Amber,
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, tonalElevation = 0.dp) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = accent.color,
                            selectedTextColor = accent.color,
                            indicatorColor = accent.color.copy(alpha = 0.16f),
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            when (tab) {
                Tab.HOME -> HomeScreen(
                    snapshot = snapshot,
                    route = route,
                    accent = accent,
                    hasAnyUrl = hasAnyUrl,
                    hasToken = hasToken,
                    pinnedNames = pinnedServices,
                    error = fetchError,
                    onOpenSettings = { showSettings = true },
                    onRetry = { reconnectTick++ },
                    onSelectService = { s ->
                        selectedService = s
                        loadLogsFor(s)
                    },
                    onToggleAlarm = { enabled ->
                        scope.launch {
                            runCatching { client.toggleLanAlarm(enabled) }
                                .onSuccess { toast("LAN Alarm ${if (it.enabled) "ON" else "OFF"}") }
                                .onFailure { toast("Error: ${it.message}") }
                        }
                    },
                    onTestAlarm = {
                        scope.launch {
                            runCatching { client.testLanAlarm() }
                                .onSuccess { toast("Alarm test beep sent") }
                                .onFailure { toast("Error: ${it.message}") }
                        }
                    },
                    onPausePihole = { blocking ->
                        scope.launch {
                            runCatching { client.setPiHoleBlocking(blocking, if (blocking) null else 300) }
                                .onSuccess { toast(if (blocking) "Pi-hole resumed" else "Pi-hole paused 5m") }
                                .onFailure { toast("Error: ${it.message}") }
                        }
                    },
                )

                Tab.SERVICES -> ServicesScreen(
                    services = snapshot?.services.orEmpty(),
                    pinnedNames = pinnedServices,
                    onTogglePin = { name ->
                        pinnedServices = store.togglePinnedService(name)
                    },
                    onSelect = { s ->
                        selectedService = s
                        loadLogsFor(s)
                    },
                )

                Tab.APPS -> AppsScreen(
                    apps = snapshot?.services.orEmpty().filter { it.link != null },
                    baseUrl = baseUrl,
                    isTunnel = route == RouteKind.TUNNEL,
                    imageLoader = svgImageLoader,
                    onOpen = { url ->
                        CustomTabsIntent.Builder().build().launchUrl(ctx, Uri.parse(url))
                    },
                )

                Tab.TOOLS -> ToolsScreen(
                    store = store,
                    client = client,
                    snapshot = snapshot,
                    accent = accent,
                    readOnly = route.readOnly,
                    onToast = ::toast,
                    onPower = { action ->
                        onBiometricPower(action) {
                            scope.launch {
                                runCatching { client.systemPower(action) }
                                    .onSuccess { toast("Scheduled $action") }
                                    .onFailure { toast("Error: ${it.message}") }
                            }
                        }
                    },
                )
            }
        }
    }

    selectedService?.let { svc ->
        ServiceControlSheet(
            service = svc,
            isPinned = svc.name in pinnedServices,
            logsText = logsText,
            loadingLogs = loadingLogs,
            readOnly = route.readOnly,
            onTogglePin = { pinnedServices = store.togglePinnedService(svc.name) },
            onDismiss = { selectedService = null },
            onRefreshLogs = { loadLogsFor(svc) },
            onAction = { action ->
                scope.launch {
                    runCatching { client.controlService(svc.unit, action) }
                        .onSuccess {
                            toast("${svc.unit}: $action ok")
                            delay(500)
                            loadLogsFor(svc)
                        }
                        .onFailure { toast("Error: ${it.message}") }
                }
            },
        )
    }

    if (showSettings) {
        SettingsDialog(
            initial = config,
            onDismiss = { showSettings = false },
            onSave = {
                onConfigChanged(it)
                showSettings = false
                reconnectTick++
                ServerMonitorWorker.runNow(ctx)
                toast("Settings saved")
            },
        )
    }
}

@Composable
private fun HomeScreen(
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
) {
    val sys = snapshot?.system
    val alarm = snapshot?.lanAlarm
    val ph = snapshot?.extras?.pihole
    val svcs = snapshot?.services.orEmpty()
    val failing = svcs.filter { it.active != "active" }
    val activeCount = svcs.size - failing.size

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
            val allHealthy = snapshot != null && failing.isEmpty() && alarm?.state != "down" && alarm?.state != "slow"
            val dotColor = when {
                snapshot == null -> TextSecondary
                allHealthy -> accent.color
                alarm?.state == "down" -> Coral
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
                        MetaPill("Services", if (svcs.isNotEmpty()) "$activeCount/${svcs.size}" else "—")
                        if (sys?.load?.isNotEmpty() == true) {
                            MetaPill("Load", "%.2f".format(sys.load[0]))
                        }
                    }
                }
            }
        }

        // 2x2 Bento Telemetry Gauges
        item {
            val cpuPct = (sys?.cpuPercent ?: 0.0).coerceIn(0.0, 100.0)
            val memPct = if ((sys?.memTotal ?: 0L) > 0L) (sys!!.memUsed * 100.0 / sys.memTotal).coerceIn(0.0, 100.0) else 0.0
            val diskPct = if ((sys?.diskTotal ?: 0L) > 0L) (sys!!.diskUsed * 100.0 / sys.diskTotal).coerceIn(0.0, 100.0) else 0.0
            val tempC = sys?.tempC
            val tempColor = when {
                tempC == null -> TextSecondary
                tempC >= 80 -> Coral
                tempC >= 65 -> Amber
                else -> accent.color
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GaugeCard("CPU", "${"%.1f".format(cpuPct)}%", "${sys?.cores ?: 4} cores", (cpuPct / 100.0).toFloat(), accent.color, Icons.Default.Memory, Modifier.weight(1f))
                    GaugeCard("Memory", "${"%.0f".format(memPct)}%", "${formatBytes(sys?.memUsed)} / ${formatBytes(sys?.memTotal)}", (memPct / 100.0).toFloat(), Sky, Icons.Default.Storage, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GaugeCard("CPU Temp", tempC?.let { "${"%.1f".format(it)}°C" } ?: "—", if (tempC != null && tempC < 65) "Normal" else if (tempC != null && tempC < 80) "Warm" else if (tempC != null) "Hot" else "—", ((tempC ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), tempColor, Icons.Default.DeviceThermostat, Modifier.weight(1f))
                    GaugeCard("Storage", "${"%.0f".format(diskPct)}%", "${formatBytes(sys?.diskUsed)} / ${formatBytes(sys?.diskTotal)}", (diskPct / 100.0).toFloat(), Violet, Icons.Default.SdStorage, Modifier.weight(1f))
                }
            }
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

                    Surface(shape = RoundedCornerShape(14.dp), color = SurfaceElevated, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            val phOn = ph?.blocking == "enabled"
                            Icon(if (phOn) Icons.Default.Shield else Icons.Default.GppMaybe, contentDescription = null, tint = if (phOn) accent.color else Amber, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Pi-hole DNS", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(ph?.let { "${"%.1f".format(it.percent)}% blocked • ${it.queries} queries" } ?: "Loading…", fontSize = 11.sp, color = TextSecondary)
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
        val pinned = svcs.filter { it.name in pinnedNames }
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
) {
    Surface(shape = RoundedCornerShape(18.dp), color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle), modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(title, fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
            }
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(sub, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = accent,
                trackColor = SurfaceElevated,
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
            )
        }
    }
}

@Composable
private fun ServiceRowCard(
    s: ServiceItem,
    isPinned: Boolean,
    onTogglePin: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val isUp = s.active == "active"
    val dotColor = if (isUp) Emerald else Coral
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, if (isUp) BorderSubtle else Coral.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
            Column(Modifier.weight(1f)) {
                Text(s.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.unit, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = TextSecondary)
                    s.port?.let { Text(":$it", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Sky) }
                    if ((s.memory ?: 0L) > 0L) Text("• ${formatBytes(s.memory)}", fontSize = 11.sp, color = TextSecondary)
                }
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
                Text(s.active, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = dotColor, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

@Composable
private fun ServicesScreen(
    services: List<ServiceItem>,
    pinnedNames: Set<String>,
    onTogglePin: (String) -> Unit,
    onSelect: (ServiceItem) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    val cats = listOf("All", "Web apps", "ATEN", "Network", "Infra")
    val filtered = services.filter {
        (category == "All" || it.group == category) &&
            (query.isBlank() || it.name.contains(query, true) || it.unit.contains(query, true) || it.desc.contains(query, true))
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search ${services.size} services…", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cats.forEach { c ->
                val cnt = if (c == "All") services.size else services.count { it.group == c }
                FilterChip(selected = category == c, onClick = { category = c }, label = { Text("$c ($cnt)", fontSize = 12.sp) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.fillMaxSize()) {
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
}

private fun fallbackIconForApp(name: String): ImageVector {
    val n = name.lowercase()
    return when {
        "speed" in n -> Icons.Default.Speed
        "music" in n || "cast" in n -> Icons.Default.MusicNote
        "game" in n || "minecraft" in n || "tagisan" in n || "mvpinks" in n -> Icons.Default.SportsEsports
        "nas" in n || "file" in n || "alist" in n || "sync" in n -> Icons.Default.Folder
        "hole" in n || "dns" in n -> Icons.Default.Shield
        "monitor" in n || "kuma" in n -> Icons.Default.MonitorHeart
        "finance" in n || "budget" in n -> Icons.Default.AccountBalanceWallet
        "exam" in n || "career" in n -> Icons.Default.School
        "conclave" in n || "chat" in n -> Icons.Default.Forum
        "vers" in n -> Icons.Default.LocalHospital
        else -> Icons.Default.Language
    }
}

@Composable
private fun AppsScreen(
    apps: List<ServiceItem>,
    baseUrl: String,
    isTunnel: Boolean,
    imageLoader: ImageLoader,
    onOpen: (String) -> Unit,
) {
    val ctx = LocalContext.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(apps, key = { "${it.name}-${it.unit}" }) { app ->
            val url = app.link?.resolveUrl(baseUrl, isTunnel) ?: baseUrl
            val iconUrl = app.resolveIconUrl(baseUrl)
            val isUp = app.active == "active" && app.portOpen != false
            Surface(
                onClick = { onOpen(url) },
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth().height(128.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(SurfaceElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (iconUrl != null) {
                                SubcomposeAsyncImage(
                                    model = ImageRequest.Builder(ctx).data(iconUrl).crossfade(true).build(),
                                    imageLoader = imageLoader,
                                    contentDescription = app.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(28.dp),
                                    error = {
                                        Icon(fallbackIconForApp(app.name), contentDescription = null, tint = Sky, modifier = Modifier.size(22.dp))
                                    },
                                    loading = {
                                        Icon(fallbackIconForApp(app.name), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                                    },
                                )
                            } else {
                                Icon(fallbackIconForApp(app.name), contentDescription = null, tint = Sky, modifier = Modifier.size(22.dp))
                            }
                        }
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (isUp) Emerald else Coral))
                    }
                    Column {
                        Text(app.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(app.desc, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsScreen(
    store: ConnectionStore,
    client: HubApiClient,
    snapshot: HubSnapshot?,
    accent: AccentPreset,
    readOnly: Boolean,
    onToast: (String) -> Unit,
    onPower: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SpeedtestResult?>(null) }
    var monitorOn by remember { mutableStateOf(store.isMonitorEnabled()) }
    var pingTick by remember { mutableIntStateOf(0) }
    val lastState = remember(snapshot?.generatedAt, pingTick) {
        if (snapshot != null) {
            if (snapshot.lanAlarm?.state in setOf("slow", "down")) "slow" else "up"
        } else {
            store.getLastServerState().ifBlank { "unknown" }
        }
    }
    val lastTime = remember(snapshot?.generatedAt, pingTick) {
        val ms = store.getLastCheckTimeMs()
        if (ms > 0L) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms)) else "now"
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().padding(vertical = 12.dp).verticalScroll(rememberScrollState()),
    ) {
        Surface(shape = RoundedCornerShape(20.dp), color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Outage Monitor", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    val stColor = when (lastState) {
                        "up" -> accent.color
                        "slow" -> Amber
                        "down" -> Coral
                        else -> TextSecondary
                    }
                    Surface(shape = RoundedCornerShape(999.dp), color = stColor.copy(alpha = 0.16f)) {
                        Text("${lastState.uppercase()} • $lastTime", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = stColor, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                    }
                }
                Text("Pings your server every 15 min in background. Notifies on outage, recovery, or degraded LAN.", fontSize = 12.sp, color = TextSecondary)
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
                            runCatching { client.runQuickSpeedtest() }
                                .onSuccess { result = it }
                                .onFailure { onToast("Speedtest failed: ${it.message}") }
                            running = false
                        }
                    },
                ) { Text(if (running) "Testing throughput…" else "Run Quick Speedtest", fontWeight = FontWeight.SemiBold) }
            }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServiceControlSheet(
    service: ServiceItem,
    isPinned: Boolean,
    logsText: String,
    loadingLogs: Boolean,
    readOnly: Boolean,
    onTogglePin: () -> Unit,
    onDismiss: () -> Unit,
    onRefreshLogs: () -> Unit,
    onAction: (String) -> Unit,
) {
    val isProtected = service.unit in STOP_BLOCKED_UNITS
    var confirmAction by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SurfaceDark) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(service.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("${service.unit} • ${service.group} • ${service.active}/${service.sub}", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = TextSecondary)
                }
                IconButton(onClick = onTogglePin) {
                    Icon(if (isPinned) Icons.Default.Star else Icons.Default.StarOutline, contentDescription = "Pin", tint = if (isPinned) Amber else TextSecondary)
                }
            }
            Spacer(Modifier.height(12.dp))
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("journalctl logs", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onRefreshLogs, enabled = !loadingLogs) { Text(if (loadingLogs) "Loading…" else "Refresh") }
            }
            Surface(color = BgDark, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, BorderSubtle), modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 300.dp)) {
                Text(logsText, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp, color = Color(0xFFD4D4D8), modifier = Modifier.padding(12.dp).verticalScroll(rememberScrollState()))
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

@Composable
private fun SettingsDialog(
    initial: ConnectionConfig,
    onDismiss: () -> Unit,
    onSave: (ConnectionConfig) -> Unit,
) {
    var name by remember { mutableStateOf(initial.serverName) }
    var lan by remember { mutableStateOf(initial.lanUrl) }
    var ts by remember { mutableStateOf(initial.tailscaleUrl) }
    var tunnel by remember { mutableStateOf(initial.tunnelUrl) }
    var token by remember { mutableStateOf(initial.bearerToken) }
    var accentKey by remember { mutableStateOf(initial.accentKey) }

    AlertDialog(
        containerColor = SurfaceDark,
        onDismissRequest = onDismiss,
        title = { Text("NodePulse Settings", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Server Display Name") }, placeholder = { Text("e.g. M700 Homelab") }, singleLine = true)
                OutlinedTextField(lan, { lan = it }, label = { Text("LAN URL") }, placeholder = { Text("http://192.168.1.10") }, singleLine = true)
                OutlinedTextField(ts, { ts = it }, label = { Text("Tailscale URL") }, placeholder = { Text("http://100.x.y.z") }, singleLine = true)
                OutlinedTextField(tunnel, { tunnel = it }, label = { Text("Cloudflare Tunnel URL (RO)") }, placeholder = { Text("https://pulse.example.com") }, singleLine = true)
                OutlinedTextField(token, { token = it }, label = { Text("Bearer Token") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                Spacer(Modifier.height(4.dp))
                Text("Accent Color", fontSize = 12.sp, color = TextSecondary, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccentPreset.entries.forEach { preset ->
                        val selected = accentKey == preset.key
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(preset.color)
                                .then(if (selected) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier)
                                .clickable { accentKey = preset.key },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(ConnectionConfig(name, lan, ts, tunnel, token, accentKey)) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
