package site.atensystems.m700hub.widget

import kotlinx.serialization.Serializable
import site.atensystems.m700hub.data.HubSnapshot
import site.atensystems.m700hub.data.RouteKind
import site.atensystems.m700hub.data.monitorState

enum class Health { OK, WARN, DOWN, UNKNOWN }

/** What the widgets draw. The last good reading is kept so an outage shows its age, not blanks. */
@Serializable
data class WidgetState(
    val online: Boolean = false,
    val route: String = "",
    val readOnly: Boolean = false,
    val checkedAt: Long = 0L, // last attempt, epoch ms
    val readAt: Long = 0L, // last successful reading, epoch ms
    val monitorState: String = "up",
    val linkDown: Boolean = false,
    val faults: List<String> = emptyList(),
    val servicesUp: Int = 0,
    val servicesTotal: Int = 0,
    val standby: Int = 0,
    val cpu: Double? = null,
    val tempC: Double? = null,
    val memPct: Double? = null,
    val diskPct: Double? = null,
    val rxBps: Double? = null,
    val txBps: Double? = null,
    val nic: String = "",
    val alarmOn: Boolean? = null,
    val quiet: Boolean = false,
    val piholeOn: Boolean? = null,
    val piholePct: Double? = null,
) {
    val health: Health
        get() = when {
            checkedAt == 0L -> Health.UNKNOWN
            !online || linkDown -> Health.DOWN
            monitorState != "up" || faults.isNotEmpty() -> Health.WARN
            else -> Health.OK
        }

    val headline: String
        get() = when {
            checkedAt == 0L -> "Connecting…"
            !online -> "Unreachable"
            linkDown -> "LAN down"
            monitorState == "slow" -> "LAN slow"
            monitorState == "offline" -> "No internet"
            faults.size == 1 -> "${faults.first()} down"
            faults.isNotEmpty() -> "${faults.size} services down"
            else -> "All healthy"
        }

    val canControl: Boolean get() = online && !readOnly
}

private fun percentOf(used: Long, total: Long): Double? = if (total > 0) used * 100.0 / total else null

fun HubSnapshot.toWidgetState(route: RouteKind, now: Long): WidgetState {
    val expected = services.filterNot { it.standby }
    val faults = expected.filter { it.isFault }
    return WidgetState(
        online = true,
        route = route.label,
        readOnly = route.readOnly,
        checkedAt = now,
        readAt = now,
        monitorState = monitorState(),
        linkDown = lanAlarm?.state == "down",
        faults = faults.map { it.name },
        servicesUp = expected.size - faults.size,
        servicesTotal = expected.size,
        standby = services.size - expected.size,
        cpu = system.cpuPercent,
        tempC = system.tempC,
        memPct = percentOf(system.memUsed, system.memTotal),
        diskPct = percentOf(system.diskUsed, system.diskTotal),
        rxBps = system.netRxBps,
        txBps = system.netTxBps,
        nic = system.nicSpeed,
        alarmOn = lanAlarm?.enabled,
        quiet = lanAlarm?.quiet == true,
        piholeOn = extras?.pihole?.let { it.blocking == "enabled" },
        piholePct = extras?.pihole?.percent,
    )
}

/** Keeps the last reading but marks the server unreachable. */
fun WidgetState.unreachable(now: Long): WidgetState = copy(online = false, checkedAt = now)
