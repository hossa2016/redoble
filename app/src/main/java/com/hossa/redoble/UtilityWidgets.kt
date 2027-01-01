package com.hossa.redoble

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.graphics.ColorUtils
import java.time.Instant
import java.time.ZoneId

// ---------------------------------------------------------------------------- Enfoque

/** Temporizador para estudiar o trabajar por tandas: un rato de enfoque, un descanso, y cada cuatro uno largo. */
object Focus {
    const val GO = "com.hossa.glassbloom.FOCUS_GO"
    const val RESET = "com.hossa.glassbloom.FOCUS_RESET"
    const val SKIP = "com.hossa.glassbloom.FOCUS_SKIP"
    const val END = "com.hossa.glassbloom.FOCUS_END"
    val ACTIONS = setOf(GO, RESET, SKIP, END)
    const val ROUNDS = 4
    /** Minutos de enfoque, descanso y descanso largo. */
    class Plan(val key: String, val work: Int, val rest: Int, val long: Int)
    val PLANS = listOf(Plan("corto", 15, 3, 10), Plan("normal", 25, 5, 15), Plan("largo", 50, 10, 20))
    fun plan(ctx: Context) = Prefs.p(ctx).getString("focusPlan", "normal").let { k -> PLANS.firstOrNull { it.key == k } ?: PLANS[1] }
    fun setPlan(ctx: Context, k: String) { Prefs.p(ctx).edit().putString("focusPlan", k).commit(); start(ctx) }

    /** [end]: cuándo termina (0 = en pausa); [left]: lo que falta si está en pausa; [done]: tandas cumplidas hoy. */
    data class State(val work: Boolean, val round: Int, val end: Long, val left: Long, val done: Int) {
        val running get() = end > 0
        fun left(now: Long) = if (running) (end - now).coerceAtLeast(0) else left
    }
    private fun sp(ctx: Context) = ctx.getSharedPreferences("enfoque", Context.MODE_PRIVATE)
    fun total(ctx: Context, s: State): Long = plan(ctx).let { p -> (if (s.work) p.work else if (s.round % ROUNDS == 0) p.long else p.rest) * 60_000L }
    fun state(ctx: Context): State = sp(ctx).let { p -> val work = p.getBoolean("work", true); val round = p.getInt("round", 1).coerceIn(1, ROUNDS); val s = State(work, round, p.getLong("end", 0), 0, if (p.getLong("day", 0) == todayNum()) p.getInt("done", 0) else 0)
        s.copy(left = p.getLong("left", -1).let { if (it < 0) total(ctx, s) else it.coerceAtMost(total(ctx, s)) }) }
    private fun save(ctx: Context, s: State) { sp(ctx).edit().putBoolean("work", s.work).putInt("round", s.round).putLong("end", s.end).putLong("left", s.left).putInt("done", s.done).putLong("day", todayNum()).commit() }
    /** Al principio de la primera tanda, sin correr (se conservan las cumplidas hoy). */
    private fun start(ctx: Context) { val s = State(true, 1, 0, 0, state(ctx).done); save(ctx, s.copy(left = total(ctx, s))); disarm(ctx) }

    private fun next(ctx: Context, s: State, counts: Boolean): State {
        val n = if (s.work) State(false, s.round, 0, 0, s.done + if (counts) 1 else 0) else State(true, s.round % ROUNDS + 1, 0, 0, s.done); return n.copy(left = total(ctx, n))
    }
    @Synchronized fun handle(ctx: Context, action: String?) {
        if (settle(ctx) && action == END) return
        val s = state(ctx); val now = Now.ms()
        when (action) {
            GO -> if (s.running) { save(ctx, s.copy(end = 0, left = s.left(now))); disarm(ctx) } else { save(ctx, s.copy(end = now + s.left)); arm(ctx); ctx.getSystemService(NotificationManager::class.java).cancel(NOTE) }
            // Un toque vuelve al inicio de la tanda; otro, al inicio de todo
            RESET -> if (!s.running && s.left == total(ctx, s)) start(ctx) else { save(ctx, s.copy(end = 0, left = total(ctx, s))); disarm(ctx) }
            SKIP -> { save(ctx, next(ctx, s, false)); disarm(ctx) }
        }
    }
    /** Si el tiempo ya se cumplió, pasa a lo siguiente y avisa. Devuelve si cambió algo. */
    @Synchronized fun settle(ctx: Context): Boolean {
        val s = state(ctx); val late = Now.ms() - s.end; if (!s.running || late < 0) return false
        val n = next(ctx, s, true); save(ctx, n); disarm(ctx); if (late < 20 * 60_000L) tell(ctx, n); return true
    }

    // ---- La hora de terminar
    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, 9100, RockWidget.internal(ctx, END), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    /** Android solo deja avisar al segundo a las apps sin restricción de batería; a las demás, con un margen de minutos. */
    fun exact(ctx: Context) = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    @SuppressLint("ScheduleExactAlarm", "MissingPermission")
    fun arm(ctx: Context) {
        val s = state(ctx); if (!s.running) return; val am = ctx.getSystemService(AlarmManager::class.java)
        try { if (exact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.end, pi(ctx)) else am.setWindow(AlarmManager.RTC_WAKEUP, s.end, 60_000L, pi(ctx)) }
        catch (e: SecurityException) { am.setWindow(AlarmManager.RTC_WAKEUP, s.end, 60_000L, pi(ctx)) }
        // Con la app despierta (fondo animado, pantalla encendida) termina justo a tiempo, y el anillo avanza cada minuto
        val app = ctx.applicationContext; beat?.let { Draw.handler.removeCallbacks(it) }
        val r = object : Runnable { override fun run() { val now = state(app); if (!now.running) return; val ended = settle(app); if (ended || WidgetUpdates.screenOn(app)) { previewCache.remove("focus"); FocusWidget.updateAll(app) }; if (!ended) Draw.handler.postDelayed(this, wait(app)) } }
        beat = r; Draw.handler.postDelayed(r, wait(app))
    }
    private fun wait(ctx: Context) = (state(ctx).left(Now.ms()) + 300).coerceIn(300, 60_000)
    @Volatile private var beat: Runnable? = null
    val beating get() = beat != null
    private fun disarm(ctx: Context) { ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx)); beat?.let { Draw.handler.removeCallbacks(it) }; beat = null }

    // ---- El aviso
    private const val NOTE = 341
    fun canTell(ctx: Context) = Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    private fun tell(ctx: Context, n: State) {
        if (!canTell(ctx)) return
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java); if (nm.getNotificationChannel("enfoque") == null) nm.createNotificationChannel(NotificationChannel("enfoque", I18n.tr(ctx, "Enfoque"), NotificationManager.IMPORTANCE_HIGH))
            val min = (total(ctx, n) / 60_000).toString(); val go = PendingIntent.getBroadcast(ctx, 9101, RockWidget.internal(ctx, GO), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(NOTE, NotificationCompat.Builder(ctx, "enfoque").setSmallIcon(R.drawable.ic_app).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_HIGH).setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentTitle(I18n.tr(ctx, if (n.work) "Terminó el descanso" else "¡Tanda cumplida!")).setContentText(I18n.tr(ctx, if (n.work) "Sigue una tanda de {} minutos." else "Descansa {} minutos.").replace("{}", min))
                .addAction(0, I18n.tr(ctx, if (n.work) "Empezar a enfocarme" else "Empezar el descanso"), go).setAutoCancel(true).setTimeoutAfter(30 * 60_000L).setContentIntent(Kit.openApp(ctx, 9102) { putExtra("ficha", "focus") }).build())
        } catch (e: Exception) { ErrorLog.quiet(e, "Focus.tell") }
    }
    /** «Enfoque 2 de 4», «Descanso» o «Descanso largo». */
    fun label(ctx: Context, s: State) = if (s.work) I18n.tr(ctx, "Enfoque {} de 4").replace("{}", s.round.toString()) else I18n.tr(ctx, if (s.round % ROUNDS == 0) "Descanso largo" else "Descanso")
    fun clock(ms: Long): String { val t = (ms + 999) / 1000; return String.format(java.util.Locale.ROOT, "%02d:%02d", t / 60, t % 60) }
}

class FocusWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        if (id >= 0 && !Kit.capturing()) { Focus.settle(ctx); if (Focus.state(ctx).running && !Focus.beating) Focus.arm(ctx) }
        val sz = Kit.size(ctx, mgr, id, 170, 180); Kit.push(mgr, id, views(ctx, sz, Focus.state(ctx), Focus.total(ctx, Focus.state(ctx))))
    }

    class Spots { val time = RectF(); var size = 0f; val buttons = ArrayList<RectF>() }
    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, FocusWidget::class.java)

        fun views(ctx: Context, sz: Kit.Size, s: Focus.State, total: Long): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_clocks); v.removeAllViews(R.id.app_layer); v.removeAllViews(R.id.clock_layer); val spots = Spots(); val left = s.left(Now.ms())
            v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, s, left, total, spots)); v.setViewVisibility(R.id.clock_layer, if (s.running) View.VISIBLE else View.GONE)
            if (s.running) {   // Los segundos los cuenta el sistema, sin despertar la app
                val k = ctx.resources.displayMetrics.density * sz.wDp / sz.w; val p = pen(ctx, spots.size); val top = spots.time.bottom + p.fontMetrics.ascent
                v.addView(R.id.clock_layer, RemoteViews(ctx.packageName, R.layout.focus_count).apply {
                    setViewPadding(R.id.clock_box, (spots.time.left * k).toInt().coerceAtLeast(0), (top * k).toInt().coerceAtLeast(0), ((sz.w - spots.time.right) * k).toInt().coerceAtLeast(0), 0)
                    setTextViewTextSize(R.id.clock_text, TypedValue.COMPLEX_UNIT_PX, spots.size * k); setChronometerCountDown(R.id.clock_text, true); setChronometer(R.id.clock_text, SystemClock.elapsedRealtime() + left, null, true)
                })
            }
            v.setContentDescription(R.id.canvas_root, Focus.label(ctx, s) + ", " + I18n.tr(ctx, "faltan {} min").replace("{}", ((left + 59_999) / 60_000).toString())); v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 9103) { putExtra("ficha", "focus") })
            listOf(Focus.RESET to "Reiniciar", Focus.GO to if (s.running) "Pausar" else "Empezar", Focus.SKIP to "Pasar a lo siguiente").forEachIndexed { i, (act, name) -> v.tapAt(ctx, sz, spots.buttons[i], Kit.action(ctx, 9110 + i, act), I18n.tr(ctx, name), 36f) }
            return v
        }

        fun draw(ctx: Context, sz: Kit.Size, s: Focus.State, left: Long, total: Long, spots: Spots = Spots()): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA0); val w = rect.width(); val h = rect.height(); val pad = minOf(w, h) * 0.085f; val wide = w > h * 1.4f
            val col = if (s.work) ColorUtils.blendARGB(Themes.current(ctx).accent(ctx), Color.WHITE, 0.18f) else 0xFF6FE3CB.toInt()
            // Cuadrado: el anillo arriba y los botones debajo. A lo ancho: el anillo a la izquierda
            val bh = if (wide) minOf(h * 0.3f, 46 * dp) else minOf(h * 0.21f, 44 * dp); val r = if (wide) h / 2 - pad else minOf(w / 2 - pad, (h - pad * 2.4f - bh) / 2); val cx = if (wide) rect.left + pad + r else rect.centerX(); val cy = if (wide) rect.centerY() else rect.top + pad + r
            val st = r * 0.115f; val o = RectF(cx - r + st / 2, cy - r + st / 2, cx + r - st / 2, cy + r - st / 2); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = st; strokeCap = Paint.Cap.ROUND; color = Color.argb(44, 255, 255, 255) }
            c.drawOval(o, p); val sweep = 360f * (left.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f); p.color = col; if (s.running) p.setShadowLayer(st * 0.9f, 0f, 0f, ColorUtils.setAlphaComponent(col, 150)); if (sweep > 0.5f) c.drawArc(o, -90f, sweep, false, p); p.clearShadowLayer(); p.style = Paint.Style.FILL
            // La hora en el centro; debajo, en qué va (a lo ancho eso pasa a la derecha)
            val inner = (r - st) * 2; val ts = pen(ctx, inner * 0.34f, align = Paint.Align.CENTER); Kit.fit(ts, "00:00", ts.textSize, inner * 0.84f); val b = android.graphics.Rect(); ts.getTextBounds("0", 0, 1, b); val base = cy + b.height() / 2f - if (wide) 0f else inner * 0.06f
            spots.time.set(cx - r, base - b.height(), cx + r, base); spots.size = ts.textSize; if (!s.running) c.drawText(Focus.clock(left), cx, base, ts)
            val name = Focus.label(ctx, s); val done = I18n.tr(ctx, "Hoy: {}").replace("{}", s.done.toString())
            val L = if (wide) cx + r + pad * 1.4f else rect.left + pad; val R = rect.right - pad
            if (wide) { val fs = minOf(h * 0.155f, 22 * dp); c.line(pen(ctx, fs), name, L, rect.top + pad + fs * 0.95f, fs, R - L); dots(c, s, L, rect.top + pad + fs * 1.75f, fs * 0.42f, col); if (h > 96 * dp) c.line(pen(ctx, fs * 0.76f, Color.argb(225, 255, 255, 255), false), done, L + fs * 4.7f, rect.top + pad + fs * 2.02f, fs * 0.76f, R - L - fs * 4.7f) }
            else { val fs = inner * 0.105f; c.line(pen(ctx, fs, Color.argb(235, 255, 255, 255), false, Paint.Align.CENTER), name, cx, base + fs * 1.55f, fs, inner * 0.8f); dots(c, s, cx - fs * 1.95f, base + fs * 2.35f, fs * 0.42f, col) }
            // Botones: reiniciar, empezar o pausar, y pasar a lo siguiente
            val by = rect.bottom - pad - bh / 2; val bx = (L + R) / 2; val gap = minOf((R - L) / 3, bh * 1.35f)
            for (i in 0..2) {
                val x = bx + (i - 1) * gap; val q = minOf(if (i == 1) bh / 2 else bh * 0.42f, gap * 0.48f); spots.buttons += RectF(x - q, by - q, x + q, by + q); p.color = if (i == 1) col else Color.argb(44, 255, 255, 255); c.drawCircle(x, by, q, p); val k = q * 0.36f; p.color = if (i == 1) 0xFF10141C.toInt() else Color.WHITE
                when (i) {
                    0 -> { p.style = Paint.Style.STROKE; p.strokeWidth = k * 0.34f; val a = RectF(x - k, by - k, x + k, by + k); c.drawArc(a, -50f, 300f, false, p); p.style = Paint.Style.FILL; val ax = x + k * 0.64f; val ay = by - k * 0.77f; c.drawPath(Path().apply { moveTo(ax - k * 0.75f, ay - k * 0.1f); lineTo(ax + k * 0.35f, ay - k * 0.6f); lineTo(ax + k * 0.3f, ay + k * 0.55f); close() }, p) }
                    1 -> if (s.running) { c.drawRoundRect(RectF(x - k * 0.85f, by - k, x - k * 0.25f, by + k), k * 0.15f, k * 0.15f, p); c.drawRoundRect(RectF(x + k * 0.25f, by - k, x + k * 0.85f, by + k), k * 0.15f, k * 0.15f, p) } else c.drawPath(Path().apply { moveTo(x - k * 0.6f, by - k * 1.05f); lineTo(x + k * 1.05f, by); lineTo(x - k * 0.6f, by + k * 1.05f); close() }, p)
                    else -> { c.drawPath(Path().apply { moveTo(x - k * 0.8f, by - k * 0.9f); lineTo(x + k * 0.5f, by); lineTo(x - k * 0.8f, by + k * 0.9f); close() }, p); c.drawRect(x + k * 0.5f, by - k * 0.9f, x + k * 0.85f, by + k * 0.9f, p) }
                }
            }
            return out
        }
        /** Un punto por tanda: las hechas, llenas. */
        private fun dots(c: Canvas, s: Focus.State, x: Float, y: Float, r: Float, col: Int) { val p = Paint(Paint.ANTI_ALIAS_FLAG); for (i in 1..Focus.ROUNDS) { p.color = if (i < s.round || (i == s.round && !s.work)) col else Color.argb(if (i == s.round) 190 else 70, 255, 255, 255); c.drawCircle(x + r + (i - 1) * r * 2.55f, y, r * 0.8f, p) } }
    }
}

internal fun MainActivity.focusPlate(): View {
    val a = this; val card = ui.plateCard(); val s = Focus.state(this); fun act(x: String) { Focus.handle(a, x); after(FocusWidget::class.java, "focus") }
    card.addView(ui.sectionTitle("Tus tandas")); card.addView(ui.note("Cuatro tandas de enfoque con descansos cortos; después de la cuarta, uno largo. Cambiar el plan empieza de nuevo."))
    card.addView(ui.segmented(Focus.PLANS.map { it.key to "${it.work} + ${it.rest}" }, Focus.plan(this).key) { Focus.setPlan(a, it); after(FocusWidget::class.java, "focus") }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(ui.text(Focus.label(this, s) + "  ·  " + Focus.clock(s.left(Now.ms())) + "  ·  " + I18n.tr(this, "Hoy: {}").replace("{}", s.done.toString()), ui.condSemi, 18f, Ui.HEAD), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    card.addView(ui.primary(if (s.running) "Pausar" else "Empezar").apply { setOnClickListener { if (!s.running) askNotifications(); act(Focus.GO) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(ui.secondary("Reiniciar").apply { setOnClickListener { act(Focus.RESET) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    if (!Focus.canTell(this)) card.addView(ui.actionRow("Permitir el aviso al terminar", R.drawable.ic_info, I18n.tr(this, "Sin él, el widget cambia pero no suena")).apply { setOnClickListener { askNotifications() } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    if (!Focus.exact(this)) card.addView(ui.actionRow("Avisar a la hora justa", R.drawable.ic_bolt, I18n.tr(this, "Quita la restricción de batería; si no, puede tardar unos minutos")).apply { setOnClickListener {
        try { startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (e: Exception) { openAppInfo() } } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    return card
}

// ---------------------------------------------------------------------------- Tu año

/** Cuánto va del año: un punto por día, o una barra. */
class YearWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 140); val v = RemoteViews(ctx.packageName, R.layout.widget_canvas); val (b, text) = draw(ctx, sz, Now.ms(), bars(ctx)); v.setImageViewBitmap(R.id.canvas_img, b); v.setContentDescription(R.id.canvas_img, text)
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 795) { putExtra("ficha", "year") }); Kit.push(mgr, id, v)
    }

    companion object {
        fun bars(ctx: Context) = Prefs.p(ctx).getBoolean("yearBar", false)
        fun setBars(ctx: Context, on: Boolean) = Prefs.p(ctx).edit().putBoolean("yearBar", on).commit()
        /** Día del año, días que tiene y cuánto va (0..1, con la hora). */
        fun progress(ms: Long, zone: ZoneId = ZoneId.systemDefault()): Triple<Int, Int, Float> { val t = Instant.ofEpochMilli(ms).atZone(zone); val n = t.toLocalDate().lengthOfYear(); return Triple(t.dayOfYear, n, (t.dayOfYear - 1 + t.hour / 24f + t.minute / 1440f) / n) }
        /** Con un decimal y sin redondear hacia arriba: el 31 de diciembre todavía no es 100 %. */
        fun percent(ctx: Context, f: Float) = String.format(I18n.locale(ctx), "%.1f", Math.floor(f * 1000.0) / 10) + " %"

        fun draw(ctx: Context, sz: Kit.Size, now: Long, bar: Boolean): Pair<Bitmap, String> {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA0); val w = rect.width(); val h = rect.height(); val pad = minOf(w, h) * 0.11f; val wide = w > h * 1.5f; val L = rect.left + pad; val R = rect.right - pad; val T = rect.top + pad; val B = rect.bottom - pad
            val (day, n, f) = progress(now); val left = n - day; val year = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).year.toString(); val pct = percent(ctx, f); val col = ColorUtils.blendARGB(Themes.current(ctx).accent(ctx), Color.WHITE, 0.15f)
            val rest = if (left == 0) I18n.tr(ctx, "Último día del año") else if (left == 1) I18n.tr(ctx, "Falta 1 día") else I18n.tr(ctx, "Faltan {} días").replace("{}", left.toString()); val dim = Color.argb(225, 255, 255, 255); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (bar || h < 84 * dp) {
                val fs = minOf(h * 0.145f, w * 0.085f, 20 * dp); c.line(pen(ctx, fs), year, L, T + fs * 0.85f, fs, R - L); c.line(pen(ctx, fs * 0.82f, dim, false, if (wide) Paint.Align.RIGHT else Paint.Align.LEFT), rest, if (wide) R else L, if (wide) T + fs * 0.85f else B, fs * 0.82f, if (wide) (R - L) * 0.7f else R - L)
                val bh = minOf(h * 0.11f, 16 * dp); val by = if (wide) B - bh else B - fs * 1.35f - bh; val big = minOf((by - T - fs * 1.1f) * 0.86f, w * 0.25f); val bp = pen(ctx, big); Kit.fit(bp, pct, big, R - L); c.drawText(pct, L, (T + fs * 1.1f + by) / 2 + bp.textSize * 0.36f, bp)
                p.color = Color.argb(44, 255, 255, 255); c.drawRoundRect(RectF(L, by, R, by + bh), bh / 2, bh / 2, p); p.color = Color.WHITE; p.shader = LinearGradient(L, 0f, R, 0f, ColorUtils.blendARGB(col, 0xFF6FA8FF.toInt(), 0.45f), col, Shader.TileMode.CLAMP); c.drawRoundRect(RectF(L, by, maxOf(L + bh, L + (R - L) * f), by + bh), bh / 2, bh / 2, p); p.shader = null
            } else {
                val fs = if (wide) minOf(h * 0.13f, 19 * dp) else minOf(w * 0.085f, h * 0.085f, 20 * dp).coerceAtLeast(10 * dp); val g = if (wide) {
                    val lw = (R - L) * 0.37f; c.line(pen(ctx, fs), year, L, T + fs * 0.85f, fs, lw); val bp = pen(ctx, minOf(h * 0.27f, lw * 0.36f)); Kit.fit(bp, pct, bp.textSize, lw); c.drawText(pct, L, rect.centerY() + bp.textSize * 0.42f, bp); c.line(pen(ctx, fs * 0.84f, dim, false), rest, L, B, fs * 0.84f, lw); RectF(L + lw + pad * 1.1f, T, R, B)
                } else { c.line(pen(ctx, fs), year, L, T + fs * 0.85f, fs, (R - L) * 0.45f); c.line(pen(ctx, fs, col, align = Paint.Align.RIGHT), pct, R, T + fs * 0.85f, fs, (R - L) * 0.52f); c.line(pen(ctx, fs * 0.84f, dim, false), rest, L, B, fs * 0.84f, R - L); RectF(L, T + fs * 1.45f, R, B - fs * 1.3f) }
                // Tantas columnas como dejen los puntos redondos y lo más grandes posible
                var cols = 1; var best = 0f; for (k in 7..73) { val s = minOf(g.width() / k, g.height() / ((n + k - 1) / k)); if (s > best) { best = s; cols = k } }; val rows = (n + cols - 1) / cols; val sx = g.width() / cols; val sy = minOf(g.height() / rows, sx * 1.35f); val y0 = g.centerY() - sy * rows / 2; val r = minOf(sx, sy) * 0.36f
                for (i in 0 until n) { val x = g.left + sx * (i % cols + 0.5f); val y = y0 + sy * (i / cols + 0.5f); p.color = if (i + 1 < day) ColorUtils.setAlphaComponent(col, 205) else if (i + 1 == day) Color.WHITE else Color.argb(50, 255, 255, 255); c.drawCircle(x, y, if (i + 1 == day) r * 1.3f else r, p) }
            }
            return out to "$year, $pct. $rest"
        }
    }
}

internal fun MainActivity.yearPlate(): View = ui.plateCard().apply {
    val a = this@yearPlate; addView(ui.sectionTitle("Cómo se ve")); addView(ui.segmented(listOf("puntos" to "Un punto por día", "barra" to "Barra"), if (YearWidget.bars(a)) "barra" else "puntos") { YearWidget.setBars(a, it == "barra"); after(YearWidget::class.java, "year") }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
}

// ---------------------------------------------------------------------------- Estado del teléfono

/** Lo que se lee del teléfono: espacio, memoria y batería (bytes; −1 = no se sabe). */
data class PhoneState(val space: Long, val spaceFree: Long, val ram: Long, val ramFree: Long, val battery: Int, val temp: Float, val charging: Boolean, val upMs: Long) {
    companion object {
        fun read(ctx: Context): PhoneState {
            val (s, sf) = try { val m = ctx.getSystemService(android.app.usage.StorageStatsManager::class.java); m.getTotalBytes(android.os.storage.StorageManager.UUID_DEFAULT) to m.getFreeBytes(android.os.storage.StorageManager.UUID_DEFAULT) }
                catch (e: Exception) { try { android.os.StatFs(ctx.filesDir.path).let { it.totalBytes to it.availableBytes } } catch (x: Exception) { -1L to -1L } }
            val m = ActivityManager.MemoryInfo(); try { ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(m) } catch (e: Exception) { ErrorLog.quiet(e, "PhoneState") }
            val b = try { ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) } catch (e: Exception) { null }; val lv = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1; val sc = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            return PhoneState(s, sf, m.totalMem, m.availMem, if (lv < 0) -1 else lv * 100 / sc.coerceAtLeast(1), (b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f, (b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0, SystemClock.elapsedRealtime())
        }
    }
}

class PhoneWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 150); val v = RemoteViews(ctx.packageName, R.layout.widget_canvas); val (b, text) = draw(ctx, sz, PhoneState.read(ctx)); v.setImageViewBitmap(R.id.canvas_img, b); v.setContentDescription(R.id.canvas_img, text)
        val i = Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); val go = if (i.resolveActivity(ctx.packageManager) != null) PendingIntent.getActivity(ctx, 796, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) else Kit.openApp(ctx, 796) { putExtra("ficha", "phone") }
        v.setOnClickPendingIntent(R.id.canvas_root, go); Kit.push(mgr, id, v)
    }

    private class Row(val name: String, val frac: Float, val value: String, val detail: String, val color: Int)
    companion object {
        /** «148 GB» o «3,2 GB». */
        fun size(ctx: Context, bytes: Long, unit: Double): String { val g = bytes / unit; return String.format(I18n.locale(ctx), if (g >= 99.5) "%.0f GB" else "%.1f GB", g) }
        fun up(ms: Long): String { val m = ms / 60_000; val d = m / 1440; val h = m / 60 % 24; return if (d > 0) "$d d $h h" else if (h > 0) "$h h ${m % 60} min" else "$m min" }

        fun draw(ctx: Context, sz: Kit.Size, s: PhoneState): Pair<Bitmap, String> {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA0); val w = rect.width(); val h = rect.height(); val pad = minOf(w, h) * 0.1f; val wide = w > h * 1.35f; val red = 0xFFFF6B5E.toInt(); val amber = 0xFFFFC46B.toInt()
            fun used(total: Long, free: Long) = if (total <= 0) -1f else 1f - free.toFloat() / total
            fun pct(f: Float) = if (f < 0) "—" else "${Math.round(f * 100)} %"
            val free = I18n.tr(ctx, "{} libres"); val sp = used(s.space, s.spaceFree); val rm = used(s.ram, s.ramFree); val bt = s.battery / 100f; val hot = s.temp >= 43f
            val rows = listOf(Row(I18n.tr(ctx, "Espacio"), sp, pct(sp), if (sp < 0) "" else free.replace("{}", size(ctx, s.spaceFree, 1e9)), if (sp >= 0.92f) red else if (sp >= 0.82f) amber else 0xFF7FB6FF.toInt()),
                Row(I18n.tr(ctx, "Memoria"), rm, pct(rm), if (rm < 0) "" else free.replace("{}", size(ctx, s.ramFree, 1073741824.0)), 0xFFC3A6FF.toInt()),
                Row(I18n.tr(ctx, "Batería"), bt, pct(bt), if (s.temp <= 0f) "" else "${Math.round(s.temp)} °C" + if (hot) " · " + I18n.tr(ctx, "caliente") else if (s.charging) " · " + I18n.tr(ctx, "cargando") else "", if (s.battery in 0..15 && !s.charging || hot) red else 0xFF6FE3A8.toInt()))
            val foot = if (h > (if (wide) 150 else 190) * dp && s.upMs > 60_000) I18n.tr(ctx, "Encendido hace {}").replace("{}", up(s.upMs)) else ""; val fh = if (foot.isBlank()) 0f else minOf(h * 0.1f, 17 * dp); val dim = Color.argb(222, 255, 255, 255); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val a = RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad - if (fh > 0) fh * 1.3f else 0f); if (fh > 0) c.line(pen(ctx, fh * 0.8f, dim, false, Paint.Align.CENTER), foot, rect.centerX(), rect.bottom - pad * 0.8f, fh * 0.8f, a.width())
            if (wide) {   // Tres anillos
                val cw = a.width() / 3; val fs = minOf(a.height() * 0.15f, cw * 0.16f, 16 * dp); val r = minOf(cw * 0.42f, (a.height() - fs * 2.75f) / 2); val y = a.centerY() - fs * 1.35f
                rows.forEachIndexed { i, q -> val x = a.left + cw * (i + 0.5f); val st = r * 0.17f; val o = RectF(x - r + st / 2, y - r + st / 2, x + r - st / 2, y + r - st / 2); p.style = Paint.Style.STROKE; p.strokeWidth = st; p.strokeCap = Paint.Cap.ROUND; p.color = Color.argb(44, 255, 255, 255); c.drawOval(o, p)
                    if (q.frac > 0f) { p.color = q.color; c.drawArc(o, -90f, 360f * q.frac.coerceAtMost(1f), false, p) }; p.style = Paint.Style.FILL; val t = pen(ctx, r * 0.56f, align = Paint.Align.CENTER); Kit.fit(t, q.value, r * 0.56f, (r - st) * 1.7f); c.drawText(q.value, x, y + t.textSize * 0.36f, t)
                    c.line(pen(ctx, fs, align = Paint.Align.CENTER), q.name, x, y + r + fs * 1.3f, fs, cw * 0.96f); c.line(pen(ctx, fs * 0.86f, dim, false, Paint.Align.CENTER), q.detail, x, y + r + fs * 2.45f, fs * 0.86f, cw * 0.98f) }
            } else {   // Tres barras
                val rh = a.height() / 3; val fs = minOf(rh * 0.34f, w * 0.088f, 18 * dp); rows.forEachIndexed { i, q -> val y = a.top + rh * i + rh * 0.5f; val ty = y - fs * 0.2f; val bh = minOf(rh * 0.13f, 9 * dp); val right = pen(ctx, fs, align = Paint.Align.RIGHT); c.drawText(q.value, a.right, ty, right); val vw = right.measureText(q.value)
                    c.line(pen(ctx, fs), q.name, a.left, ty, fs, a.width() - vw - fs * 0.5f); val b = RectF(a.left, ty + fs * 0.45f, a.right, ty + fs * 0.45f + bh); p.color = Color.argb(44, 255, 255, 255); c.drawRoundRect(b, bh / 2, bh / 2, p); if (q.frac > 0f) { p.color = q.color; c.drawRoundRect(RectF(b.left, b.top, b.left + maxOf(bh, b.width() * q.frac.coerceAtMost(1f)), b.bottom), bh / 2, bh / 2, p) }
                    if (rh > 50 * dp) c.line(pen(ctx, fs * 0.8f, dim, false), q.detail, a.left, b.bottom + fs * 1.05f, fs * 0.8f, a.width()) }
            }
            return out to rows.joinToString(". ") { "${it.name}: ${it.value}" + if (it.detail.isBlank()) "" else ", ${it.detail}" }
        }
    }
}
