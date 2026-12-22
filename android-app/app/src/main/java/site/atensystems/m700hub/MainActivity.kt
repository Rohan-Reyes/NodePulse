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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil.ImageLoader
import coil.decode.SvgDecoder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.monitor.ServerMonitorWorker
import site.atensystems.m700hub.ui.*
import site.atensystems.m700hub.ui.theme.*
import site.atensystems.m700hub.widget.WidgetRepo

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

    /** Alarm, Pi-hole or accent may have changed in the app: bring the widgets up to date. */
    override fun onStop() {
        super.onStop()
        WidgetRepo.refreshInBackground(applicationContext)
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
    MONITOR("Monitor", Icons.Default.Timeline),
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
    val screenState = rememberSaveableStateHolder()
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
    var logLines by remember { mutableIntStateOf(100) }
    var logJob by remember { mutableStateOf<Job?>(null) }
    var live by remember { mutableStateOf(emptyList<LiveReading>()) }
    var liveSource by remember { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    var reconnectTick by remember { mutableIntStateOf(0) }
    var pinnedServices by remember { mutableStateOf(store.getPinnedServices()) }

    val hasAnyUrl = config.lanUrl.isNotBlank() || config.tailscaleUrl.isNotBlank() || config.tunnelUrl.isNotBlank()
    val hasToken = config.bearerToken.isNotBlank()

    // The stream runs only while the app is in the foreground; returning re-checks the route.
    LaunchedEffect(lifecycleOwner, config.lanUrl, config.tailscaleUrl, config.tunnelUrl, reconnectTick) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            fetchError = null
            isLiveStream = false
            if (!hasAnyUrl) {
                route = RouteKind.OFFLINE
                baseUrl = ""
                snapshot = null
                fetchError = "No server URL configured yet. Tap Settings to connect."
                return@repeatOnLifecycle
            }
            val (r, u) = client.resolveEndpoint()
            route = r
            baseUrl = u
            val source = listOf(config.lanUrl, config.tailscaleUrl, config.tunnelUrl).joinToString("|")
            if (source != liveSource) {
                liveSource = source
                live = emptyList()
                snapshot = null
            }
            if (r == RouteKind.OFFLINE) {
                val mode = store.getRouteMode()
                fetchError = if (mode == RouteMode.AUTO) {
                    "Unreachable on configured LAN, Tailscale, and Tunnel URLs"
                } else {
                    "${mode.label} route unreachable or not configured. Change the route mode in Tools."
                }
                return@repeatOnLifecycle
            }
            runCatching { client.fetchSnapshot(u) }
                .onSuccess {
                    snapshot = it
                    fetchError = null
                    val st = it.monitorState()
                    store.recordMonitorResult(st)
                }
                .onFailure { fetchError = it.message ?: "Failed to load status" }

            while (true) {
                val sseErr = runCatching {
                    client.streamSnapshots(u).collect { s ->
                        snapshot = s
                        isLiveStream = true
                        fetchError = null
                        val st = s.monitorState()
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
    }

    LaunchedEffect(snapshot?.generatedAt) {
        val s = snapshot ?: return@LaunchedEffect
        live = live.plus(s)
    }

    fun toast(msg: String) {
        scope.launch { snack.showSnackbar(msg) }
    }

    fun loadLogsFor(svc: ServiceItem) {
        logJob?.cancel()
        loadingLogs = true
        logsText = "Fetching journalctl…"
        logJob = scope.launch {
            logsText = attempt { client.fetchServiceLogs(svc.unit, logLines) }
                .getOrElse { "Error loading logs: ${it.message}" }
            loadingLogs = false
        }
    }

    fun openUrl(url: String) {
        runCatching { CustomTabsIntent.Builder().build().launchUrl(ctx, Uri.parse(url)) }
            .onFailure { toast("No app can open this link") }
    }

    // Base address for LAN links; on the tunnel route the current base is the public one.
    val localBaseUrl = if (route == RouteKind.TUNNEL) config.lanUrl.ifBlank { config.tailscaleUrl } else baseUrl

    Scaffold(
        containerColor = BgDark,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(painterResource(R.drawable.ic_nodepulse), contentDescription = null, modifier = Modifier.size(30.dp))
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
            // Keeps search text, filters and selected segments when switching tabs.
            screenState.SaveableStateProvider(tab.name) {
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
                                    .onSuccess { toast("Alarm ${if (it.enabled) "ON" else "OFF"}") }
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
                        live = live,
                        onOpenMonitor = { tab = Tab.MONITOR },
                        onPausePihole = { blocking ->
                            scope.launch {
                                runCatching { client.setPiHoleBlocking(blocking, if (blocking) null else 300) }
                                    .onSuccess { toast(if (blocking) "Pi-hole resumed" else "Pi-hole paused 5m") }
                                    .onFailure { toast("Error: ${it.message}") }
                            }
                        },
                    )

                    Tab.SERVICES -> ServicesScreen(
                        client = client,
                        baseUrl = baseUrl,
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
                        localBaseUrl = localBaseUrl,
                        isTunnel = route == RouteKind.TUNNEL,
                        imageLoader = svgImageLoader,
                        onOpen = ::openUrl,
                    )

                    Tab.MONITOR -> MonitorScreen(
                        client = client,
                        baseUrl = baseUrl,
                        snapshot = snapshot,
                        live = live,
                        accent = accent,
                    )

                    Tab.TOOLS -> ToolsScreen(
                        store = store,
                        client = client,
                        baseUrl = baseUrl,
                        snapshot = snapshot,
                        accent = accent,
                        readOnly = route.readOnly,
                        onRouteModeChanged = {
                            reconnectTick++
                            ServerMonitorWorker.runNow(ctx)
                        },
                        onOpen = ::openUrl,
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
    }

    selectedService?.let { selected ->
        // Follow live updates; fall back to the tapped copy if the service disappears.
        val svc = snapshot?.services?.firstOrNull { it.unit == selected.unit && it.name == selected.name } ?: selected
        val link = svc.link
        val publicUrl = link?.public?.takeIf { it.isNotBlank() }
        val openLink = link?.localUrl(localBaseUrl) ?: link?.url?.takeIf { it.isNotBlank() && it != publicUrl }
        ServiceControlSheet(
            service = svc,
            isPinned = svc.name in pinnedServices,
            logsText = logsText,
            loadingLogs = loadingLogs,
            logLines = logLines,
            visitors = svc.port?.let { snapshot?.extras?.visitors?.get(it.toString()) },
            openUrl = openLink,
            publicUrl = publicUrl,
            readOnly = route.readOnly,
            onTogglePin = { pinnedServices = store.togglePinnedService(svc.name) },
            onDismiss = { selectedService = null },
            onRefreshLogs = { loadLogsFor(svc) },
            onLogLines = {
                logLines = it
                loadLogsFor(svc)
            },
            onOpen = ::openUrl,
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
                OutlinedTextField(name, { name = it }, label = { Text("Server Display Name") }, placeholder = { Text("e.g. NodePulse") }, singleLine = true)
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
