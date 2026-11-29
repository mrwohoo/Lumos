// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

import android.annotation.TargetApi
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/** Quick Settings tile: switches shake-listening on/off without opening the app. */
@TargetApi(24)
class ListenTile : TileService() {

    override fun onStartListening() = refresh()

    override fun onClick() {
        val enable = !Prefs.enabled(this)
        Prefs.setEnabled(this, enable)
        try {
            if (enable) Compat.start(this) else Compat.stop(this)
        } catch (e: Exception) {
            // Some Android versions refuse to start a foreground service from a tile.
            Toast.makeText(this, "Open Lumos once to start listening", Toast.LENGTH_LONG).show()
        }
        refresh()
    }

    private fun refresh() {
        val t = qsTile ?: return
        t.state = if (Prefs.enabled(this)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.updateTile()
    }
}
