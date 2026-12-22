package site.atensystems.m700hub.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HubSnapshot(
    @SerialName("generated_at") val generatedAt: Double = 0.0,
    val system: SystemInfo = SystemInfo(),
    val extras: ExtrasInfo? = null,
    @SerialName("lan_alarm") val lanAlarm: LanAlarmState? = null,
    val services: List<ServiceItem> = emptyList(),
    val hardware: HardwareInfo? = null,
)

fun HubSnapshot.monitorState(): String = when {
    lanAlarm?.linkFault == true -> "slow"
    lanAlarm?.internetDown == true -> "offline"
    else -> "up"
}

@Serializable
data class SystemInfo(
    val hostname: String = "",
    val model: String = "",
    @SerialName("cpu_model") val cpuModel: String = "",
    val distro: String = "",
    val kernel: String = "",
    val arch: String = "",
    @SerialName("max_mhz") val maxMhz: Double? = null,
    @SerialName("cpu_percent") val cpuPercent: Double? = null,
    val cores: Int? = null,
    val load: List<Double> = emptyList(),
    @SerialName("mem_total") val memTotal: Long = 0L,
    @SerialName("mem_used") val memUsed: Long = 0L,
    @SerialName("mem_cached") val memCached: Long? = null,
    @SerialName("swap_total") val swapTotal: Long? = null,
    @SerialName("swap_used") val swapUsed: Long? = null,
    @SerialName("disk_total") val diskTotal: Long = 0L,
    @SerialName("disk_used") val diskUsed: Long = 0L,
    @SerialName("storage_tiers") val storageTiers: List<StorageTier> = emptyList(),
    val drives: List<DriveInfo> = emptyList(),
    @SerialName("docker_summary") val dockerSummary: List<DockerSummary> = emptyList(),
    @SerialName("nic_speed") val nicSpeed: String = "—",
    @SerialName("temp_c") val tempC: Double? = null,
    @SerialName("uptime_s") val uptimeS: Double = 0.0,
    @SerialName("net_rx_bps") val netRxBps: Double? = null,
    @SerialName("net_tx_bps") val netTxBps: Double? = null,
    @SerialName("net_rx_total") val netRxTotal: Long? = null,
    @SerialName("net_tx_total") val netTxTotal: Long? = null,
)

@Serializable
data class StorageTier(
    val label: String = "",
    val path: String = "",
    val total: Long = 0L,
    val used: Long = 0L,
    val free: Long? = null,
)

@Serializable
data class DriveInfo(
    val dev: String = "",
    val model: String = "",
    val serial: String = "",
    val kind: String = "",
    val capacity: Long? = null,
    val passed: Boolean? = null,
    @SerialName("temp_c") val tempC: Double? = null,
    @SerialName("power_on_hours") val powerOnHours: Double? = null,
    @SerialName("wear_remaining_pct") val wearRemainingPct: Double? = null,
    val reallocated: Long? = null,
    val pending: Long? = null,
    @SerialName("tbw_gb") val tbwGb: Double? = null,
)

@Serializable
data class DockerSummary(
    val name: String = "",
    val healthy: Boolean? = null,
    val status: String = "",
)

@Serializable
data class HardwareInfo(
    val pmic: PowerNow? = null,
    val energy: EnergyInfo? = null,
)

@Serializable
data class PowerNow(
    val watts: Double? = null,
    @SerialName("est_wall_w") val estWallW: Double? = null,
)

@Serializable
data class EnergyInfo(
    val kwh: Double? = null,
    val since: Double? = null, // epoch milliseconds
    @SerialName("min_w") val minW: Double? = null,
    @SerialName("avg_w") val avgW: Double? = null,
    @SerialName("peak_w") val peakW: Double? = null,
    @SerialName("peak_ts") val peakTs: Double? = null,
    @SerialName("avg_24h_w") val avg24hW: Double? = null,
    @SerialName("peak_24h_w") val peak24hW: Double? = null,
    @SerialName("daily_kwh") val dailyKwh: Double? = null,
    @SerialName("daily_cost") val dailyCost: Double? = null,
    @SerialName("monthly_kwh") val monthlyKwh: Double? = null,
    @SerialName("monthly_cost") val monthlyCost: Double? = null,
    @SerialName("yearly_kwh") val yearlyKwh: Double? = null,
    @SerialName("yearly_cost") val yearlyCost: Double? = null,
    @SerialName("wall_monthly_kwh") val wallMonthlyKwh: Double? = null,
    @SerialName("wall_monthly_cost") val wallMonthlyCost: Double? = null,
    val currency: String = "",
    @SerialName("cost_per_kwh") val costPerKwh: Double? = null,
)

@Serializable
data class ExtrasInfo(
    val pihole: PiHoleState? = null,
    val visitors: Map<String, VisitorStats>? = null, // keyed by port
    @SerialName("app_users") val appUsers: AppUsers? = null,
    @SerialName("app_downloads") val appDownloads: AppDownloads? = null,
)

@Serializable
data class VisitorStats(
    @SerialName("unique_visitors") val uniqueVisitors: Long? = null,
    @SerialName("total_views") val totalViews: Long? = null,
    @SerialName("today_visitors") val todayVisitors: Long? = null,
    @SerialName("today_views") val todayViews: Long? = null,
)

@Serializable
data class AppUsers(
    @SerialName("total_users") val totalUsers: Long? = null,
    @SerialName("active_24h") val active24h: Long? = null,
)

@Serializable
data class AppDownloads(
    @SerialName("site_clicks") val siteClicks: Long? = null,
    @SerialName("site_unique") val siteUnique: Long? = null,
    @SerialName("site_today") val siteToday: Long? = null,
    @SerialName("site_today_unique") val siteTodayUnique: Long? = null,
    @SerialName("github_total") val githubTotal: Long? = null,
    @SerialName("github_latest") val githubLatest: Long? = null,
    @SerialName("latest_tag") val latestTag: String? = null,
)

@Serializable
data class PiHoleState(
    val queries: Long? = null,
    val blocked: Long? = null,
    val percent: Double? = null,
    val domains: Long? = null,
    val clients: Int? = null,
    val blocking: String = "enabled",
    val timer: Double? = null,
)

@Serializable
data class LanAlarmState(
    val enabled: Boolean = true,
    val state: String = "ok",
    val carrier: Int = 1,
    val speed: Int? = null,
    val internet: Boolean? = null, // null: unknown (alarm service not running)
    val quiet: Boolean = false,
    @SerialName("quiet_start") val quietStart: String? = null,
    @SerialName("quiet_end") val quietEnd: String? = null,
) {
    val linkFault: Boolean get() = state == "slow" || state == "down"
    val internetDown: Boolean get() = internet == false
}

@Serializable
data class ServiceLink(
    val port: Int? = null,
    val path: String? = null,
    val url: String? = null,
    val public: String? = null,
)

@Serializable
data class ServiceItem(
    val group: String = "",
    val unit: String = "",
    val name: String = "",
    val desc: String = "",
    val active: String = "unknown",
    val sub: String = "",
    val port: Int? = null,
    @SerialName("port_open") val portOpen: Boolean? = null,
    val pid: Long? = null,
    val memory: Long? = null,
    @SerialName("cpu_percent") val cpuPercent: Double? = null,
    @SerialName("uptime_s") val uptimeS: Double? = null,
    val restarts: Int? = null,
    val availability: Double? = null,
    val link: ServiceLink? = null,
    val standby: Boolean = false, // stopped on purpose, e.g. TV services while the TV is off
) {
    val isFault: Boolean get() = active != "active" && !standby
}

@Serializable
data class LogsResponse(
    val unit: String = "",
    val lines: Int = 0,
    val output: String = "",
)

@Serializable
data class SpeedtestResult(
    val pingMs: Double = 0.0,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
)

val STOP_BLOCKED_UNITS = setOf(
    "ssh", "sshd", "tailscaled", "nginx", "pi-hub-status", "networking", "systemd-networkd",
)

val APP_ICON_PATHS = mapOf(
    "M700 Speedtest" to "/app-icons/m700-speedtest.svg",
    "Filestash Office" to "/app-icons/filestash.svg",
    "Homelab NAS" to "/app-icons/homelab-nas.svg",
    "Syncthing" to "/app-icons/syncthing.png",
    "Uptime Kuma" to "/app-icons/uptime-kuma.svg",
    "Pi-hole" to "/app-icons/pi-hole.png",
    "CasaOS" to "/app-icons/casaos.png",
    "AList" to "/app-icons/alist.svg",
    "MySpeed" to "/app-icons/myspeed.png",
    "OptimAIze" to "/app-icons/optimaize.svg",
    "Hyper120" to "/app-icons/hyper120.svg",
    "Hyper120 Dashboard" to "/app-icons/hyper120.svg",
    "Conclave" to "/app-icons/conclave.svg",
    "My Finance" to "/app-icons/my-finance.svg",
    "Career Radar" to "/app-icons/career-radar.svg",
    "MVPINKS Server Panel" to "/app-icons/mvpinks.png",
    "ATEN Production" to "/app-icons/aten-prod.png",
    "ATEN Staging" to "/app-icons/aten-staging.png",
)

fun ServiceItem.resolveIconUrl(baseUrl: String): String? {
    if (baseUrl.isBlank()) return null
    val path = APP_ICON_PATHS[name] ?: return null
    return "$baseUrl$path"
}

fun ServiceLink.resolveUrl(baseUrl: String, isTunnel: Boolean): String {
    if (isTunnel && !public.isNullOrBlank()) return public
    if (!path.isNullOrBlank()) return "$baseUrl$path"
    if (port != null) {
        val host = baseUrl.substringAfter("://").substringBefore("/").substringBefore(":")
        return "http://$host:$port/"
    }
    if (!url.isNullOrBlank()) return url
    if (!public.isNullOrBlank()) return public
    return baseUrl
}

fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024.0 && i < units.lastIndex) {
        v /= 1024.0
        i++
    }
    return if (v >= 10 || i == 0) "%.0f %s".format(v, units[i]) else "%.1f %s".format(v, units[i])
}

fun formatUptime(sec: Double?): String {
    if (sec == null || sec <= 0.0) return "—"
    val total = sec.toLong()
    val d = total / 86400
    val h = (total % 86400) / 3600
    val m = (total % 3600) / 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m"
    }
}
