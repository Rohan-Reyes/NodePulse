package site.atensystems.m700hub.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

@Serializable
data class ActivityResponse(
    val disk: DiskActivity? = null,
    val running: RunningInfo? = null,
    val processes: ProcessInfo? = null,
)

@Serializable
data class DiskActivity(
    val disks: List<DiskStat> = emptyList(),
    val history: List<JsonObject> = emptyList(), // {t, <dev>: [read_bps, write_bps]}
    @SerialName("sample_sec") val sampleSec: Double? = null,
) {
    /** Read plus write bytes per second over time for one disk; missing samples stay null. */
    fun throughput(dev: String): List<Sample> = history.mapNotNull { row ->
        val t = (row["t"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
        val pair = row[dev] as? JsonArray
        val values = pair?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }.orEmpty()
        Sample(t, if (values.isEmpty()) null else values.sum())
    }
}

@Serializable
data class DiskStat(
    val dev: String = "",
    val label: String = "",
    val model: String = "",
    val mounts: List<String> = emptyList(),
    @SerialName("read_bps") val readBps: Double? = null,
    @SerialName("write_bps") val writeBps: Double? = null,
    @SerialName("read_iops") val readIops: Double? = null,
    @SerialName("write_iops") val writeIops: Double? = null,
    @SerialName("busy_pct") val busyPct: Double? = null,
)

@Serializable
data class RunningInfo(
    val systemd: List<RunningUnit> = emptyList(),
    val failed: List<String> = emptyList(), // unit names
    val containers: List<ContainerInfo> = emptyList(),
)

@Serializable
data class RunningUnit(
    val unit: String = "",
    val desc: String = "",
    val pid: Long? = null,
    val memory: Long? = null,
    @SerialName("uptime_s") val uptimeS: Double? = null,
    val tracked: Boolean = false,
)

@Serializable
data class ContainerInfo(
    val name: String = "",
    val state: String = "",
    val status: String = "",
    val image: String = "",
    val ports: List<Int> = emptyList(),
) {
    val isOk: Boolean get() = state == "running" && !status.contains("unhealthy", ignoreCase = true)
}

@Serializable
data class ProcessInfo(
    val list: List<ProcessItem> = emptyList(),
    val total: Int? = null,
    val threads: Int? = null,
    val running: Int? = null,
    val cores: Int? = null,
)

@Serializable
data class ProcessItem(
    val pid: Long = 0L,
    val name: String = "",
    val cmd: String = "",
    val user: String = "",
    val state: String = "",
    val cpu: Double? = null,
    val rss: Long? = null,
    @SerialName("mem_pct") val memPct: Double? = null,
    val threads: Int? = null,
    @SerialName("age_s") val ageS: Double? = null,
)

@Serializable
data class HistoryResponse(val points: List<HistoryPoint> = emptyList())

@Serializable
data class HistoryPoint(
    val t: Long = 0L, // epoch milliseconds
    val cpu: Double? = null,
    val mem: Double? = null,
    val temp: Double? = null,
    val watts: Double? = null,
)

@Serializable
data class Hyper120Response(
    val range: String = "",
    @SerialName("bucket_sec") val bucketSec: Long? = null,
    val days: List<Hyper120Bucket> = emptyList(),
    val summary: Hyper120Summary? = null,
)

@Serializable
data class Hyper120Bucket(
    val t: Long = 0L,
    val date: String = "",
    @SerialName("new_users") val newUsers: Long? = null,
    @SerialName("total_users") val totalUsers: Long? = null,
    @SerialName("active_24h") val active24h: Long? = null,
)

@Serializable
data class Hyper120Summary(
    @SerialName("site_total") val siteTotal: Long? = null,
    @SerialName("gh_total") val ghTotal: Long? = null,
    @SerialName("total_users") val totalUsers: Long? = null,
    @SerialName("new_users_window") val newUsersWindow: Long? = null,
    @SerialName("new_users_today") val newUsersToday: Long? = null,
    @SerialName("active_24h") val active24h: Long? = null,
    val versions: List<Hyper120Version> = emptyList(),
)

@Serializable
data class Hyper120Version(
    val v: String = "",
    val total: Long? = null,
    @SerialName("active_24h") val active24h: Long? = null,
)

@Serializable
data class SpeedtestHistoryResponse(val history: List<SpeedtestRecord> = emptyList())

@Serializable
data class SpeedtestRecord(
    val id: String = "",
    val timestamp: String = "",
    val device: String = "",
    val connectionType: String = "",
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val pingMs: Double? = null,
    val jitterMs: Double? = null,
)
