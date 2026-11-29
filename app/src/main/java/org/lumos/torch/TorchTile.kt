// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

import android.annotation.TargetApi
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings tile: torch on/off. */
@TargetApi(24)
class TorchTile : TileService() {

    private val listener: (Boolean) -> Unit = { refresh() }

    override fun onStartListening() {
        Torch.init(this)
        Torch.addListener(listener)
        refresh()
    }

    override fun onStopListening() {
        Torch.removeListener(listener)
    }

    override fun onClick() {
        Torch.toggle(this)
    }

    private fun refresh() {
        val t = qsTile ?: return
        t.state = when {
            !Torch.available -> Tile.STATE_UNAVAILABLE
            Torch.on -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        t.updateTile()
    }
}
