package site.atensystems.m700hub.data

/** One reading at time [t] (epoch milliseconds). A null value is a gap. */
data class Sample(val t: Long, val v: Double?)

data class SeriesStats(val current: Double?, val min: Double?, val avg: Double?, val max: Double?)

fun seriesStats(samples: List<Sample>): SeriesStats {
    val values = samples.mapNotNull { it.v }
    return SeriesStats(
        current = samples.lastOrNull()?.v,
        min = values.minOrNull(),
        avg = if (values.isEmpty()) null else values.average(),
        max = values.maxOrNull(),
    )
}

/** Samples within [windowMs] of the newest sample, so the phone clock does not matter. */
fun lastWindow(samples: List<Sample>, windowMs: Long): List<Sample> {
    val end = samples.lastOrNull()?.t ?: return emptyList()
    return samples.filter { it.t > end - windowMs }
}

/** Longest spacing still drawn as a continuous line: 2.5 times the median spacing. */
fun gapThresholdMs(samples: List<Sample>): Long {
    val steps = samples.zipWithNext { a, b -> b.t - a.t }.filter { it > 0 }.sorted()
    return if (steps.isEmpty()) Long.MAX_VALUE else steps[steps.size / 2] * 5 / 2
}

/** Splits at null values and at pauses longer than [maxGapMs]. */
fun segments(samples: List<Sample>, maxGapMs: Long): List<List<Sample>> {
    val out = mutableListOf<List<Sample>>()
    var current = mutableListOf<Sample>()
    var lastT = 0L
    for (s in samples) {
        if (s.v == null || (current.isNotEmpty() && s.t - lastT > maxGapMs)) {
            if (current.isNotEmpty()) out.add(current)
            current = mutableListOf()
        }
        if (s.v != null) {
            current.add(s)
            lastT = s.t
        }
    }
    if (current.isNotEmpty()) out.add(current)
    return out
}

/** Averages samples into time buckets of [bucketMs]. Input must contain no nulls. */
fun downsample(segment: List<Sample>, bucketMs: Long): List<Sample> {
    if (bucketMs <= 0L || segment.size < 2) return segment
    val start = segment.first().t
    return segment.groupBy { (it.t - start) / bucketMs }.values.map { bucket ->
        Sample(bucket.map { it.t }.average().toLong(), bucket.mapNotNull { it.v }.average())
    }
}

/** Reading closest to time [t], or null when none lies within [maxDistanceMs]. */
fun nearestSample(samples: List<Sample>, t: Long, maxDistanceMs: Long): Sample? =
    samples.filter { it.v != null }
        .minByOrNull { kotlin.math.abs(it.t - t) }
        ?.takeIf { kotlin.math.abs(it.t - t) <= maxDistanceMs }

const val ISSUES_FILTER = "Issues"

fun filterServices(services: List<ServiceItem>, category: String, query: String): List<ServiceItem> =
    services.filter {
        val inCategory = when (category) {
            "All" -> true
            ISSUES_FILTER -> it.isFault
            else -> it.group == category
        }
        inCategory && (query.isBlank() || it.name.contains(query, true) || it.unit.contains(query, true) || it.desc.contains(query, true))
    }

enum class ProcessSort(val label: String) { CPU("CPU"), MEMORY("Memory") }

fun filterProcesses(list: List<ProcessItem>, query: String, sort: ProcessSort): List<ProcessItem> {
    val matching = list.filter {
        query.isBlank() || it.name.contains(query, true) || it.cmd.contains(query, true) ||
            it.user.contains(query, true) || it.pid.toString() == query.trim()
    }
    return when (sort) {
        ProcessSort.CPU -> matching.sortedByDescending { it.cpu ?: -1.0 }
        ProcessSort.MEMORY -> matching.sortedByDescending { it.rss ?: -1L }
    }.distinctBy { it.pid }
}

val ServiceItem.isOnline: Boolean get() = active == "active" && portOpen != false

val ServiceItem.statusLabel: String
    get() = when {
        standby -> "Standby"
        isOnline -> "Online"
        active == "active" -> "Port closed"
        else -> active.replaceFirstChar { it.uppercase() }
    }

enum class AppFilter(val label: String) { ALL("All"), ONLINE("Online"), PUBLIC("Public") }

fun filterApps(apps: List<ServiceItem>, filter: AppFilter, query: String): List<ServiceItem> =
    apps.filter {
        val pass = when (filter) {
            AppFilter.ALL -> true
            AppFilter.ONLINE -> it.isOnline
            AppFilter.PUBLIC -> !it.link?.public.isNullOrBlank()
        }
        pass && (query.isBlank() || it.name.contains(query, true) || it.desc.contains(query, true))
    }

/** Address of the service on the local network, or null when it only has an external link. */
fun ServiceLink.localUrl(baseUrl: String): String? {
    if (baseUrl.isBlank()) return null
    if (!path.isNullOrBlank()) return "$baseUrl$path"
    if (port != null) return resolveUrl(baseUrl, isTunnel = false)
    return url?.takeIf { it.isNotBlank() && it != public }
}
