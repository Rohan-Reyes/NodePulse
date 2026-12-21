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
)

@Serializable
data class SystemInfo(
    val hostname: String = "homelab",
    val model: String = "ThinkCentre M700",
    val distro: String = "",
    val kernel: String = "",
    @SerialName("cpu_percent") val cpuPercent: Double = 0.0,
    val cores: Int = 4,
    val load: List<Double> = emptyList(),
    @SerialName("mem_total") val memTotal: Long = 0L,
    @SerialName("mem_used") val memUsed: Long = 0L,
    @SerialName("disk_total") val diskTotal: Long = 0L,
    @SerialName("disk_used") val diskUsed: Long = 0L,
    @SerialName("nic_speed") val nicSpeed: String = "—",
    @SerialName("temp_c") val tempC: Double? = null,
    @SerialName("uptime_s") val uptimeS: Double = 0.0,
    @SerialName("net_rx_bps") val netRxBps: Double? = 0.0,
    @SerialName("net_tx_bps") val netTxBps: Double? = 0.0,
)

@Serializable
data class ExtrasInfo(
    val pihole: PiHoleState? = null,
)

@Serializable
data class PiHoleState(
    val queries: Long = 0L,
    val blocked: Long = 0L,
    val percent: Double = 0.0,
    val blocking: String = "enabled",
)

@Serializable
data class LanAlarmState(
    val enabled: Boolean = true,
    val state: String = "ok",
    val carrier: Int = 1,
    val speed: Int? = null,
)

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
    val memory: Long? = 0L,
    @SerialName("cpu_percent") val cpuPercent: Double? = 0.0,
    @SerialName("uptime_s") val uptimeS: Double? = 0.0,
    val link: ServiceLink? = null,
)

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
