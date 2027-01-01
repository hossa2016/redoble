package com.hossa.redoble

import com.hossa.redoble.designsystem.R as DsR

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.SurfaceTexture
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.util.Locale

/** Animaciones de carga: cuál, de qué color y dónde se ven. */
object Charge {
    /** [color] es el de fábrica; [y], [size], [subY]: dónde va el número y el tiempo que falta (en anchos de pantalla desde el centro, arriba es positivo). */
    class Style(val id: String, val name: String, val desc: String, val color: Int, val thumb: Int, val y: Float, val size: Float, val subY: Float)
    val ALL = listOf(
        Style("cristal", "Cápsula de cristal", "Vidrio que se llena, con olas y burbujas", 0xFF1ABFFF.toInt(), R.drawable.thumb_carga_cristal, 0.02f, 0.115f, -0.72f),
        Style("energia", "Energía", "Rayos que suben hasta un núcleo", 0xFF1ABFFF.toInt(), R.drawable.thumb_carga_energia, 0.14f, 0.10f, 0.50f),
        Style("neon", "Anillo de neón", "Un tubo de luz que se cierra al 100 %", 0xFFFF408C.toInt(), R.drawable.thumb_carga_neon, 0.08f, 0.16f, -0.06f),
        Style("lava", "Lava", "Gotas que suben y se funden", 0xFFFF801A.toInt(), R.drawable.thumb_carga_lava, 0.06f, 0.19f, -0.10f),
        Style("auto", "Auto eléctrico", "Se enciende de punta a punta con la carga", 0xFF1ABFFF.toInt(), R.drawable.thumb_carga_auto, 0.40f, 0.16f, 0.27f))
    /** 0 = el color de fábrica de cada animación. */
    val COLORS = listOf(0 to "Original", 0xFF1ABFFF.toInt() to "Azul", 0xFF4DFF73.toInt() to "Verde", 0xFFFF801A.toInt() to "Naranja",
        0xFFFF4036.toInt() to "Rojo", 0xFFFF408C.toInt() to "Rosa", 0xFFB859FF.toInt() to "Lila", 0xFFFFC933.toInt() to "Dorado")

    private fun p(c: Context) = c.getSharedPreferences("redoble", Context.MODE_PRIVATE)
    fun style(c: Context): Style = p(c).getString("cargaEstilo", null).let { id -> ALL.firstOrNull { it.id == id } ?: ALL[0] }
    fun setStyle(c: Context, id: String) = p(c).edit().putString("cargaEstilo", id).apply()
    fun tint(c: Context) = p(c).getInt("cargaColor", 0)
    fun setTint(c: Context, v: Int) = p(c).edit().putInt("cargaColor", v).apply()
    fun color(c: Context) = tint(c).let { if (it == 0) style(c).color else it }
    fun clock(c: Context) = p(c).getBoolean("cargaHora", true)
    fun setClock(c: Context, v: Boolean) = p(c).edit().putBoolean("cargaHora", v).apply()
    /** El toque de luz sobre el fondo animado al conectar el cable. */
    fun pulse(c: Context) = p(c).getBoolean("cargaToque", true)
    fun setPulse(c: Context, v: Boolean) = p(c).edit().putBoolean("cargaToque", v).apply()

    /** En la pantalla de bloqueo, dentro del fondo animado. Se enciende sola para quien eligió usarla mientras carga. */
    fun lock(c: Context) = p(c).getBoolean("cargaBloqueo", Prefs.dreamBg(c) == "charge")
    fun setLock(c: Context, v: Boolean) = p(c).edit().putBoolean("cargaBloqueo", v).apply()
    /** A pantalla completa al conectar el cable: solo en la versión del autor, que trae el permiso. */
    fun full(c: Context) = Edition.ownCars && p(c).getBoolean("cargaCompleta", false)
    fun setFull(c: Context, v: Boolean) = p(c).edit().putBoolean("cargaCompleta", v).apply()
    private var openedAt = 0L
    /** Se conectó el cable (lo avisan el fondo animado y el servicio en vivo; cuenta una sola vez). */
    fun onPlug(c: Context) {
        if (!full(c) || !android.provider.Settings.canDrawOverlays(c)) return
        val now = SystemClock.elapsedRealtime(); synchronized(this) { if (openedAt != 0L && now - openedAt < 4_000L) return; openedAt = now }
        try { c.startActivity(Intent(c, ChargeActivity::class.java).putExtra("sola", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) } catch (e: Exception) { ErrorLog.soft(c, e, "animación de carga") }
    }

    /** Un texto centrado a la altura [y] (en anchos desde el centro), con sombra suave y sin salirse. */
    internal fun put(cv: Canvas, p: Paint, w: Int, h: Int, s: String, y: Float, size: Float, face: android.graphics.Typeface?, ink: Int) {
        val u = w.toFloat(); p.textAlign = Paint.Align.CENTER; p.typeface = face; p.color = ink; p.textSize = size * u
        val m = p.measureText(s); if (m > u * 0.9f) p.textSize *= u * 0.9f / m
        p.setShadowLayer(size * u * 0.22f, 0f, 0f, Color.argb(150, 0, 0, 0))
        cv.drawText(s, u / 2, h / 2f - y * u - (p.ascent() + p.descent()) / 2, p)
    }
    /** El número y lo que falta, sin la hora (el bloqueo ya trae la suya). */
    fun words(c: Context, s: Style, level: Int, w: Int, h: Int): Bitmap {
        val k = minOf(1f, 900f / w); val bw = (w * k).toInt().coerceAtLeast(1); val bh = (h * k).toInt().coerceAtLeast(1)
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        put(cv, p, bw, bh, "$level%", s.y, s.size, font(c, DsR.font.jakarta_light), Color.WHITE)
        put(cv, p, bw, bh, left(c, level, true), s.subY, 0.040f, font(c, DsR.font.jakarta_regular), Color.argb(215, 255, 255, 255))
        return b
    }

    /** «Lista en 42 min», si el teléfono lo calcula; si no, vacío. */
    fun left(c: Context, level: Int, charging: Boolean, ms: Long = try { c.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining() } catch (e: Exception) { -1L }): String {
        if (level >= 100) return I18n.tr(c, "Carga completa")
        if (!charging) return ""
        val m = ((ms + 59_999) / 60_000).toInt()
        return when {
            ms <= 0 || m > 24 * 60 -> I18n.tr(c, "Cargando")
            m < 60 -> I18n.tr(c, "Lista en {} min").replace("{}", "$m")
            else -> I18n.tr(c, "Lista en {h} h {m} min").replace("{h}", "${m / 60}").replace("{m}", "${m % 60}")
        }
    }

    /** El rayo y el porcentaje en blanco, para el toque sobre el fondo. */
    fun badge(ctx: Context, level: Int): Bitmap {
        val b = Bitmap.createBitmap(512, 160, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 118f; typeface = font(ctx, DsR.font.jakarta_regular) }
        val s = "$level %"; val w = p.measureText(s); val x = (512 - w - 66f) / 2
        c.drawPath(bolt(x + 22f, 80f, 50f), p); c.drawText(s, x + 66f, 80f - (p.ascent() + p.descent()) / 2, p)
        return b
    }
    internal fun font(ctx: Context, id: Int) = try { ResourcesCompat.getFont(ctx, id) } catch (e: Exception) { null }
    internal fun bolt(cx: Float, cy: Float, r: Float) = Path().apply {
        moveTo(cx + r * 0.16f, cy - r); lineTo(cx - r * 0.56f, cy + r * 0.16f); lineTo(cx - r * 0.06f, cy + r * 0.16f)
        lineTo(cx - r * 0.18f, cy + r); lineTo(cx + r * 0.56f, cy - r * 0.20f); lineTo(cx + r * 0.05f, cy - r * 0.20f); close()
    }
}

/**
 * La animación de carga con su número, el tiempo que falta y, si se quiere, la hora. Debajo queda la imagen fija, por si la
 * GPU no puede con el dibujo. Con [demo], se mueve aunque no haya cargador.
 */
class ChargeView(ctx: Context, private val demo: Boolean = false, private val compact: Boolean = false) : FrameLayout(ctx), TextureView.SurfaceTextureListener {
    private val still = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    private val tv = TextureView(ctx).apply { alpha = 0f; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
    private val words = Words(ctx)
    private val main = Handler(Looper.getMainLooper())
    private var thread: HandlerThread? = null
    private var gl: Handler? = null
    @Volatile private var style = Charge.style(ctx)
    @Volatile private var color = Charge.color(ctx)
    @Volatile private var level = BatteryMonitor.level(ctx).coerceIn(0, 100)
    @Volatile private var charging = BatteryMonitor.isCharging(ctx)
    @Volatile private var calm = false       // de noche, después de un rato: menos brillo y menos cuadros
    private var clock = Charge.clock(ctx)
    private var dx = 0f; private var dy = 0f

    init {
        setBackgroundColor(Color.BLACK); clipChildren = true
        still.setImageResource(style.thumb)
        addView(still, LayoutParams(-1, -1)); addView(tv, LayoutParams(-1, -1)); addView(words, LayoutParams(-1, -1))
        tv.isOpaque = true; tv.surfaceTextureListener = this; describe()
    }

    private val battery = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { readBattery() } }
    private val quiet = Runnable { calm = true; words.animate().alpha(0.55f).setDuration(Tokens.Motion.SLOW).start(); tv.animate().alpha(0.55f).setDuration(Tokens.Motion.SLOW).start(); still.alpha = 0f }
    /** Cada minuto: la hora, el tiempo que falta y unos píxeles de corrimiento para no marcar la pantalla. */
    private val minute = object : Runnable { override fun run() {
        if (!compact) { val r = java.util.Random(); val d = resources.displayMetrics.density; dx = (r.nextInt(17) - 8) * d; dy = (r.nextInt(25) - 12) * d
            listOf(tv, still).forEach { it.scaleX = 1.05f; it.scaleY = 1.05f; it.translationX = dx; it.translationY = dy }; words.translationX = dx; words.translationY = dy }
        readBattery(); main.postDelayed(this, 60_000L - Now.ms() % 60_000L + 200)
    } }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ContextCompat.registerReceiver(context, battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        main.post(minute); if (!compact) main.postDelayed(quiet, 180_000L)
    }
    override fun onDetachedFromWindow() {
        main.removeCallbacksAndMessages(null)
        try { context.unregisterReceiver(battery) } catch (e: Exception) { ErrorLog.quiet(e, "Charge:unregister") }
        super.onDetachedFromWindow()
    }

    private fun readBattery() { level = BatteryMonitor.level(context).coerceIn(0, 100); charging = BatteryMonitor.isCharging(context); describe(); words.invalidate() }
    private fun describe() { contentDescription = "${I18n.tr(context, style.name)}, $level %" + Charge.left(context, level, charging).let { if (it.isBlank()) "" else ", $it" } }

    /** Aplica lo elegido en los ajustes sin volver a armar la vista. */
    fun reload() {
        val before = style.id; style = Charge.style(context); color = Charge.color(context); clock = Charge.clock(context)
        if (style.id != before) { still.setImageResource(style.thumb); tv.alpha = 0f; gl?.post(rebuild) } else if (!Ui.motionOn(context)) gl?.post(frame)
        describe(); words.invalidate()
    }

    // ---- hilo de dibujo
    private var egl: ChargeEgl? = null
    private var prog: ChargeProgram? = null
    @Volatile private var w = 0
    @Volatile private var h = 0
    private val t0 = SystemClock.uptimeMillis() - 9_000
    private var shown = 0f
    private val rebuild = Runnable { prog = ChargeProgram(context, style.id).takeIf { it.init() }; shown = if (Ui.motionOn(context)) 0f else level / 100f; gl?.let { it.removeCallbacks(frame); it.post(frame) } }
    private val frame: Runnable = object : Runnable { override fun run() {
        val p = prog ?: return; val moving = Ui.motionOn(context); val to = level / 100f
        // Al aparecer, se llena desde cero hasta el nivel de verdad
        shown = if (moving) shown + (to - shown) * 0.055f else to
        try {
            p.draw(w, h, if (moving) ((SystemClock.uptimeMillis() - t0) % 1_800_000L) / 1000f else 9.4f, if (kotlin.math.abs(to - shown) < 0.002f) to else shown, if (demo || charging) 1f else 0f, color)
            egl?.show(); if (!seen) { seen = true; main.post { tv.animate().alpha(1f).setDuration(Tokens.Motion.SLOW).start() } }
        } catch (e: Exception) { ErrorLog.quiet(e, "Charge:frame"); return }
        if (moving) gl?.postDelayed(this, if (calm) 66L else 33L)
    } }
    private var seen = false

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, sw: Int, sh: Int) {
        size(st, sw, sh)
        val t = HandlerThread("carga").apply { start() }; thread = t; val g = Handler(t.looper); gl = g; seen = false
        g.post { try { egl = ChargeEgl(android.view.Surface(st)); if (egl?.ok == true) rebuild.run() } catch (e: Exception) { ErrorLog.quiet(e, "Charge:egl") } }
    }
    /** A dos tercios de la resolución se ve igual y gasta menos de la mitad. */
    private fun size(st: SurfaceTexture, sw: Int, sh: Int) { val k = if (sw > 800) 0.66f else 1f; w = (sw * k).toInt().coerceAtLeast(1); h = (sh * k).toInt().coerceAtLeast(1); st.setDefaultBufferSize(w, h) }
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, sw: Int, sh: Int) { size(st, sw, sh); if (!Ui.motionOn(context)) gl?.post(frame) }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        val t = thread ?: return true; val g = gl; gl = null; thread = null; tv.alpha = 0f
        g?.removeCallbacksAndMessages(null)
        g?.post { try { egl?.release() } catch (e: Exception) { ErrorLog.quiet(e, "Charge:release") }; egl = null; prog = null; st.release(); t.quitSafely() }
        return false
    }

    /** El número, lo que falta y la hora, encima del dibujo. */
    private inner class Words(c: Context) : View(c) {
        private val light = Charge.font(c, DsR.font.jakarta_light); private val regular = Charge.font(c, DsR.font.jakarta_regular)
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }
        private fun put(cv: Canvas, s: String, y: Float, size: Float, face: android.graphics.Typeface?, ink: Int) = Charge.put(cv, p, width, height, s, y, size, face, ink)
        override fun onDraw(cv: Canvas) {
            val s = style; put(cv, "$level%", s.y, s.size, light, Color.WHITE)
            val t = Charge.left(context, level, charging || demo).ifBlank { I18n.tr(context, "Sin cargador") }
            put(cv, t, s.subY, 0.040f, regular, Color.argb(215, 255, 255, 255))
            if (!clock) return
            val loc = I18n.locale(context); val top = height / 2f / width
            val hour = java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Locale.getDefault()).format(Now.date())
            val date = java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(loc, "EEEEdMMMM"), loc).format(Now.date()).replaceFirstChar { it.uppercase(loc) }
            put(cv, hour, top - 0.27f, 0.155f, light, Color.argb(240, 255, 255, 255)); put(cv, date, top - 0.39f, 0.040f, regular, Color.argb(205, 255, 255, 255))
        }
    }
}

/** La animación de carga a pantalla completa, abierta desde la app. Un toque la cierra; al desenchufar, también. */
class ChargeActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val unplugged = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { finish() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val alone = intent.getBooleanExtra("sola", false); if (alone) setTurnScreenOn(true)
        setShowWhenLocked(true); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val v = ChargeView(this, demo = !alone); v.setOnClickListener { finish() }; setContentView(v); hideBars()
        ContextCompat.registerReceiver(this, unplugged, IntentFilter(Intent.ACTION_POWER_DISCONNECTED), ContextCompat.RECEIVER_NOT_EXPORTED)
        // Sin cargador es solo una muestra: no se queda gastando batería
        main.postDelayed({ if (!BatteryMonitor.isCharging(this)) finish() }, 60_000L)
    }
    override fun onDestroy() { main.removeCallbacksAndMessages(null); try { unregisterReceiver(unplugged) } catch (e: Exception) { ErrorLog.quiet(e, "Charge:activity") }; super.onDestroy() }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars() }

    @Suppress("DEPRECATION")
    private fun hideBars() {
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.let {
            it.hide(android.view.WindowInsets.Type.systemBars()); it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
}

/** Página «Carga»: la animación, su color, qué muestra y cómo activarla. */
internal fun MainActivity.chargePlate(): View = LinearLayout(this).apply {
    val a = this@chargePlate; orientation = LinearLayout.VERTICAL
    val view = ChargeView(a, demo = true, compact = true)
    fun gap(v: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(v) }

    addView(ui.plateCard().apply {
        addView(ui.sectionTitle("Animación de carga"))
        val h = ui.dp(420); addView(FrameLayout(a).apply {
            addView(view.apply { clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, ui.dp(24).toFloat()) } } },
                FrameLayout.LayoutParams(h * 9 / 20, h, Gravity.CENTER_HORIZONTAL))
        }, gap(8))
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val cells = ArrayList<Pair<String, View>>(); val name = ui.text("", ui.condSemi, 18f, Ui.HEAD); val desc = ui.text("", ui.cond, 15f, Ui.DIM)
        fun mark() {
            val cur = Charge.style(a); cells.forEach { (id, v) -> val on = id == cur.id; v.isSelected = on; v.foreground = ui.rect(Color.TRANSPARENT, 14f, if (on) ui.accent else Ui.veil(0x22), if (on) 3f else 1f) }
            name.text = I18n.tr(a, cur.name); desc.text = I18n.tr(a, cur.desc)
        }
        Charge.ALL.forEach { s ->
            val img = ImageView(a).apply {
                setImageResource(s.thumb); scaleType = ImageView.ScaleType.CENTER_CROP; background = ui.rect(Color.BLACK, 14f); clipToOutline = true
                contentDescription = I18n.tr(a, s.name); setOnClickListener { tick(); Charge.setStyle(a, s.id); mark(); view.reload() }
            }
            cells += s.id to img; row.addView(img, LinearLayout.LayoutParams(ui.dp(72), ui.dp(124)).apply { marginEnd = ui.dp(10) })
        }
        addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(row) }, gap(14))
        addView(name, gap(10)); addView(desc); mark()
        addView(ui.primary("Ver en grande").apply { setOnClickListener { startActivity(Intent(a, ChargeActivity::class.java)) } }, gap(14))
    })

    addView(ui.plateCard().apply {
        addView(ui.sectionTitle("Color"))
        val dots = ArrayList<Pair<Int, View>>()
        fun mark() { val cur = Charge.tint(a); dots.forEach { (c, v) -> val on = c == cur; (v.parent as? View)?.isSelected = on
            v.background = if (c == 0) android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF1ABFFF.toInt(), 0xFFFF408C.toInt(), 0xFFFF801A.toInt())).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL; setStroke(ui.dp(if (on) 3 else 1), if (on) Ui.HEAD else Ui.veil(0x33)) }
            else ui.oval(c, if (on) Ui.HEAD else Ui.veil(0x33), if (on) 3f else 1f) } }
        Charge.COLORS.chunked(4).forEach { four ->
            addView(LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL
                four.forEach { (c, n) -> addView(FrameLayout(a).apply {
                    val dot = View(a); addView(dot, FrameLayout.LayoutParams(ui.dp(34), ui.dp(34), Gravity.CENTER)); dots += c to dot
                    background = ui.rowBg(); contentDescription = I18n.tr(a, n); setOnClickListener { tick(); Charge.setTint(a, c); mark(); view.reload() }
                }, LinearLayout.LayoutParams(0, ui.dp(52), 1f)) } }, LinearLayout.LayoutParams(-1, -2))
        }
        mark()
        addView(a.switchRow("Mostrar la hora", Charge.clock(a)) { Charge.setClock(a, it); view.reload() }, gap(8))
    }, gap(14))

    val live = ourWallpaper()
    addView(ui.plateCard().apply {
        addView(ui.sectionTitle("En la pantalla de bloqueo"))
        addView(a.switchRow("Mostrarla mientras carga", Charge.lock(a)) { Charge.setLock(a, it) })
        addView(ui.note("Con el cable puesto, tu fondo de bloqueo se convierte en la animación. Al desbloquear o desconectar, vuelve tu fondo.",
            "Funciona con un fondo animado de Glassbloom puesto también en la pantalla de bloqueo. La animación propia de tu teléfono al conectar el cable no se puede cambiar: la de Glassbloom sale cuando esa termina."), gap(6))
        if (!live) addView(ui.primary("Poner fondo animado").apply { setOnClickListener { launchLiveWallpaper() } }, gap(12))
        addView(a.switchRow("Toque de luz al conectar el cable", Charge.pulse(a)) { Charge.setPulse(a, it) }, gap(10))
        addView(ui.note("Una ola de luz sube por tu fondo y el porcentaje aparece unos segundos."), gap(6))
    }, gap(14))

    if (Edition.ownCars) addView(ui.plateCard().apply {
        addView(ui.sectionTitle("A pantalla completa"))
        addView(a.switchRow("Abrirla al conectar el cable", Charge.full(a)) { Charge.setFull(a, it); if (it && !android.provider.Settings.canDrawOverlays(a)) askOverlay(); build() })
        addView(ui.note("Queda encendida hasta que la toques o quites el cable. Solo está en tu versión, no en la de Play Store."), gap(6))
        if (Charge.full(a)) {
            fun need(label: String, ok: Boolean?, go: () -> Unit) { if (ok != true) addView(ui.secondary(label).apply { setOnClickListener { go() } }, gap(10)) }
            need("Permitir mostrar sobre otras apps", android.provider.Settings.canDrawOverlays(a)) { askOverlay() }
            if (AddFlow.isXiaomi()) {
                val both = AddFlow.xiaomiLockscreenAllowed(a) == true && AddFlow.xiaomiBackgroundAllowed(a) == true
                need("Permisos de Xiaomi", both) { openMiuiPermissions() }
                if (!both) addView(ui.note("Activa «Mostrar en la pantalla de bloqueo» y «Abrir ventanas nuevas mientras se ejecuta en segundo plano»."), gap(6))
            }
        }
    }, gap(14))

    addView(ui.plateCard().apply {
        addView(ui.sectionTitle("Como protector de pantalla"))
        addView(ui.note("Sale sola cuando el teléfono está cargando y la pantalla se va a apagar. Un toque la quita.",
            "Es un protector de pantalla de Android: hay que elegir Glassbloom una vez en los ajustes del teléfono. A los tres minutos baja el brillo para gastar menos."))
        if (AddFlow.isXiaomi()) addView(ui.note("Muchos Xiaomi no muestran este ajuste. Si no lo ves, usa la pantalla de bloqueo."), gap(6))
        val ready = Prefs.dreamBg(a) == "charge"
        addView(ui.secondary(if (ready) "Abrir el ajuste del teléfono" else "Usarla como protector").apply { setOnClickListener { Prefs.setDreamBg(a, "charge"); openDreamSettings() } }, gap(12))
        if (ready) addView(ui.textButton("Volver a la hora y el clima").apply { setOnClickListener { val keep = Charge.lock(a); Prefs.setDreamBg(a, "wall"); Charge.setLock(a, keep); build() } }, gap(8))
    }, gap(14))
}

/** El permiso de Android para abrir la animación desde segundo plano (solo versión del autor). */
private fun MainActivity.askOverlay() {
    try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName"))) } catch (e: Exception) { openMiuiPermissions() }
}

/** El ajuste del protector de pantalla o, si el teléfono no lo abre, los pasos. */
internal fun MainActivity.openDreamSettings() {
    val ok = try { startActivity(Intent(android.provider.Settings.ACTION_DREAM_SETTINGS)); true } catch (e: Exception) { false }
    if (!ok) ui.sheet("Activar el protector de pantalla",
        "Tu teléfono no abrió el ajuste directamente. Búscalo así:\n\n" +
        "1. Abre Ajustes y busca «Protector de pantalla» (o «Salvapantallas»).\n" +
        "2. Elige Glassbloom.\n" +
        "3. En «Cuándo empezar», elige «Mientras se carga».\n\n" +
        "Si tu versión de HyperOS no tiene esa opción, el teléfono no admite protectores de pantalla.",
        dismissLabel = "Listo")
}
