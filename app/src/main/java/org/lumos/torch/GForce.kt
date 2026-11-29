// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

import android.hardware.SensorManager
import kotlin.math.sqrt

/** Strips gravity out of raw accelerometer samples and returns the shake force in g. */
class GForce {
    private val grav = FloatArray(3)
    private var primed = false

    fun update(v: FloatArray): Float {
        if (!primed) {
            for (i in 0..2) grav[i] = v[i]
            primed = true
        }
        var sum = 0f
        for (i in 0..2) {
            grav[i] = ALPHA * grav[i] + (1 - ALPHA) * v[i]
            val d = v[i] - grav[i]
            sum += d * d
        }
        return sqrt(sum) / SensorManager.GRAVITY_EARTH
    }

    private companion object {
        const val ALPHA = 0.8f
    }
}
