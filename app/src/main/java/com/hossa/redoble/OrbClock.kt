package com.hossa.redoble

import com.hossa.redoble.designsystem.R as DsR

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.content.res.ResourcesCompat
import java.util.Date
import java.util.Locale

/**
 * Reloj "siempre activa" de Líquido: fondo negro (gasta poco en pantallas OLED),
 * una esfera de vidrio con la hora, y debajo fecha, clima y batería.
 * Se corre unos píxeles cada minuto para no marcar la pantalla.
 */
class OrbClockView(ctx: Context) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val light = try { ResourcesCompat.getFont(ctx, DsR.font.jakarta_light) } catch (e: Exception) { null }
    private val regular = try { ResourcesCompat.getFont(ctx, DsR.font.jakarta_regular) } catch (e: Exception) { null }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val timeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = light }
    private val timeLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = light; style = Paint.Style.STROKE
    }
    private val info = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = regular }
    private var dx = 0f
    private var dy = 0f
    private val started = System.currentTimeMillis()
    /** El teléfono está tapado (bolsillo, boca abajo): no se dibuja nada. */
    var covered = false
        set(v) { field = v; invalidate() }
    private val fs get() = resources.configuration.fontScale.coerceIn(0.85f, 1.6f)

    private var batt = -1
    private var weather = ""
    private val tick = object : Runnable {
        override fun run() {
            batt = battery(); weather = Prefs.weatherNow(context).trim()
            val r = java.util.Random()
            dx = (r.nextInt(25) - 12) * d
            dy = (r.nextInt(41) - 20) * d
            invalidate()
            postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 200)
        }
    }

    init {
        setBackgroundColor(Color.BLACK)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }

    fun talkBack() = try {
        (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager).isTouchExplorationEnabled
    } catch (e: Exception) { false }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    private fun timeText(): String {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        return java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    private fun dateText(): String {
        // En el idioma de la app (no siempre el del teléfono)
        val loc = I18n.locale(context)
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(loc, "EEEEdMMMM")
        return java.text.SimpleDateFormat(pattern, loc).format(Date())
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(loc) else it.toString() }
    }

    private fun battery(): Int = try {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (level < 0 || scale <= 0) -1 else level * 100 / scale
    } catch (e: Exception) { -1 }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f || covered) return
        val r = minOf(w * 0.36f, h * 0.22f)
        val cx = w / 2 + dx
        val cy = h * 0.40f + dy

        // Esfera: luz azul desde abajo, reflejo blanco arriba a la izquierda y borde de vidrio
        // Los degradados se crean una vez por posición (se mueve cada minuto), no en cada cuadro
        val key = "$cx|$cy|$r"
        if (key != glowKey) {
            glowKey = key
            glowLow = RadialGradient(cx, cy + r * 1.2f, r * 1.45f,
                intArrayOf(Color.argb(140, 90, 170, 255), Color.argb(46, 40, 90, 200), Color.argb(0, 0, 0, 0)),
                floatArrayOf(0f, 0.45f, 0.72f), Shader.TileMode.CLAMP)
            glowHigh = RadialGradient(cx - r * 0.3f, cy - r * 0.5f, r * 0.7f,
                Color.argb(80, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        }
        fill.shader = glowLow
        canvas.drawCircle(cx, cy, r, fill)
        fill.shader = glowHigh
        canvas.drawCircle(cx, cy, r, fill)
        fill.shader = null
        ring.strokeWidth = 6 * d
        ring.color = Color.argb(30, 70, 140, 255)
        canvas.drawCircle(cx, cy, r + 3 * d, ring)
        ring.strokeWidth = 1.5f * d
        ring.color = Color.argb(200, 170, 215, 255)
        canvas.drawCircle(cx, cy, r, ring)

        // Hora: número de vidrio (casi transparente con contorno claro)
        val t = timeText()
        val size = r * 0.56f
        timeFill.textSize = size; timeLine.textSize = size
        timeLine.strokeWidth = 1.2f * d
        val base = cy - (timeFill.descent() + timeFill.ascent()) / 2
        timeFill.color = Color.argb(28, 255, 255, 255)
        canvas.drawText(t, cx, base, timeFill)
        timeLine.color = Color.argb(235, 190, 225, 255)
        canvas.drawText(t, cx, base, timeLine)

        // Fecha, clima y batería
        info.textSize = 15 * d * fs
        info.color = Color.argb(210, 255, 255, 255)
        val date = dateText()
        canvas.drawText(date, cx, cy + r + 40 * d, info)
        val wx = weather
        val b = batt
        val line = listOfNotNull(wx.takeIf { it.isNotEmpty() }, if (b >= 0) "$b %" else null).joinToString("  ·  ")
        info.textSize = 13 * d * fs
        info.color = Color.argb(170, 255, 255, 255)
        if (line.isNotEmpty()) canvas.drawText(line, cx, cy + r + 64 * d, info)
        // La ayuda para salir se mueve con todo lo demás y desaparece a los 10 s (no marca la pantalla)
        if (System.currentTimeMillis() - started < 10_000L) {
            info.color = Color.argb(120, 255, 255, 255)
            canvas.drawText(I18n.tr(context, if (talkBack()) "Toca para salir" else "Toca dos veces para salir"), cx, h - 48 * d + dy, info)
            postInvalidateDelayed(10_500L)
        }

        // Para TalkBack: solo se cambia cuando cambia el texto (no en cada cuadro)
        val desc = "$t, $date" + if (line.isNotEmpty()) ", $line" else ""
        if (desc != lastDesc) { lastDesc = desc; post { contentDescription = desc } }
    }
    private var glowKey = ""
    private var glowLow: Shader? = null
    private var glowHigh: Shader? = null
    private var lastDesc = ""
}

/**
 * Pantalla siempre activa de Prisma: se abre desde el botón del panel o desde la app,
 * se ve encima de la pantalla de bloqueo y mantiene la pantalla encendida con poco brillo
 * y la menor frecuencia de pantalla disponible. Se apaga sola: al desenchufar, al pasar
 * el tiempo elegido sin cargador, o si el teléfono queda tapado (bolsillo) unos segundos.
 */
class AlwaysOnActivity : Activity(), android.hardware.SensorEventListener {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private lateinit var orb: OrbClockView
    private var sensors: android.hardware.SensorManager? = null
    private val timeout = Runnable { finish() }
    private val pocket = Runnable { finish() }

    private val power = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_DISCONNECTED -> finish()
                Intent.ACTION_POWER_CONNECTED -> main.removeCallbacks(timeout)
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = 0.05f
            lowestRefreshMode()?.let { preferredDisplayModeId = it }
        }
        orb = OrbClockView(this)
        val taps = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean { if (orb.talkBack()) finish(); return true }
            override fun onDoubleTap(e: MotionEvent): Boolean { finish(); return true }
        })
        orb.setOnTouchListener { view, e ->
            if (e.action == MotionEvent.ACTION_UP) view.performClick()
            taps.onTouchEvent(e)
        }
        // Con TalkBack, el toque de «activar» llega como clic: sale
        orb.setOnClickListener { if (orb.talkBack()) finish() }
        setContentView(orb)
        hideBars()
        val f = IntentFilter().apply { addAction(Intent.ACTION_POWER_DISCONNECTED); addAction(Intent.ACTION_POWER_CONNECTED) }
        androidx.core.content.ContextCompat.registerReceiver(this, power, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        // Sin cargador y con poca batería no se abre: la pantalla encendida es lo que más gasta
        if (!charging() && BatteryMonitor.level(this) in 0..19) {
            android.widget.Toast.makeText(this, I18n.tr(this, "Batería baja: abre la siempre activa con 20 % o más, o con el cargador."), android.widget.Toast.LENGTH_LONG).show()
            finish(); return
        }
        // Con cargador no hay tiempo (se apaga al desenchufar); sin cargador, 10 o 30 min
        val mins = Prefs.aodMinutes(this).let { if (it == 30) 30 else 10 }
        if (!charging()) main.postDelayed(timeout, mins * 60_000L)
    }

    override fun onResume() {
        super.onResume()
        sensors = getSystemService(Context.SENSOR_SERVICE) as? android.hardware.SensorManager
        sensors?.getDefaultSensor(android.hardware.Sensor.TYPE_PROXIMITY)?.let {
            sensors?.registerListener(this, it, android.hardware.SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        sensors?.unregisterListener(this)
        main.removeCallbacks(pocket)
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacks(timeout); main.removeCallbacks(pocket)
        try { unregisterReceiver(power) } catch (e: Exception) { ErrorLog.quiet(e, "OrbClock:236") }
        super.onDestroy()
    }

    override fun onSensorChanged(e: android.hardware.SensorEvent) {
        val near = e.values.isNotEmpty() && e.values[0] < minOf(e.sensor.maximumRange, 3f)
        orb.covered = near
        main.removeCallbacks(pocket)
        if (near) main.postDelayed(pocket, 5_000L)
    }

    override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) { }

    private fun charging(): Boolean = try {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    } catch (e: Exception) { false }

    /** El modo de pantalla con menos cuadros por segundo y la misma resolución (paneles LTPO). */
    @Suppress("DEPRECATION")
    private fun lowestRefreshMode(): Int? = try {
        val disp = windowManager.defaultDisplay
        val cur = disp.mode
        disp.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
            .minByOrNull { it.refreshRate }?.takeIf { it.modeId != cur.modeId }?.modeId
    } catch (e: Exception) { null }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(android.view.WindowInsets.Type.systemBars())
                it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    companion object {
        fun intent(ctx: Context) = Intent(ctx, AlwaysOnActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
