package site.atensystems.m700hub.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

class HubApiClient(private val store: ConnectionStore) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val http get() = sharedHttp
    private val sseHttp get() = sharedSseHttp

    @Volatile
    var activeRoute: RouteKind = RouteKind.OFFLINE
        private set

    @Volatile
    var activeBaseUrl: String = ""
        private set

    /**
     * Auto mode fails over LAN -> Tailscale -> Tunnel (read-only). A fixed mode only tries that URL.
     */
    suspend fun resolveEndpoint(): Pair<RouteKind, String> = withContext(Dispatchers.IO) {
        val cfg = store.load()
        val mode = store.getRouteMode()
        val candidates = routeCandidates(cfg, mode)
        for ((kind, url) in candidates) {
            if (probe("$url/hub-api/v2/meta")) {
                activeRoute = kind
                activeBaseUrl = url
                return@withContext kind to url
            }
        }
        activeRoute = RouteKind.OFFLINE
        val fallback = if (mode == RouteMode.AUTO) cfg.lanUrl else candidates.firstOrNull()?.second.orEmpty()
        activeBaseUrl = fallback
        RouteKind.OFFLINE to fallback
    }

    private fun probe(url: String): Boolean = try {
        val req = Request.Builder().url(url).get().build()
        http.newCall(req).execute().use { it.isSuccessful }
    } catch (_: Exception) {
        false
    }

    fun streamSnapshots(baseUrl: String): Flow<HubSnapshot> = callbackFlow {
        val req = Request.Builder()
            .url("$baseUrl/hub-api/v2/stream")
            .header("Accept", "text/event-stream")
            .build()
        val listener = object : EventSourceListener() {
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                if (type == "snapshot" || type == null) {
                    runCatching { json.decodeFromString<HubSnapshot>(data) }
                        .onSuccess { trySend(it) }
                }
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                close(t ?: IllegalStateException("SSE failure"))
            }
        }
        val es = EventSources.createFactory(sseHttp).newEventSource(req, listener)
        awaitClose { es.cancel() }
    }

    suspend fun fetchSnapshot(baseUrl: String = activeBaseUrl): HubSnapshot = withContext(Dispatchers.IO) {
        val url = baseUrl.ifBlank { resolveEndpoint().second }
        val req = Request.Builder().url("$url/hub-api/status").get().build()
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            json.decodeFromString(resp.body?.string() ?: "{}")
        }
    }

    suspend fun fetchActivity(baseUrl: String = activeBaseUrl): ActivityResponse =
        getJson(baseUrl, "/hub-api/activity")

    suspend fun fetchHistory(baseUrl: String = activeBaseUrl): HistoryResponse =
        getJson(baseUrl, "/hub-api/history")

    suspend fun fetchHyper120(range: String, baseUrl: String = activeBaseUrl): Hyper120Response =
        getJson(baseUrl, "/hub-api/hyper120-history?range=$range")

    suspend fun fetchSpeedtestHistory(baseUrl: String = activeBaseUrl): SpeedtestHistoryResponse =
        getJson(baseUrl, "/speedtest/api/history")

    private suspend inline fun <reified T> getJson(baseUrl: String, path: String): T = withContext(Dispatchers.IO) {
        val url = baseUrl.ifBlank { resolveEndpoint().second }
        val req = Request.Builder().url("$url$path").get().build()
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            json.decodeFromString<T>(resp.body?.string() ?: "{}")
        }
    }

    suspend fun toggleLanAlarm(enabled: Boolean): LanAlarmState = withContext(Dispatchers.IO) {
        ensureWritable()
        val body = """{"enabled":$enabled}""".toRequestBody(jsonMedia)
        val req = authedPost("$activeBaseUrl/hub-api/v2/lan-alarm", body)
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            json.decodeFromString(resp.body?.string() ?: "{}")
        }
    }

    suspend fun testLanAlarm(): Unit = withContext(Dispatchers.IO) {
        ensureWritable()
        val req = authedPost("$activeBaseUrl/hub-api/v2/lan-alarm/test", "{}".toRequestBody(jsonMedia))
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
        }
    }

    suspend fun setPiHoleBlocking(blocking: Boolean, timer: Int?): Unit = withContext(Dispatchers.IO) {
        ensureWritable()
        val timerJson = timer?.toString() ?: "null"
        val body = """{"blocking":$blocking,"timer":$timerJson}""".toRequestBody(jsonMedia)
        val req = authedPost("$activeBaseUrl/hub-api/v2/pihole/blocking", body)
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
        }
    }

    suspend fun controlService(unit: String, action: String): Unit = withContext(Dispatchers.IO) {
        ensureWritable()
        if (action == "stop" && unit in STOP_BLOCKED_UNITS) {
            error("Stopping protected unit '$unit' is blocked")
        }
        val req = authedPost("$activeBaseUrl/hub-api/v2/services/$unit/$action", "{}".toRequestBody(jsonMedia))
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
        }
    }

    suspend fun fetchServiceLogs(unit: String, lines: Int = 100): String = withContext(Dispatchers.IO) {
        ensureWritable()
        val tok = store.load().bearerToken
        val req = Request.Builder()
            .url("$activeBaseUrl/hub-api/v2/services/$unit/logs?lines=$lines")
            .header("Authorization", "Bearer $tok")
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
            json.decodeFromString<LogsResponse>(resp.body?.string() ?: "{}").output
        }
    }

    suspend fun systemPower(action: String): Unit = withContext(Dispatchers.IO) {
        ensureWritable()
        val tok = store.load().bearerToken
        val req = Request.Builder()
            .url("$activeBaseUrl/hub-api/v2/system/$action")
            .header("Authorization", "Bearer $tok")
            .header("X-Confirm-Action", action)
            .post("{}".toRequestBody(jsonMedia))
            .build()
        http.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "HTTP ${resp.code}" }
        }
    }

    suspend fun runQuickSpeedtest(): SpeedtestResult = withContext(Dispatchers.IO) {
        val base = activeBaseUrl.ifBlank { resolveEndpoint().second }
        // Ping
        val t0 = System.nanoTime()
        http.newCall(Request.Builder().url("$base/speedtest/api/ping").get().build()).execute().close()
        val pingMs = (System.nanoTime() - t0) / 1e6

        // Download (8 MiB)
        val dlBytes = 8 * 1024 * 1024
        val dlStart = System.nanoTime()
        var dlRead = 0L
        http.newCall(Request.Builder().url("$base/speedtest/api/download?bytes=$dlBytes").get().build()).execute().use { resp ->
            val buf = ByteArray(65536)
            val stream = resp.body?.byteStream()
            if (stream != null) {
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    dlRead += n
                }
            }
        }
        val dlSec = (System.nanoTime() - dlStart) / 1e9
        val dlMbps = if (dlSec > 0) (dlRead * 8.0) / dlSec / 1e6 else 0.0

        // Upload (4 MiB)
        val ulData = ByteArray(4 * 1024 * 1024)
        val ulStart = System.nanoTime()
        val ulReq = Request.Builder()
            .url("$base/speedtest/api/upload")
            .post(ulData.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        http.newCall(ulReq).execute().close()
        val ulSec = (System.nanoTime() - ulStart) / 1e9
        val ulMbps = if (ulSec > 0) (ulData.size * 8.0) / ulSec / 1e6 else 0.0

        SpeedtestResult(pingMs = pingMs, downloadMbps = dlMbps, uploadMbps = ulMbps)
    }

    private fun ensureWritable() {
        check(!activeRoute.readOnly) { "Current route (${activeRoute.label}) is read-only" }
        check(store.load().bearerToken.isNotBlank()) { "Bearer token not configured" }
    }

    private fun authedPost(url: String, body: okhttp3.RequestBody): Request {
        val tok = store.load().bearerToken
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $tok")
            .post(body)
            .build()
    }

    private companion object {
        // One connection pool for the app, widgets, tiles and worker.
        val sharedHttp: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
        }
        val sharedSseHttp: OkHttpClient by lazy {
            sharedHttp.newBuilder().readTimeout(0, TimeUnit.SECONDS).build()
        }
    }
}
