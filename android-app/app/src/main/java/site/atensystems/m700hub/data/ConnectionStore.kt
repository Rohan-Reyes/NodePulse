package site.atensystems.m700hub.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class RouteKind(val label: String, val readOnly: Boolean) {
    LAN("LAN", false),
    TAILSCALE("Tailscale", false),
    TUNNEL("Tunnel (RO)", true),
    OFFLINE("Offline", true),
}

/** Which configured URL to use. Auto tries LAN, then Tailscale, then Tunnel. */
enum class RouteMode(val key: String, val label: String) {
    AUTO("auto", "Auto"),
    LAN("lan", "LAN"),
    TAILSCALE("tailscale", "Tailscale"),
    TUNNEL("tunnel", "Tunnel");

    companion object {
        fun fromKey(key: String?): RouteMode = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

fun routeCandidates(config: ConnectionConfig, mode: RouteMode): List<Pair<RouteKind, String>> =
    listOf(
        Triple(RouteMode.LAN, RouteKind.LAN, config.lanUrl),
        Triple(RouteMode.TAILSCALE, RouteKind.TAILSCALE, config.tailscaleUrl),
        Triple(RouteMode.TUNNEL, RouteKind.TUNNEL, config.tunnelUrl),
    )
        .filter { (m, _, url) -> url.isNotBlank() && (mode == RouteMode.AUTO || mode == m) }
        .map { (_, kind, url) -> kind to url }

data class ConnectionConfig(
    val serverName: String = "NodePulse",
    val lanUrl: String = "",
    val tailscaleUrl: String = "",
    val tunnelUrl: String = "",
    val bearerToken: String = "",
    val accentKey: String = "emerald",
)

class ConnectionStore(context: Context) {
    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "m700_hub_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (_: Exception) {
        context.getSharedPreferences("m700_hub_fallback_prefs", Context.MODE_PRIVATE)
    }

    fun load(): ConnectionConfig = ConnectionConfig(
        serverName = prefs.getString(KEY_SERVER_NAME, "NodePulse")?.ifBlank { "NodePulse" } ?: "NodePulse",
        lanUrl = prefs.getString(KEY_LAN, "") ?: "",
        tailscaleUrl = prefs.getString(KEY_TS, "") ?: "",
        tunnelUrl = prefs.getString(KEY_TUNNEL, "") ?: "",
        bearerToken = prefs.getString(KEY_TOKEN, "") ?: "",
        accentKey = prefs.getString(KEY_ACCENT, "emerald") ?: "emerald",
    )

    fun save(config: ConnectionConfig) {
        prefs.edit()
            .putString(KEY_SERVER_NAME, config.serverName.trim().ifBlank { "NodePulse" })
            .putString(KEY_LAN, config.lanUrl.trim().trimEnd('/'))
            .putString(KEY_TS, config.tailscaleUrl.trim().trimEnd('/'))
            .putString(KEY_TUNNEL, config.tunnelUrl.trim().trimEnd('/'))
            .putString(KEY_TOKEN, config.bearerToken.trim())
            .putString(KEY_ACCENT, config.accentKey)
            .apply()
    }

    fun getRouteMode(): RouteMode = RouteMode.fromKey(prefs.getString(KEY_ROUTE_MODE, null))

    fun setRouteMode(mode: RouteMode) {
        prefs.edit().putString(KEY_ROUTE_MODE, mode.key).apply()
    }

    fun getPinnedServices(): Set<String> =
        prefs.getStringSet(KEY_PINNED, emptySet())?.toSet() ?: emptySet()

    fun togglePinnedService(name: String): Set<String> {
        val next = getPinnedServices().toMutableSet()
        if (!next.add(name)) next.remove(name)
        prefs.edit().putStringSet(KEY_PINNED, next).apply()
        return next
    }

    fun isMonitorEnabled(): Boolean = prefs.getBoolean(KEY_MONITOR_ENABLED, true)

    fun setMonitorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MONITOR_ENABLED, enabled).apply()
    }

    fun getLastServerState(): String = prefs.getString(KEY_LAST_STATE, "") ?: ""

    fun getLastCheckTimeMs(): Long = prefs.getLong(KEY_LAST_CHECK_MS, 0L)

    fun recordMonitorResult(state: String) {
        prefs.edit()
            .putString(KEY_LAST_STATE, state)
            .putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis())
            .apply()
    }

    companion object {
        private const val KEY_SERVER_NAME = "server_name"
        private const val KEY_LAN = "lan_url"
        private const val KEY_TS = "tailscale_url"
        private const val KEY_TUNNEL = "tunnel_url"
        private const val KEY_TOKEN = "bearer_token"
        private const val KEY_ACCENT = "accent_key"
        private const val KEY_ROUTE_MODE = "route_mode"
        private const val KEY_PINNED = "pinned_services"
        private const val KEY_MONITOR_ENABLED = "monitor_enabled"
        private const val KEY_LAST_STATE = "last_server_state"
        private const val KEY_LAST_CHECK_MS = "last_check_ms"
    }
}
