package site.atensystems.m700hub.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.data.HubApiClient
import site.atensystems.m700hub.data.HubSnapshot
import site.atensystems.m700hub.data.RouteKind

/** One cached reading shared by every widget, so they draw at once and always agree. */
object WidgetRepo {
    private const val PREFS = "widget_state"
    private const val KEY = "state"
    private const val STALE_MS = 60_000L

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val state = MutableStateFlow(WidgetState())
    val busy = MutableStateFlow(false)

    /** Short result of the last tap, e.g. why a control did not work. */
    val message = MutableStateFlow<String?>(null)

    fun load(context: Context) {
        if (state.value.checkedAt != 0L) return
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        runCatching { json.decodeFromString<WidgetState>(saved) }.onSuccess { state.value = it }
    }

    fun isStale(now: Long = System.currentTimeMillis()): Boolean = now - state.value.checkedAt > STALE_MS

    /** Stores a reading and redraws. A null [snapshot] means the server did not answer. */
    suspend fun publish(context: Context, route: RouteKind, snapshot: HubSnapshot?) {
        load(context)
        val now = System.currentTimeMillis()
        val next = snapshot?.toWidgetState(route, now) ?: state.value.unreachable(now)
        state.value = next
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.encodeToString(next)).apply()
        redraw(context)
    }

    suspend fun refresh(context: Context, onlyIfStale: Boolean = false) = mutex.withLock {
        if (onlyIfStale && !isStale()) return@withLock
        fetch(context, HubApiClient(ConnectionStore(context)))
    }

    /** Runs a control, then re-reads the server so the widget shows the real result. */
    suspend fun control(context: Context, block: suspend (HubApiClient) -> Unit) = mutex.withLock {
        val client = HubApiClient(ConnectionStore(context))
        busy.value = true
        message.value = null
        redraw(context)
        val error = runCatching {
            check(client.resolveEndpoint().first != RouteKind.OFFLINE) { "Server unreachable" }
            block(client)
        }.exceptionOrNull()
        message.value = error?.let {
            when {
                it.message?.contains("token", true) == true -> "Add a token in the app"
                it.message?.contains("read-only", true) == true -> "View only on Tunnel"
                it.message?.contains("HTTP 401") == true || it.message?.contains("HTTP 403") == true -> "Token rejected"
                else -> "Couldn't change that"
            }
        }
        fetch(context, client, keepMessage = true)
    }

    /** Not tied to the caller: a widget session or screen that closes must not cut the check short. */
    fun refreshInBackground(context: Context, onlyIfStale: Boolean = false) {
        val app = context.applicationContext
        scope.launch { runCatching { refresh(app, onlyIfStale) } }
    }

    private suspend fun fetch(context: Context, client: HubApiClient, keepMessage: Boolean = false) {
        busy.value = true
        if (!keepMessage) message.value = null
        redraw(context)
        var route = RouteKind.OFFLINE
        val snapshot = runCatching {
            val (kind, base) = client.resolveEndpoint()
            route = kind
            if (kind == RouteKind.OFFLINE) null else client.fetchSnapshot(base)
        }.getOrNull()
        busy.value = false
        // A cancelled check says nothing about the server, so do not record it as an outage.
        currentCoroutineContext().ensureActive()
        publish(context, route, snapshot)
    }

    private suspend fun redraw(context: Context) {
        runCatching { HubWidget().updateAll(context) }
        runCatching { QuickControlsWidget().updateAll(context) }
        runCatching { StatusBadgeWidget().updateAll(context) }
    }
}
