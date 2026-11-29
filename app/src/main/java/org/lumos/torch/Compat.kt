// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

import android.content.Context
import android.content.Intent
import android.os.Build

object Compat {
    /** startForegroundService() only exists from Android 8; older versions use startService(). */
    fun start(c: Context) {
        val i = Intent(c, ShakeService::class.java)
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
    }

    fun stop(c: Context) {
        c.stopService(Intent(c, ShakeService::class.java))
    }
}
