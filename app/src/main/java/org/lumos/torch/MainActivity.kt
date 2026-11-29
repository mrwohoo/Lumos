package org.lumos.torch

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity(), SensorEventListener {

    private val ui = Handler(Looper.getMainLooper())
    private val force = GForce()
    private var peak = 0f
    private var busy = false   // true while the screen is being filled in from saved settings

    private lateinit var master: Switch
    private lateinit var strengthLabel: TextView
    private lateinit var peakLabel: TextView
    private lateinit var hoursRow: LinearLayout
    private lateinit var startBtn: Button
    private lateinit var endBtn: Button
    private lateinit var brightLabel: TextView
    private lateinit var bright: SeekBar

    private val refresh = object : Runnable {
        override fun run() {
            peakLabel.text = "Live shake force: %.1f g".format(peak)
            peak = 0f
            ui.postDelayed(this, 400)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val pad = dp(24)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun add(vararg views: View) = views.forEach { root.addView(it) }

        // --- master switch ---
        master = Switch(this).apply {
            text = "Shake twice to toggle torch"
            textSize = 18f
            setOnCheckedChangeListener { _, on ->
                if (busy) return@setOnCheckedChangeListener
                Prefs.setEnabled(this@MainActivity, on)
                if (on) Compat.start(this@MainActivity) else Compat.stop(this@MainActivity)
            }
        }

        // --- shake strength ---
        strengthLabel = TextView(this).apply { textSize = 16f }
        val strength = SeekBar(this).apply {
            max = Prefs.MAX_STEPS
            progress = Prefs.steps(this@MainActivity)
            setOnSeekBarChangeListener(seekListener { p, _ ->
                Prefs.setSteps(this@MainActivity, p)
                showStrength(p)
            })
        }
        peakLabel = TextView(this).apply { textSize = 16f; setPadding(0, dp(16), 0, 0) }
        val hint = TextView(this).apply {
            text = "Shake the phone with this screen open and watch the live force. " +
                "Set the slider a little below what a normal double shake reads."
            textSize = 13f
        }

        // --- auto-off ---
        val autoLabels = Prefs.AUTO_OFF_OPTIONS.map { if (it == 0) "Never" else "$it min" }
        val autoOff = Spinner(this).apply {
            adapter = ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_spinner_item, autoLabels)
                .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(Prefs.AUTO_OFF_OPTIONS.indexOf(Prefs.autoOffMin(this@MainActivity)).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, rowId: Long) {
                    Prefs.setAutoOffMin(this@MainActivity, Prefs.AUTO_OFF_OPTIONS[pos])
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }

        // --- listening mode ---
        startBtn = Button(this).apply { setOnClickListener { pickTime(true) } }
        endBtn = Button(this).apply { setOnClickListener { pickTime(false) } }
        hoursRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(body("From "))
            addView(startBtn)
            addView(body(" to "))
            addView(endBtn)
        }
        val modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            listOf(
                "Always - works with the screen off, uses the most battery",
                "Screen on only - saves the most battery",
                "Active hours - works with the screen off only inside this window:"
            ).forEachIndexed { i, label ->
                addView(RadioButton(this@MainActivity).apply {
                    id = View.generateViewId()
                    text = label
                    tag = i
                })
            }
            (getChildAt(Prefs.mode(this@MainActivity)) as RadioButton).isChecked = true
            setOnCheckedChangeListener { group, checkedId ->
                val i = group.findViewById<RadioButton>(checkedId).tag as Int
                Prefs.setMode(this@MainActivity, i)
                refreshHours()
            }
        }

        // --- pocket guard ---
        val pocket = Switch(this).apply {
            text = "Ignore shakes while the phone is covered"
            textSize = 16f
            isChecked = Prefs.pocketGuard(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setPocketGuard(this@MainActivity, on) }
        }
        val pocketHint = TextView(this).apply {
            text = "Uses the proximity sensor, so it stops pocket false alarms. " +
                "It also means you can't shake the phone while it's in your pocket."
            textSize = 13f
        }

        // --- torch brightness ---
        brightLabel = TextView(this).apply { textSize = 16f }
        bright = SeekBar(this).apply {
            max = 10
            progress = Prefs.brightness(this@MainActivity)
            isEnabled = Torch.maxStrength(this@MainActivity) > 1
            setOnSeekBarChangeListener(seekListener { p, fromUser ->
                Prefs.setBrightness(this@MainActivity, p)
                showBright(p)
                if (fromUser) Torch.applyStrength(this@MainActivity)
            })
        }
        val test = Button(this).apply {
            text = "Test torch on/off"
            setOnClickListener { Torch.toggle(this@MainActivity) }
        }

        // --- battery settings shortcut ---
        val settings = Button(this).apply {
            text = "App settings (set Battery to Unrestricted)"
            setOnClickListener {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                )
            }
        }

        add(
            master,
            heading("Shake strength"), strengthLabel, strength, peakLabel, hint,
            heading("Torch auto-off"), body("Switch the torch off by itself after:"), autoOff,
            heading("When to listen"), modeGroup, hoursRow,
            heading("Pocket guard"), pocket, pocketHint,
            heading("Torch brightness"), brightLabel, bright, test,
            heading("Battery"), settings
        )

        refreshHours()
        showStrength(strength.progress)
        showBright(bright.progress)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    // ---------- helpers ----------

    private fun heading(t: String) = TextView(this).apply {
        text = t
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        alpha = 0.7f
        setPadding(0, dp(28), 0, dp(6))
    }

    private fun body(t: String) = TextView(this).apply { text = t; textSize = 16f }

    private fun seekListener(onChange: (Int, Boolean) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) = onChange(p, fromUser)
        override fun onStartTrackingTouch(s: SeekBar) {}
        override fun onStopTrackingTouch(s: SeekBar) {}
    }

    private fun showStrength(steps: Int) {
        strengthLabel.text =
            "Shake strength needed: %.1f g  (higher = harder shake)".format(Prefs.thresholdG(steps))
    }

    private fun showBright(p: Int) {
        brightLabel.text = when {
            !bright.isEnabled -> "Not supported on this phone (needs Android 13+ and hardware support)"
            p == 0 -> "Brightness: phone default"
            else -> "Brightness: ${p * 10}%"
        }
    }

    private fun fmt(min: Int) = "%02d:%02d".format(min / 60, min % 60)

    private fun refreshHours() {
        startBtn.text = fmt(Prefs.startMin(this))
        endBtn.text = fmt(Prefs.endMin(this))
        hoursRow.visibility = if (Prefs.mode(this) == Prefs.MODE_HOURS) View.VISIBLE else View.GONE
    }

    private fun pickTime(start: Boolean) {
        val cur = if (start) Prefs.startMin(this) else Prefs.endMin(this)
        TimePickerDialog(this, { _, h, m ->
            if (start) Prefs.setStartMin(this, h * 60 + m) else Prefs.setEndMin(this, h * 60 + m)
            refreshHours()
        }, cur / 60, cur % 60, true).show()
    }

    // ---------- lifecycle ----------

    override fun onResume() {
        super.onResume()
        busy = true
        master.isChecked = Prefs.enabled(this)   // the tile may have changed it
        busy = false

        val sm = getSystemService(SensorManager::class.java)
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        ui.post(refresh)
        if (Prefs.enabled(this)) Compat.start(this)
    }

    override fun onPause() {
        super.onPause()
        getSystemService(SensorManager::class.java).unregisterListener(this)
        ui.removeCallbacks(refresh)
    }

    override fun onSensorChanged(e: SensorEvent) {
        val g = force.update(e.values)
        if (g > peak) peak = g
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
}
