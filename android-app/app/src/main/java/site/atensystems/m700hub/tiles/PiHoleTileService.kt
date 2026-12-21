package site.atensystems.m700hub.tiles

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import site.atensystems.m700hub.data.ConnectionStore
import site.atensystems.m700hub.data.HubApiClient

class PiHoleTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onClick() {
        super.onClick()
        val tile = qsTile ?: return
        scope.launch {
            runCatching {
                val client = HubApiClient(ConnectionStore(applicationContext))
                client.resolveEndpoint()
                client.setPiHoleBlocking(blocking = false, timer = 300)
            }.onSuccess {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Paused 5m"
                tile.updateTile()
            }
        }
    }
}
