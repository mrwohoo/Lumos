package org.lumos.torch

import android.content.Context
import android.content.SharedPreferences

/** Local settings store. Lives in the app's private storage; nothing leaves the phone. */
object Prefs {
    private const val FILE = "lumos"
    const val KEY_ENABLED = "enabled"
    const val KEY_STEPS = "strength_steps"
    const val KEY_AUTO_OFF = "auto_off_min"
    const val KEY_MODE = "listen_mode"
    const val KEY_START = "hours_start"
    const val KEY_END = "hours_end"
    const val KEY_POCKET = "pocket_guard"
    const val KEY_BRIGHT = "torch_bright"

    const val MAX_STEPS = 30       // shake slider range: 0..30
    const val DEFAULT_STEPS = 10   // -> 2.5 g
    const val MIN_G = 1.5f         // threshold at slider position 0

    const val MODE_ALWAYS = 0      // listen even with the screen off
    const val MODE_SCREEN_ON = 1   // listen only while the screen is on
    const val MODE_HOURS = 2       // screen-off listening only inside the active-hours window

    val AUTO_OFF_OPTIONS = intArrayOf(0, 1, 2, 5, 10, 15, 30)   // minutes, 0 = never

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun registerListener(c: Context, l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp(c).registerOnSharedPreferenceChangeListener(l)

    fun unregisterListener(c: Context, l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp(c).unregisterOnSharedPreferenceChangeListener(l)

    /** Settings that change when the service should (stop) listening. */
    fun affectsListening(key: String) =
        key == KEY_MODE || key == KEY_START || key == KEY_END || key == KEY_POCKET

    fun enabled(c: Context) = sp(c).getBoolean(KEY_ENABLED, false)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_ENABLED, v).apply()

    fun steps(c: Context) = sp(c).getInt(KEY_STEPS, DEFAULT_STEPS)
    fun setSteps(c: Context, v: Int) = sp(c).edit().putInt(KEY_STEPS, v).apply()

    /** Slider position -> required shake force in g (0.1 g per step). */
    fun thresholdG(steps: Int) = MIN_G + steps * 0.1f

    fun autoOffMin(c: Context) = sp(c).getInt(KEY_AUTO_OFF, 10)
    fun setAutoOffMin(c: Context, v: Int) = sp(c).edit().putInt(KEY_AUTO_OFF, v).apply()

    fun mode(c: Context) = sp(c).getInt(KEY_MODE, MODE_ALWAYS)
    fun setMode(c: Context, v: Int) = sp(c).edit().putInt(KEY_MODE, v).apply()

    /** Active-hours window, stored as minutes after midnight. Default 18:00 -> 07:00. */
    fun startMin(c: Context) = sp(c).getInt(KEY_START, 18 * 60)
    fun setStartMin(c: Context, v: Int) = sp(c).edit().putInt(KEY_START, v).apply()
    fun endMin(c: Context) = sp(c).getInt(KEY_END, 7 * 60)
    fun setEndMin(c: Context, v: Int) = sp(c).edit().putInt(KEY_END, v).apply()

    fun inWindow(c: Context, nowMin: Int): Boolean {
        val s = startMin(c)
        val e = endMin(c)
        return when {
            s == e -> true                       // same time = all day
            s < e -> nowMin in s until e
            else -> nowMin >= s || nowMin < e    // window crosses midnight
        }
    }

    fun pocketGuard(c: Context) = sp(c).getBoolean(KEY_POCKET, false)
    fun setPocketGuard(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_POCKET, v).apply()

    /** 0 = phone's default brightness, 1..10 = 10%..100% (Android 13+ only). */
    fun brightness(c: Context) = sp(c).getInt(KEY_BRIGHT, 0)
    fun setBrightness(c: Context, v: Int) = sp(c).edit().putInt(KEY_BRIGHT, v).apply()
}
