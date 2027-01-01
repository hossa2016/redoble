package com.hossa.redoble

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils

/**
 * Base de los widgets dibujados (v18): Píxel, Titular, Cartel, Pedalera, Banda del día,
 * Hora dorada y Para dormir. Cada uno es una imagen al tamaño exacto del widget, con
 * zonas táctiles transparentes encima cuando tiene botones.
 */
abstract class CanvasWidget : PrismaProvider() {
    abstract fun render(ctx: Context, mgr: AppWidgetManager, id: Int)

    /** Al quitar una copia, se borra su aspecto propio. */
    override fun onDeleted(ctx: Context, ids: IntArray) = ids.forEach { WidgetLook.forget(ctx, it); AppSets.forget(ctx, it); MyWidgets.forgetCopy(ctx, it) }
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetLook.restored(ctx, WidgetLook.kindOf(javaClass), oldIds, newIds)
        AppSets.restored(ctx, oldIds, newIds); MyWidgets.restored(ctx, oldIds, newIds)
    }

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Player.reconnect(ctx)
        val kind = WidgetLook.kindOf(javaClass)
        ids.forEach { try { WidgetLook.with(kind) { WidgetLook.withCopy(it) { render(ctx, mgr, it) } } } catch (e: Exception) { ErrorLog.soft(ctx, e, javaClass.simpleName) } }
        try { RockWidget.scheduleMidnight(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "WidgetKit:33") }
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) {
        try { WidgetLook.with(WidgetLook.kindOf(javaClass)) { WidgetLook.withCopy(id) { render(ctx, mgr, id) } } } catch (e: Exception) { ErrorLog.quiet(e, "WidgetKit:37") }
    }
}

object Kit {
    /** Todas las clases de los widgets nuevos (para «¿hay widgets?» y redibujar todo). */
    val NEW: List<Class<out CanvasWidget>> = listOf(
        PixelWidget::class.java, HeadlineWidget::class.java, PosterWidget::class.java, PedalWidget::class.java,
        BandWidget::class.java, GoldenWidget::class.java, SleepWidget::class.java,
        // Vidrio líquido (19.11)
        LensClockWidget::class.java, VialBatteryWidget::class.java, BubbleWeatherWidget::class.java,
        GlassPlayerWidget::class.java, DropsDockWidget::class.java, StarAppsWidget::class.java,
        // Del día a día (20.3)
        VinylWidget::class.java, HabitWidget::class.java, CountWidget::class.java,
        MonthWidget::class.java, NotesWidget::class.java, ClocksWidget::class.java, FoldersWidget::class.java,
        // Retro y cielo (20.13)
        FlipClockWidget::class.java, PhotoFrameWidget::class.java, MoonWidget::class.java,
        // Útiles (20.14)
        FocusWidget::class.java, YearWidget::class.java, PhoneWidget::class.java,
        // Por capas (19.12)
        CustomWidget::class.java)

    fun ids(ctx: Context, cls: Class<*>): IntArray = try {
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, cls))
    } catch (e: Exception) { IntArray(0) }

    fun placed(ctx: Context, cls: Class<*>) = ids(ctx, cls).isNotEmpty()
    fun anyPlaced(ctx: Context) = NEW.any { placed(ctx, it) }

    /** Redibuja todas las copias de un widget nuevo. */
    fun update(ctx: Context, cls: Class<out CanvasWidget>) {
        // Siempre en el hilo de dibujo (nunca dos dibujos a la vez); las capturas de vista previa van directo
        if (!Draw.onThread() && capture.get() == null) { Draw.coalesce(ctx, "kit " + cls.simpleName) { update(ctx, cls) }; return }
        val ids = ids(ctx, cls); if (ids.isEmpty()) return
        val mgr = AppWidgetManager.getInstance(ctx)
        val w = try { cls.getDeclaredConstructor().newInstance() } catch (e: Exception) { return }
        val kind = WidgetLook.kindOf(cls)
        ids.forEach { try { WidgetLook.with(kind) { WidgetLook.withCopy(it) { w.render(ctx, mgr, it) } } } catch (e: Exception) { ErrorLog.soft(ctx, e, cls.simpleName) } }
    }

    fun updateAll(ctx: Context) = Draw.coalesce(ctx, "kit todos") { NEW.forEach { update(ctx, it) } }

    /** Para las vistas previas: si hay una captura activa, el widget dibujado se entrega aquí y no al inicio. */
    private val capture = ThreadLocal<((android.widget.RemoteViews) -> Unit)?>()
    fun capturing() = capture.get() != null
    fun push(mgr: AppWidgetManager, id: Int, v: android.widget.RemoteViews) {
        val cap = capture.get()
        if (cap != null) cap(v) else mgr.updateAppWidget(id, v)
    }

    /** Dibuja un widget como si estuviera puesto (con tu estilo real), sin tocar la pantalla de inicio. */
    fun previewViews(ctx: Context, id: String, wDp: Int, hDp: Int): android.widget.RemoteViews? {
        forced.set(wDp to hDp)   // al tamaño en que se va a mostrar (si no, salía estirado)
        return try { previewCore(ctx, id, wDp, hDp, test = false) } catch (e: Throwable) { null } finally { forced.set(null) }
    }

    /** Como [previewViews] pero a un tamaño fijo y sin atrapar errores (para las pruebas de capturas). */
    fun previewAt(ctx: Context, id: String, wDp: Int, hDp: Int): android.widget.RemoteViews? {
        forced.set(wDp to hDp)
        try { return previewCore(ctx, id, wDp, hDp, test = true) } finally { forced.set(null) }
    }

    private fun previewCore(ctx: Context, id: String, wDp: Int, hDp: Int, test: Boolean): android.widget.RemoteViews? {
        var out: android.widget.RemoteViews? = null
        val mgr = AppWidgetManager.getInstance(ctx)
        capture.set { out = it }
        try {
            when (id) {
                "full" -> out = RockWidget.buildViews(ctx, (wDp * ctx.resources.displayMetrics.density).toInt(), preview = true, hDp = hDp)
                "clock" -> out = RockWidget.buildViews(ctx, (wDp * ctx.resources.displayMetrics.density).toInt(), preview = true, kind = Widgets.CLOCK, hDp = hDp)
                "player" -> out = Widgets.playerViews(ctx, wDp, hDp)
                "apps" -> (Widgets.ids(ctx, Widgets.APPS).firstOrNull() ?: if (test) -1 else null)?.let { out = Widgets.appsViews(ctx, it, wDp, hDp) }
                "mini" -> MiniWidget.update(ctx, mgr, ids(ctx, MiniWidget::class.java).firstOrNull() ?: -1)
                "week" -> WeekWidget.update(ctx, mgr, ids(ctx, WeekWidget::class.java).firstOrNull() ?: -1)
                "smart" -> SmartWidget.update(ctx, mgr, ids(ctx, SmartWidget::class.java).firstOrNull() ?: -1)
                "agenda" -> AgendaWidget.update(ctx, mgr, -1)
                else -> WidgetCatalog.byId(id)?.cls?.let { c ->
                    @Suppress("UNCHECKED_CAST")
                    if (CanvasWidget::class.java.isAssignableFrom(c))
                        WidgetLook.with(id) { (c.getDeclaredConstructor().newInstance() as CanvasWidget).render(ctx, mgr, ids(ctx, c).firstOrNull() ?: -1) }
                }
            }
        } finally { capture.set(null) }
        return out
    }

    /** Tamaño fijo en dp para dibujar fuera de la pantalla de inicio (pruebas de capturas). */
    private val forced = ThreadLocal<Pair<Int, Int>?>()
    fun forcedSize(): Pair<Int, Int>? = forced.get()

    /** Dibuja un widget nuevo a un tamaño dado y devuelve sus vistas, sin atrapar errores (para las pruebas). */
    fun renderAt(ctx: Context, cls: Class<out CanvasWidget>, wDp: Int, hDp: Int): android.widget.RemoteViews? {
        var out: android.widget.RemoteViews? = null
        capture.set { out = it }; forced.set(wDp to hDp)
        try {
            WidgetLook.with(WidgetLook.kindOf(cls)) {
                cls.getDeclaredConstructor().newInstance().render(ctx, AppWidgetManager.getInstance(ctx), -1)
            }
        } finally { capture.set(null); forced.set(null) }
        return out
    }

    // Dibujo de texto y píldoras: viven en :core:render (TextFit); Kit los reexpone para no tocar a quien los usa
    fun font(ctx: Context, id: Int): Typeface? = TextFit.font(ctx, id)
    fun fit(p: Paint, text: String, size: Float, maxW: Float, min: Float = 8f): Float = TextFit.fit(p, text, size, maxW, min)
    fun ellipsize(p: Paint, text: String, maxW: Float): String = TextFit.ellipsize(p, text, maxW)
    fun wrap(p: Paint, text: String, maxW: Float, lines: Int): List<String> = TextFit.wrap(p, text, maxW, lines)
    fun pill(c: Canvas, r: RectF, text: String, tf: Typeface?, color: Int, textColor: Int, filled: Boolean, size: Float) =
        TextFit.pill(c, r, text, tf, color, textColor, filled, size)
    fun onAccent(accent: Int) = TextFit.onAccent(accent)
    fun hm(ctx: Context, t: Long = Now.ms()): String = TextFit.hm(ctx, t)
    fun dur(ctx: Context, minutes: Int): String = TextFit.dur(ctx, minutes)

    /** Tamaño en píxeles (y en dp) de una copia del widget. */
    class Size(val wDp: Int, val hDp: Int, val w: Int, val h: Int)
    fun size(ctx: Context, mgr: AppWidgetManager, id: Int, defW: Int = 250, defH: Int = 110): Size {
        val (w0, h0) = Widgets.sizeDp(ctx, mgr, id)
        val w = (if (w0 > 0) w0 else defW).coerceIn(60, 700); val h = (if (h0 > 0) h0 else defH).coerceIn(40, 700)
        val d = ctx.resources.displayMetrics.density
        // Tope de memoria: RemoteViews no admite imágenes enormes
        val k = minOf(d, 1100f / maxOf(w, h))
        return Size(w, h, (w * k).toInt().coerceAtLeast(60), (h * k).toInt().coerceAtLeast(40))
    }





    /** Lienzo con la tarjeta del widget (color del fondo del widget y bordes redondos). */
    fun card(ctx: Context, th: Theme, w: Int, h: Int, alpha: Int = 0xEB): Pair<Bitmap, Canvas> {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val W = w.toFloat(); val H = h.toFloat()
        // Aspecto propio del widget (★2), si se eligió en su ficha
        val look = WidgetLook.current()
        val r = minOf(W, H) * (look?.let { WidgetLook.radiusFrac(ctx, it) } ?: 0.11f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val base = Themes.widgetColor(ctx, th)
        if (th.id == Themes.LIQUIDO) { glass(ctx, c, RectF(0f, 0f, W, H), r, base); return out to c }
        p.color = base; p.alpha = look?.let { WidgetLook.alpha(ctx, it, alpha) } ?: alpha
        c.drawRoundRect(RectF(0f, 0f, W, H), r, r, p)
        // Luz suave del acento arriba a la izquierda (sensación de vidrio), y borde fino
        p.alpha = 255
        p.shader = LinearGradient(0f, 0f, W * 0.7f, H, ColorUtils.setAlphaComponent(th.accent(ctx), if (th.light) 18 else 30),
            Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(0f, 0f, W, H), r, r, p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, W / 400f)
        p.color = if (th.light) Color.argb(26, 0, 0, 0) else Color.argb(28, 255, 255, 255)
        c.drawRoundRect(RectF(p.strokeWidth, p.strokeWidth, W - p.strokeWidth, H - p.strokeWidth), r, r, p)
        if (th.family == "lujo") {
            p.color = ColorUtils.setAlphaComponent(th.accent(ctx), 90)
            val m = minOf(W, H) * 0.045f
            c.drawRoundRect(RectF(m, m, W - m, H - m), r * 0.7f, r * 0.7f, p)
        }
        return out to c
    }

    /**
     * Tarjeta de vidrio líquido (tema Líquido): las capas de [LiquidGlass] con la intensidad
     * elegida (Sutil, Marcado o Extremo), más gotas en Marcado y Extremo.
     */
    fun glass(ctx: Context, c: Canvas, rect: RectF, r: Float, base: Int) {
        val lv = LiquidGlass.level(ctx)
        // Con un color elegido para el widget (o en «Azulado») manda ese; si no, el color del vidrio
        val ink = if (Prefs.widgetColor(ctx) != 0 || Prefs.glassTint(ctx) == GlassTint.AZUL) base else LiquidGlass.ink(ctx)
        LiquidGlass.body(c, rect, r, ink, lv)
        LiquidGlass.drops(c, rect, lv)
    }



    // ---------------------------------------------------------------- toques

    fun openApp(ctx: Context, code: Int, extras: Intent.() -> Unit = {}): PendingIntent =
        PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).apply(extras),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private val PLAYER = setOf(Player.ACTION_PLAY_PAUSE, Player.ACTION_NEXT, Player.ACTION_PREV)
    fun action(ctx: Context, code: Int, action: String): PendingIntent = if (action in PLAYER && !Player.enabled(ctx)) Player.connect(ctx, code) else
        PendingIntent.getBroadcast(ctx, code, RockWidget.internal(ctx, action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun alarms(ctx: Context, code: Int): PendingIntent {
        val i = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (i.resolveActivity(ctx.packageManager) != null)
            PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        else openApp(ctx, code)
    }

    fun musicApp(ctx: Context, code: Int): PendingIntent {
        if (!Player.enabled(ctx)) return Player.connect(ctx, code)
        val pkg = Player.controller(ctx)?.packageName ?: Prefs.musicApp(ctx)
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (i != null) PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        else openApp(ctx, code) { putExtra("tab", 2) }
    }

    /** Pone las zonas táctiles de un layout con fila de botones ([hot]: una acción por celda). */
    fun hot(v: RemoteViews, top: PendingIntent?, cells: List<PendingIntent?>) {
        val ids = intArrayOf(R.id.hot0, R.id.hot1, R.id.hot2, R.id.hot3, R.id.hot4, R.id.hot5)
        if (top == null) v.setViewVisibility(R.id.hot_top, android.view.View.GONE)
        else { v.setViewVisibility(R.id.hot_top, android.view.View.VISIBLE); v.setOnClickPendingIntent(R.id.hot_top, top) }
        ids.forEachIndexed { i, cell ->
            val pi = cells.getOrNull(i)
            if (i >= cells.size) v.setViewVisibility(cell, android.view.View.GONE)
            else { v.setViewVisibility(cell, android.view.View.VISIBLE); if (pi != null) v.setOnClickPendingIntent(cell, pi) }
        }
    }

}
