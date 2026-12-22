package site.atensystems.m700hub.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import site.atensystems.m700hub.data.*
import site.atensystems.m700hub.ui.theme.*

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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppsScreen(
    apps: List<ServiceItem>,
    baseUrl: String,
    localBaseUrl: String,
    isTunnel: Boolean,
    imageLoader: ImageLoader,
    onOpen: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
    val shown = filterApps(apps, filter, query).distinctBy { "${it.name}-${it.unit}" }

    Column(Modifier.fillMaxSize()) {
        SearchField(query, { query = it }, "Search ${apps.size} apps…", Modifier.padding(top = 10.dp, bottom = 8.dp))
        ChipRow(AppFilter.entries, filter, { "${it.label} (${filterApps(apps, it, "").size})" }, { filter = it })
        if (shown.isEmpty()) {
            Text("No matching apps", fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(vertical = 8.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(shown, key = { "${it.name}-${it.unit}" }) { app ->
                val url = app.link?.resolveUrl(baseUrl, isTunnel) ?: baseUrl
                val lanLink = app.link?.localUrl(localBaseUrl)
                val publicLink = app.link?.public?.takeIf { it.isNotBlank() }
                var menu by remember { mutableStateOf(false) }
                val iconUrl = app.resolveIconUrl(baseUrl)
                val statusColor = if (app.isOnline) Emerald else if (app.standby) TextSecondary else Coral
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth().height(142.dp),
                ) {
                    Column(
                        Modifier.combinedClickable(onClick = { onOpen(url) }, onLongClick = { menu = true }).padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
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
                            StatusDot(statusColor)
                        }
                        Column {
                            Text(app.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.desc, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.statusLabel, fontSize = 11.sp, color = statusColor)
                        }
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Open LAN link") },
                            enabled = lanLink != null,
                            onClick = { menu = false; lanLink?.let(onOpen) },
                        )
                        DropdownMenuItem(
                            text = { Text("Open public link") },
                            enabled = publicLink != null,
                            onClick = { menu = false; publicLink?.let(onOpen) },
                        )
                    }
                }
            }
        }
    }
}
