package site.atensystems.m700hub.tiles

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.data.HubApiClient

class LanAlarmTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        scope.launch {
            val alarm = runCatching {
                val client = HubApiClient(ConnectionStore(applicationContext))
                client.fetchSnapshot(client.resolveEndpoint().second).lanAlarm
            }.getOrNull()
            tile.label = when (alarm?.enabled) {
                true -> "Alarm ON"
                false -> "Alarm OFF"
                null -> "NodePulse Alarm"
            }
            tile.state = if (alarm?.enabled == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val tile = qsTile ?: return
        val nextEnabled = tile.state != Tile.STATE_ACTIVE
        scope.launch {
            runCatching {
                val client = HubApiClient(ConnectionStore(applicationContext))
                client.resolveEndpoint()
                client.toggleLanAlarm(nextEnabled)
            }.onSuccess { res ->
                tile.state = if (res.enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                tile.label = if (res.enabled) "Alarm ON" else "Alarm OFF"
                tile.updateTile()
            }
        }
    }
}
