package site.atensystems.m700hub.ui

import site.atensystems.m700hub.data.HubSnapshot

/** Recent readings from the live stream, kept in memory for the sparklines. */
internal data class LiveReading(
    val at: Double,
    val cpu: Double?,
    val memPct: Double?,
    val rx: Double?,
    val tx: Double?,
)

internal fun List<LiveReading>.plus(snapshot: HubSnapshot, limit: Int = 60): List<LiveReading> {
    if (lastOrNull()?.at == snapshot.generatedAt) return this
    val sys = snapshot.system
    val reading = LiveReading(
        at = snapshot.generatedAt,
        cpu = sys.cpuPercent,
        memPct = if (sys.memTotal > 0L) sys.memUsed * 100.0 / sys.memTotal else null,
        rx = sys.netRxBps,
        tx = sys.netTxBps,
    )
    return (this + reading).takeLast(limit)
}
