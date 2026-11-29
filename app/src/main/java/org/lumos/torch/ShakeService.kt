package org.lumos.torch

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import java.util.Calendar

/**
 * Foreground service that watches the accelerometer and toggles the torch on a double shake.
 * It decides when to listen (always / screen on / active hours) so battery use stays in your hands.
 */
class ShakeService : Service(), SensorEventListener {

    private lateinit var sensors: SensorManager
    private lateinit var power: PowerManager
    private lateinit var alarms: AlarmManager
    private var wakeLock: PowerManager.WakeLock? = null

    private var force = GForce()
    private var peakCount = 0
    private var lastPeakAt = 0L
    private var lastToggleAt = 0L

    private var listening = false
    private var proxRegistered = false
    @Volatile private var covered = false   // proximity sensor says something is over the phone

    // Re-evaluate when screen turns on/off or the active-hours alarm fires.
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = syncState()
    }

    // Re-evaluate when a relevant setting changes (kept as a field: SharedPreferences holds it weakly).
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || Prefs.affectsListening(key)) syncState()
    }

    override fun onCreate() {
        super.onCreate()
        sensors = getSystemService(SensorManager::class.java)
        power = getSystemService(PowerManager::class.java)
        alarms = getSystemService(AlarmManager::class.java)
        Torch.init(this)

        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Lumos", NotificationManager.IMPORTANCE_LOW)
            )
        }
        postForeground()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(ACTION_TICK)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        Prefs.registerListener(this, prefListener)

        syncState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        postForeground()
        syncState()
        return START_STICKY
    }

    // ---------- deciding when to listen ----------

    private fun syncState() {
        val screenOn = power.isInteractive
        val mode = Prefs.mode(this)
        val hoursMode = mode == Prefs.MODE_HOURS
        val screenOffOk = mode == Prefs.MODE_ALWAYS ||
            (hoursMode && Prefs.inWindow(this, minuteOfDay()))

        val shouldListen = screenOn || screenOffOk
        setListening(shouldListen)
        setWakeLock(shouldListen && !screenOn)   // the screen keeps the CPU awake by itself
        syncProximity()
        scheduleTick(hoursMode)
    }

    private fun setListening(on: Boolean) {
        if (on == listening) return
        listening = on
        val accel = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (on) {
            force = GForce()
            peakCount = 0
            accel?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        } else {
            accel?.let { sensors.unregisterListener(this, it) }
        }
    }

    private fun setWakeLock(held: Boolean) {
        val wl = wakeLock ?: power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lumos:shake")
            .also { it.setReferenceCounted(false); wakeLock = it }
        if (held && !wl.isHeld) {
            wl.acquire()
        } else if (!held && wl.isHeld) {
            wl.release()
        }
    }

    /** Pocket guard: watch the proximity sensor while we're listening. */
    private fun syncProximity() {
        val want = listening && Prefs.pocketGuard(this)
        val prox = sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (want && !proxRegistered && prox != null) {
            sensors.registerListener(this, prox, SensorManager.SENSOR_DELAY_NORMAL)
            proxRegistered = true
        } else if (!want && proxRegistered) {
            prox?.let { sensors.unregisterListener(this, it) }
            proxRegistered = false
            covered = false
        }
    }

    private fun minuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    private fun tickIntent(): PendingIntent = PendingIntent.getBroadcast(
        this, 2, Intent(ACTION_TICK).setPackage(packageName),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** In active-hours mode, wake up at the next window boundary (start or end) to re-evaluate. */
    private fun scheduleTick(needed: Boolean) {
        val pi = tickIntent()
        if (!needed) {
            alarms.cancel(pi)
            return
        }
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val intoMinuteMs = cal.get(Calendar.SECOND) * 1000L + cal.get(Calendar.MILLISECOND)

        fun minsTo(target: Int): Int {
            val d = ((target - nowMin) % 1440 + 1440) % 1440
            return if (d == 0) 1440 else d
        }

        val delta = minOf(minsTo(Prefs.startMin(this)), minsTo(Prefs.endMin(this)))
        val fireAt = cal.timeInMillis + delta * 60_000L - intoMinuteMs + 1000L
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, pi)
    }

    // ---------- shake detection ----------

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_PROXIMITY) {
            covered = e.values[0] < e.sensor.maximumRange
            return
        }

        val g = force.update(e.values)
        if (g < Prefs.MIN_G) return
        if (covered) return                          // pocket guard

        val now = SystemClock.elapsedRealtime()
        if (now - lastToggleAt < COOLDOWN_MS) return
        if (g < Prefs.thresholdG(Prefs.steps(this))) return
        if (now - lastPeakAt < MIN_GAP_MS) return    // echo of the same shake

        peakCount = if (now - lastPeakAt > MAX_GAP_MS) 1 else peakCount + 1
        lastPeakAt = now

        if (peakCount >= 2) {
            peakCount = 0
            lastToggleAt = now
            if (Torch.toggle(this)) buzz()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    @Suppress("DEPRECATION")
    private fun buzz() {
        val v = getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            v.vibrate(40)
        }
    }

    // ---------- notification / lifecycle ----------

    @Suppress("DEPRECATION")
    private fun legacyBuilder() = Notification.Builder(this)

    private fun postForeground() {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else legacyBuilder()
        val n = builder
            .setSmallIcon(R.drawable.ic_stat_lumos)
            .setContentTitle("Lumos is listening")
            .setContentText("Shake twice to toggle the torch")
            .setContentIntent(open)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    override fun onDestroy() {
        Prefs.unregisterListener(this, prefListener)
        try { unregisterReceiver(receiver) } catch (e: Exception) { }
        sensors.unregisterListener(this)
        setWakeLock(false)
        alarms.cancel(tickIntent())
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val CHANNEL = "lumos_listening"
        const val NOTIF_ID = 1
        const val ACTION_TICK = "org.lumos.torch.TICK"
        const val MIN_GAP_MS = 250L    // ignore the "bounce back" of a single shake
        const val MAX_GAP_MS = 900L    // second shake must follow within this window
        const val COOLDOWN_MS = 1000L  // pause after a toggle so it can't flicker
    }
}
