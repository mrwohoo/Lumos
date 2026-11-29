// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fired by the auto-off alarm: switches the torch off. */
class AutoOffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Torch.set(context.applicationContext, false)
    }
}
