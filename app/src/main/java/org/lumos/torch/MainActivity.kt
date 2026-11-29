// SPDX-License-Identifier: GPL-3.0-or-later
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
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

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
    private lateinit var proxLabel: TextView

    // Morse playback state
    private var morseSteps: LongArray? = null
    private var morseIdx = 0
    private var morseUnit = 120L
    private var morseLoop = false
    private var morsePlaying = false
    private lateinit var morseBtn: Button
    private lateinit var morseSymbols: TextView
    private lateinit var morseInput: EditText

    private lateinit var strengthBar: SeekBar
    private lateinit var learnBtn: Button
    private lateinit var learnLabel: TextView

    // "Learn my shake" state
    private var learning = false
    private var learnEndsAt = 0L
    private val learnPeaks = ArrayList<Float>()
    private var learnCur = 0f
    private var learnWindowStart = 0L

    private val learnTick = object : Runnable {
        override fun run() {
            val left = learnEndsAt - SystemClock.elapsedRealtime()
            if (left <= 0) {
                finishLearning()
                return
            }
            learnLabel.text = "Shake normally: double shake, pause, repeat... ${(left + 999) / 1000}s"
            ui.postDelayed(this, 250)
        }
    }

    private val morseRunner = object : Runnable {
        override fun run() {
            val steps = morseSteps ?: return
            if (morseIdx >= steps.size) {
                Torch.set(this@MainActivity, false, false)
                if (morseLoop) {
                    morseIdx = 0
                    ui.postDelayed(this, morseUnit * 14)   // pause between repeats
                } else {
                    stopMorse()
                }
                return
            }
            Torch.set(this@MainActivity, morseIdx % 2 == 0, false)   // even steps = light on
            ui.postDelayed(this, steps[morseIdx])
            morseIdx++
        }
    }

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
            isFocusable = true
            isFocusableInTouchMode = true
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
        strengthBar = SeekBar(this).apply {
            max = Prefs.MAX_STEPS
            progress = Prefs.steps(this@MainActivity)
            setOnSeekBarChangeListener(seekListener { p, _ ->
                Prefs.setSteps(this@MainActivity, p)
                showStrength(p)
            })
        }
        peakLabel = TextView(this).apply { textSize = 16f; setPadding(0, dp(16), 0, 0) }
        val shakeHint = TextView(this).apply {
            text = "Shake the phone with this screen open and watch the live force. " +
                "Set the slider a little below what a normal double shake reads."
            textSize = 13f
        }

        // --- learn my shake ---
        learnLabel = TextView(this).apply {
            text = "Tap, then do your normal double shake a few times over ten seconds."
            textSize = 13f
        }
        learnBtn = Button(this).apply {
            text = "Learn my shake"
            setOnClickListener { if (learning) finishLearning(cancelled = true) else startLearning() }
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

        // --- sleep when still ---
        val sleepLabels = Prefs.SLEEP_OPTIONS.map { if (it == 0) "Never" else "$it min" }
        val sleepSpinner = Spinner(this).apply {
            adapter = ArrayAdapter<String>(this@MainActivity, android.R.layout.simple_spinner_item, sleepLabels)
                .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            setSelection(Prefs.SLEEP_OPTIONS.indexOf(Prefs.sleepMin(this@MainActivity)).coerceAtLeast(0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, rowId: Long) {
                    Prefs.setSleepMin(this@MainActivity, Prefs.SLEEP_OPTIONS[pos])
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }
        val sleepHint = TextView(this).apply {
            text = "With the screen off, Lumos stops listening once the phone has lain perfectly still " +
                "this long, and resumes when it moves or the screen turns on. Saves battery on a desk " +
                "or nightstand. If you pick the phone up and shake it straight away, the first shake " +
                "can be missed."
            textSize = 13f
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

        proxLabel = TextView(this).apply { textSize = 13f; setPadding(0, dp(8), 0, 0) }

        // --- lumos maxima ---
        val maxima = Switch(this).apply {
            text = "Lumos Maxima: a third shake gives full brightness"
            textSize = 16f
            isChecked = Prefs.maxima(this@MainActivity)
            isEnabled = Torch.maxStrength(this@MainActivity) > 1
            setOnCheckedChangeListener { _, on -> Prefs.setMaxima(this@MainActivity, on) }
        }
        val maximaHint = TextView(this).apply {
            text = if (maxima.isEnabled) {
                "Shake twice to light the torch, then once more within about a second for full power."
            } else {
                "Not available: this phone doesn't offer torch brightness control."
            }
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

        // --- morse code ---
        morseSymbols = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.MONOSPACE
            setPadding(0, dp(8), 0, dp(8))
        }
        morseInput = EditText(this).apply {
            hint = "Message to blink"
            setText("SOS")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    morseSymbols.text = Morse.symbols(s?.toString() ?: "")
                }
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            })
        }
        morseSymbols.text = Morse.symbols("SOS")
        val wpmLabel = TextView(this).apply { textSize = 16f }
        val wpm = SeekBar(this).apply {
            max = Morse.MAX_WPM - Morse.MIN_WPM
            progress = Prefs.morseWpm(this@MainActivity) - Morse.MIN_WPM
            setOnSeekBarChangeListener(seekListener { p, _ ->
                Prefs.setMorseWpm(this@MainActivity, p + Morse.MIN_WPM)
                wpmLabel.text = "Speed: ${p + Morse.MIN_WPM} words per minute"
            })
        }
        wpmLabel.text = "Speed: ${wpm.progress + Morse.MIN_WPM} words per minute"
        val loop = Switch(this).apply {
            text = "Repeat until stopped"
            textSize = 16f
            isChecked = Prefs.morseLoop(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setMorseLoop(this@MainActivity, on) }
        }
        morseBtn = Button(this).apply {
            text = "Send"
            setOnClickListener { if (morsePlaying) stopMorse() else startMorse() }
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
            heading("Shake strength"), strengthLabel, strengthBar, peakLabel, shakeHint, learnBtn, learnLabel,
            heading("Torch auto-off"), body("Switch the torch off by itself after:"), autoOff,
            heading("When to listen"), modeGroup, hoursRow,
            body("Sleep when still:"), sleepSpinner, sleepHint,
            heading("Pocket guard"), pocket, pocketHint, proxLabel,
            heading("Torch brightness"), brightLabel, bright, test,
            heading("Lumos Maxima"), maxima, maximaHint,
            heading("Morse code"), morseInput, morseSymbols, wpmLabel, wpm, loop, morseBtn,
            heading("Battery"), settings
        )

        root.requestFocus()
        refreshHours()
        showStrength(strengthBar.progress)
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

    // ---------- learn my shake ----------

    private fun startLearning() {
        learnPeaks.clear()
        learnCur = 0f
        learnWindowStart = 0L
        learning = true
        ShakeGate.paused = true      // keep the background listener quiet so the torch doesn't flicker
        learnEndsAt = SystemClock.elapsedRealtime() + LEARN_SECONDS * 1000L
        learnBtn.text = "Cancel"
        ui.post(learnTick)
    }

    private fun finishLearning(cancelled: Boolean = false) {
        ui.removeCallbacks(learnTick)
        ShakeGate.paused = false
        if (!learning) return
        learning = false
        learnBtn.text = "Learn my shake"
        if (cancelled) {
            learnLabel.text = "Tap, then do your normal double shake a few times over ten seconds."
            return
        }
        if (learnCur > 0f) learnPeaks.add(learnCur)
        if (learnPeaks.size < 4) {
            learnLabel.text = "I only caught ${learnPeaks.size} shakes. Try again, a little firmer."
            return
        }
        // Aim a bit below your weakest good shake, so nearly all of your shakes count.
        val top = learnPeaks.sortedDescending().take(6)
        val weakest = top.last()
        val threshold = (weakest * 0.8f).coerceIn(Prefs.MIN_G, Prefs.MIN_G + Prefs.MAX_STEPS * 0.1f)
        val steps = Math.round((threshold - Prefs.MIN_G) / 0.1f).coerceIn(0, Prefs.MAX_STEPS)
        strengthBar.progress = steps     // the slider's own listener saves it and updates the label
        learnLabel.text = "Your shakes peaked around %.1f g (weakest of your best six: %.1f g). Strength set to %.1f g."
            .format(top.first(), weakest, Prefs.thresholdG(steps))
    }

    // ---------- morse ----------

    private fun startMorse() {
        if (!Torch.available) {
            Toast.makeText(this, "No flashlight found", Toast.LENGTH_SHORT).show()
            return
        }
        val wpm = Prefs.morseWpm(this)
        val steps = Morse.pattern(morseInput.text.toString(), wpm)
        if (steps.isEmpty()) {
            Toast.makeText(this, "Nothing to send", Toast.LENGTH_SHORT).show()
            return
        }
        morseSteps = steps
        morseIdx = 0
        morseUnit = Morse.unitMs(wpm)
        morseLoop = Prefs.morseLoop(this)
        morsePlaying = true
        morseBtn.text = "Stop"
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)   // timing needs the screen on
        ui.post(morseRunner)
    }

    private fun stopMorse() {
        ui.removeCallbacks(morseRunner)
        if (morsePlaying) Torch.set(this, false)
        morsePlaying = false
        morseBtn.text = "Send"
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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

        val prox = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (prox != null) {
            proxLabel.text = "Proximity sensor: found. Cover the top of the phone to see a reading."
            sm.registerListener(this, prox, SensorManager.SENSOR_DELAY_NORMAL)
        } else {
            proxLabel.text = "Proximity sensor: this phone doesn't report one to apps, so pocket guard does nothing."
        }
        ui.post(refresh)
        if (Prefs.enabled(this)) Compat.start(this)
    }

    override fun onPause() {
        super.onPause()
        getSystemService(SensorManager::class.java).unregisterListener(this)
        ui.removeCallbacks(refresh)
        stopMorse()
        finishLearning(cancelled = true)
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type == Sensor.TYPE_PROXIMITY) {
            val covered = e.values[0] < e.sensor.maximumRange
            proxLabel.text = "Proximity sensor: %.1f (max %.1f) - %s".format(
                e.values[0], e.sensor.maximumRange, if (covered) "COVERED" else "clear"
            )
            return
        }
        val g = force.update(e.values)
        if (g > peak) peak = g
        if (learning && g >= LEARN_MIN_G) {
            val now = SystemClock.elapsedRealtime()
            if (now - learnWindowStart > LEARN_GAP_MS) {      // a new shake starts
                if (learnCur > 0f) learnPeaks.add(learnCur)
                learnWindowStart = now
                learnCur = g
            } else if (g > learnCur) {
                learnCur = g
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private companion object {
        const val LEARN_MIN_G = 1.0f     // ignore anything gentler than this while learning
        const val LEARN_GAP_MS = 250L    // peaks closer than this belong to the same shake
        const val LEARN_SECONDS = 10
    }

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()
}
