package site.atensystems.m700hub.monitor

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import androidx.work.*
import site.atensystems.m700hub.MainActivity
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.data.HubApiClient
import site.atensystems.m700hub.data.RouteKind
import site.atensystems.m700hub.widget.HubWidget
import site.atensystems.m700hub.widget.QuickControlsWidget
import site.atensystems.m700hub.widget.StatusBadgeWidget
import java.util.concurrent.TimeUnit

class ServerMonitorWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = ConnectionStore(applicationContext)
        if (!store.isMonitorEnabled()) return Result.success()

        val client = HubApiClient(store)
        val (route, base) = client.resolveEndpoint()
        val prevState = store.getLastServerState() // "up" | "down" | "slow" | ""

        if (route == RouteKind.OFFLINE) {
            store.recordMonitorResult("down")
            if (prevState != "down") {
                notify(
                    id = NOTIF_ID_STATUS,
                    title = "M700 Server Down",
                    body = "Could not reach homelab on LAN, Tailscale, or Tunnel.",
                    high = true,
                )
            }
        } else {
            val snap = runCatching { client.fetchSnapshot(base) }.getOrNull()
            if (snap == null) {
                store.recordMonitorResult("down")
                if (prevState != "down") {
                    notify(
                        id = NOTIF_ID_STATUS,
                        title = "M700 API Unreachable",
                        body = "Connected via ${route.label} but /hub-api/status failed.",
                        high = true,
                    )
                }
            } else {
                val lanState = snap.lanAlarm?.state ?: "ok"
                val curState = if (lanState == "slow" || lanState == "down") "slow" else "up"
                store.recordMonitorResult(curState)

                if (prevState == "down") {
                    val temp = snap.system.tempC?.let { " • ${"%.0f".format(it)}°C" } ?: ""
                    notify(
                        id = NOTIF_ID_STATUS,
                        title = "M700 Back Online",
                        body = "Reachable via ${route.label} • CPU ${"%.1f".format(snap.system.cpuPercent)}%$temp",
                        high = false,
                    )
                } else if (curState == "slow" && prevState != "slow") {
                    val spd = snap.lanAlarm?.speed?.let { "$it Mb/s" } ?: "down"
                    notify(
                        id = NOTIF_ID_LAN,
                        title = "M700 LAN Degraded",
                        body = "eno1 link is $spd (expected 1000 Mb/s).",
                        high = true,
                    )
                }
            }
        }

        // Refresh all Glance widgets after every check
        runCatching { HubWidget().updateAll(applicationContext) }
        runCatching { QuickControlsWidget().updateAll(applicationContext) }
        runCatching { StatusBadgeWidget().updateAll(applicationContext) }

        return Result.success()
    }

    private fun notify(id: Int, title: String, body: String, high: Boolean) {
        ensureChannel(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(if (high) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(id, notif)
    }

    companion object {
        const val CHANNEL_ID = "m700_server_alerts"
        private const val UNIQUE_WORK = "m700_server_monitor"
        private const val NOTIF_ID_STATUS = 1001
        private const val NOTIF_ID_LAN = 1002

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "M700 Server Alerts",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Notifies when M700 goes down, recovers, or LAN drops below 1000 Mb/s"
                }
                nm.createNotificationChannel(ch)
            }
        }

        fun schedule(context: Context) {
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<ServerMonitorWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
        }

        fun runNow(context: Context) {
            ensureChannel(context)
            val req = OneTimeWorkRequestBuilder<ServerMonitorWorker>().build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
