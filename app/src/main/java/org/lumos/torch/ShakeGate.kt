// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

/** Shared in-process switch. While paused, the shake service ignores shakes (used by "Learn my shake"). */
object ShakeGate {
    @Volatile
    var paused = false
}
