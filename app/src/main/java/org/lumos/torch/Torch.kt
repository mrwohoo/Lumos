// SPDX-License-Identifier: GPL-3.0-or-later
package org.lumos.torch

import android.annotation.TargetApi
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArrayList

/** The one place that owns the flashlight. Used by the shake service, the tiles and the app screen. */
object Torch {
    @Volatile
    var on = false
        private set

    val available: Boolean get() = id != null

    private var app: Context? = null
    private var cm: CameraManager? = null
    private var id: String? = null
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != id) return
            on = enabled
            if (!enabled) cancelAutoOff()   // someone turned it off: the pending auto-off is moot
            listeners.forEach { it(enabled) }
        }
    }

    @Synchronized
    fun init(c: Context) {
        if (cm != null) return
        try {
            val ctx = c.applicationContext
            val m = ctx.getSystemService(CameraManager::class.java)
            id = m.cameraIdList.firstOrNull { cid ->
                val ch = m.getCameraCharacteristics(cid)
                ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
            app = ctx
            cm = m
            m.registerTorchCallback(callback, main)
        } catch (e: Exception) {
            // no usable camera service; `available` stays false
        }
    }

    fun addListener(l: (Boolean) -> Unit) { listeners.add(l) }
    fun removeListener(l: (Boolean) -> Unit) { listeners.remove(l) }

    fun toggle(c: Context): Boolean = set(c, !on)

    /** [withAutoOff] = false lets Morse blink the torch without touching the auto-off alarm. */
    fun set(c: Context, enable: Boolean, withAutoOff: Boolean = true): Boolean {
        init(c)
        val m = cm ?: return false
        val cid = id ?: return false
        return try {
            if (enable) {
                val max = maxStrength(c)
                if (max > 1) strengthOn(c, m, cid, max) else m.setTorchMode(cid, true)
                if (withAutoOff) scheduleAutoOff(c)
            } else {
                m.setTorchMode(cid, false)
                if (withAutoOff) cancelAutoOff()
            }
            true
        } catch (e: Exception) {
            false   // e.g. camera busy in another app
        }
    }

    // ---------- brightness (Android 13+) ----------

    /** Number of brightness levels the phone offers; 1 means "no control". */
    fun maxStrength(c: Context): Int {
        if (Build.VERSION.SDK_INT < 33) return 1
        if (maxCached > 0) return maxCached
        init(c)
        val m = cm ?: return 1
        val cid = id ?: return 1
        maxCached = try { maxLevel(m, cid) } catch (e: Exception) { 1 }
        return maxCached
    }

    private var maxCached = 0       // looked up once: Morse flips the torch many times a second
    private var defaultCached = 0

    /** Re-applies the saved brightness to a torch that is already on. */
    fun applyStrength(c: Context) {
        if (!on) return
        val m = cm ?: return
        val cid = id ?: return
        val max = maxStrength(c)
        if (max <= 1) return
        try { strengthOn(c, m, cid, max) } catch (e: Exception) { }
    }

    /** Lumos Maxima: full power until the torch is switched off. */
    fun boost(c: Context): Boolean {
        if (!on) return false
        val m = cm ?: return false
        val cid = id ?: return false
        val max = maxStrength(c)
        if (max <= 1) return false
        return try { boostOn(m, cid, max); true } catch (e: Exception) { false }
    }

    @TargetApi(33)
    private fun boostOn(m: CameraManager, cid: String, max: Int) {
        m.turnOnTorchWithStrengthLevel(cid, max)
    }

    @TargetApi(33)
    private fun maxLevel(m: CameraManager, cid: String): Int =
        m.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1

    @TargetApi(33)
    private fun defaultLevel(m: CameraManager, cid: String): Int =
        m.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1

    @TargetApi(33)
    private fun strengthOn(c: Context, m: CameraManager, cid: String, max: Int) {
        val pct = Prefs.brightness(c)   // 0 = phone default, 1..10 = 10%..100%
        if (defaultCached == 0) defaultCached = defaultLevel(m, cid)
        val level = if (pct == 0) defaultCached else max * pct / 10
        m.turnOnTorchWithStrengthLevel(cid, level.coerceIn(1, max))
    }

    // ---------- auto-off ----------
    // An alarm (not a Handler) so it still fires if the screen is off and the CPU is asleep,
    // and regardless of whether the listening service is running.

    private fun autoOffIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 1, Intent(c, AutoOffReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun scheduleAutoOff(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val mins = Prefs.autoOffMin(c)
        if (mins <= 0) {
            am.cancel(autoOffIntent(c))
            return
        }
        am.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + mins * 60_000L,
            autoOffIntent(c)
        )
    }

    private fun cancelAutoOff() {
        val ctx = app ?: return
        ctx.getSystemService(AlarmManager::class.java).cancel(autoOffIntent(ctx))
    }
}
