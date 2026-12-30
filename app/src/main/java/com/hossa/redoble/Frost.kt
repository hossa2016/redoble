package com.hossa.redoble

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.Toast
import org.json.JSONObject

/**
 * «Desenfocar el fondo» (en prueba): el fondo animado de Prisma dibuja un cristal esmerilado justo detrás
 * de cada widget de vidrio. Android no dice dónde está un widget, así que se aprende una vez: el widget
 * pide «Tócame» y el toque trae su lugar en la pantalla (sourceBounds). Si se mueve, se enseña otra vez.
 */
object Frost {
    /** Lugar aprendido de una copia: la tarjeta, la página en la que estaba y el tamaño del widget en dp. */
    class Place(val zone: FrostZone, val offset: Float, val screenW: Int, val wDp: Int, val hDp: Int)

    private const val LEARN_MS = 10 * 60_000L
    val KINDS: List<Class<out CanvasWidget>> = listOf(LensClockWidget::class.java, VialBatteryWidget::class.java, BubbleWeatherWidget::class.java,
        GlassPlayerWidget::class.java, DropsDockWidget::class.java, CustomWidget::class.java)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("frost", Context.MODE_PRIVATE)
    fun on(ctx: Context) = sp(ctx).getBoolean("on", false)
    fun setOn(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("on", v).remove("until").remove("ask").apply(); changed() }

    // ------------------------------------------------------------------ lo que lee el fondo

    /** Página del inicio según el launcher (0 a 1) y cuánto mide cada paso; paso 0 = el launcher no avisa. */
    @Volatile var offset = 0f; @Volatile var step = 0f
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()
    fun listen(l: () -> Unit) { listeners += l }
    fun unlisten(l: () -> Unit) { listeners -= l }
    private fun changed() { cache = null; listeners.forEach { try { it() } catch (e: Exception) { ErrorLog.quiet(e, "Frost") } } }

    @Volatile private var cache: List<Place>? = null
    fun places(ctx: Context): List<Place> = cache ?: sp(ctx).all.filterKeys { it.startsWith("p_") }.values.mapNotNull { parse(it as? String) }.also { cache = it }

    private fun parse(s: String?): Place? = try {
        val o = JSONObject(s!!); fun f(k: String) = o.getDouble(k).toFloat()
        Place(FrostZone(f("l"), f("t"), f("r"), f("b"), f("rad")), f("off"), o.getInt("sw"), o.getInt("w"), o.getInt("h"))
    } catch (e: Exception) { null }

    /** Los cristales de ahora y su corrimiento en píxeles para una superficie de [w] de ancho. */
    fun zonesAt(ctx: Context, w: Int): List<FrostZone> = if (!on(ctx)) emptyList() else places(ctx).map { p ->
        val k = if (p.screenW > 0) w.toFloat() / p.screenW else 1f
        val dx = shift(p.offset, offset, step, w)
        FrostZone(p.zone.l * k + dx, p.zone.t * k, p.zone.r * k + dx, p.zone.b * k, p.zone.radius * k)
    }
    /** Cuánto se corrió el widget al pasar de página: una página entera por cada paso. */
    fun shift(learned: Float, now: Float, step: Float, w: Int): Float = if (step <= 0f || step > 1f) 0f else (learned - now) / step * w

    // ------------------------------------------------------------------ aprender el lugar

    fun placedIds(ctx: Context): List<Int> = KINDS.flatMap { Kit.ids(ctx, it).toList() }
    fun learning(ctx: Context) = sp(ctx).getLong("until", 0L) > Now.ms() && pending(ctx).isNotEmpty()
    fun pending(ctx: Context): Set<String> = sp(ctx).getStringSet("ask", emptySet())?.toSet() ?: emptySet()

    fun learn(ctx: Context) {
        sp(ctx).edit().putLong("until", Now.ms() + LEARN_MS).putStringSet("ask", placedIds(ctx).map { it.toString() }.toSet()).apply()
        WidgetUpdates.updateAll(ctx)
    }
    fun stopLearning(ctx: Context) { sp(ctx).edit().remove("until").remove("ask").apply(); WidgetUpdates.updateAll(ctx) }
    fun forget(ctx: Context, id: Int) {
        if (!sp(ctx).contains("p_$id") && id.toString() !in pending(ctx)) return
        sp(ctx).edit().remove("p_$id").putStringSet("ask", pending(ctx) - id.toString()).apply(); changed()
    }

    /** Si toca aprender esta copia, en vez del widget se muestra «Tócame». Devuelve true si ya se dibujó eso. */
    fun ask(ctx: Context, mgr: AppWidgetManager, id: Int, sz: Kit.Size): Boolean {
        if (id < 0) return false
        // Cambió de tamaño: el lugar aprendido ya no sirve
        parse(sp(ctx).getString("p_$id", null))?.let { if (it.wDp != sz.wDp || it.hDp != sz.hDp) forget(ctx, id) }
        if (!learning(ctx) || id.toString() !in pending(ctx)) return false
        val v = RemoteViews(ctx.packageName, R.layout.widget_frost_ask)
        v.setImageViewBitmap(R.id.ask_img, LiquidGlass.card(ctx, sz.w, sz.h, sz.w.toFloat() / sz.wDp).first)
        v.setTextViewText(R.id.ask_text, I18n.tr(ctx, "Tócame"))
        val i = Intent(ctx, FrostReceiver::class.java).setData(android.net.Uri.parse("frost://$id")).putExtra("w", sz.wDp).putExtra("h", sz.hDp)
        // Mutable a propósito: el launcher completa el lugar del toque. Es explícito y privado (receptor no exportado).
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        v.setOnClickPendingIntent(R.id.ask_root, PendingIntent.getBroadcast(ctx, 9000, i, flags))
        mgr.updateAppWidget(id, v)
        return true
    }

    /** La tarjeta dentro del widget que ocupa [r] en la pantalla (mismo margen y esquinas que [LiquidGlass.card]). */
    fun zone(r: Rect, dp: Float): FrostZone {
        val c = LiquidGlass.cardRect(r.width().toFloat(), r.height().toFloat(), dp)
        return FrostZone(r.left + c.left, r.top + c.top, r.left + c.right, r.top + c.bottom, LiquidGlass.radius(c.width(), c.height(), dp))
    }

    fun learned(ctx: Context, id: Int, r: Rect?, wDp: Int, hDp: Int) {
        if (r == null || r.width() < 20 || r.height() < 20) {
            Toast.makeText(ctx, I18n.tr(ctx, "Tu pantalla de inicio no dice dónde está el widget: aquí no se puede desenfocar."), Toast.LENGTH_LONG).show()
            sp(ctx).edit().putBoolean("noBounds", true).apply(); stopLearning(ctx); return
        }
        val m = screenW(ctx); val z = zone(r, ctx.resources.displayMetrics.density)
        val o = JSONObject().put("l", z.l.toDouble()).put("t", z.t.toDouble()).put("r", z.r.toDouble()).put("b", z.b.toDouble()).put("rad", z.radius.toDouble())
            .put("off", offset.toDouble()).put("sw", m).put("w", wDp).put("h", hDp)
        val left = pending(ctx) - id.toString()
        sp(ctx).edit().putString("p_$id", o.toString()).remove("noBounds").putStringSet("ask", left).apply()
        changed()
        KINDS.forEach { Kit.update(ctx, it) }
        Toast.makeText(ctx, if (left.isEmpty()) I18n.tr(ctx, "Listo: el fondo ya se desenfoca detrás de tus widgets.")
            else I18n.tr(ctx, "Bien. Faltan {}.").replace("{}", left.size.toString()), Toast.LENGTH_SHORT).show()
    }
    private fun screenW(ctx: Context): Int {
        val wm = ctx.getSystemService(android.view.WindowManager::class.java)
        return if (android.os.Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds.width()
        else android.util.DisplayMetrics().also { @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(it) }.widthPixels
    }

    /** ¿El fondo animado de Prisma es el que está puesto en el inicio? */
    fun wallpaperIsOurs(ctx: Context) = try {
        android.app.WallpaperManager.getInstance(ctx).wallpaperInfo?.component?.className == PrismaWallpaper::class.java.name
    } catch (e: Exception) { false }
    fun noBounds(ctx: Context) = sp(ctx).getBoolean("noBounds", false)
}

/** Recibe el toque de «Tócame» con el lugar del widget. Privado: solo lo usan los widgets de Prisma. */
class FrostReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.data?.host?.toIntOrNull() ?: return
        if (!Frost.learning(ctx) || id.toString() !in Frost.pending(ctx)) return
        Frost.learned(ctx, id, i.sourceBounds, i.getIntExtra("w", 0), i.getIntExtra("h", 0))
    }
}

/** Tarjeta «Desenfocar el fondo» en Ajustes › Vidrio líquido. */
internal fun MainActivity.frostPlate(): android.view.View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Desenfocar el fondo", I18n.tr(this, "En prueba")))
    val on = Frost.on(this)
    card.addView(switchRow("Fondo borroso detrás del vidrio", on) { v -> Frost.setOn(this, v); if (!v) WidgetUpdates.updateAll(this); refreshCard(card) })
    if (!on) {
        card.addView(ui.note("El fondo se ve suave a través de tus widgets de vidrio. Solo con los fondos animados de Prisma."))
        return card
    }
    val lp = { LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) } }
    val ids = Frost.placedIds(this).size; val known = Frost.places(this).size
    when {
        !Frost.wallpaperIsOurs(this) -> card.addView(ui.note("Falta poner un fondo animado de Prisma en la pantalla de inicio (Estilo › Fondo)."), lp())
        ids == 0 -> card.addView(ui.note("Pon primero un widget de vidrio en tu pantalla."), lp())
        Frost.learning(this) -> {
            card.addView(ui.note("Ve a tu inicio y toca una vez cada widget que diga «Tócame»."), lp())
            card.addView(ui.secondary("Cancelar").apply { setOnClickListener { Frost.stopLearning(this@frostPlate); refreshCard(card) } }, lp())
        }
        else -> {
            card.addView(ui.note(I18n.tr(this, "{} de {} widgets ubicados.").replaceFirst("{}", known.toString()).replaceFirst("{}", ids.toString()) + " " +
                I18n.tr(this, "Si mueves uno, enséñale el lugar otra vez.")), lp())
            if (Frost.noBounds(this)) card.addView(ui.note("Tu pantalla de inicio no dice dónde está el widget: aquí no se puede desenfocar."), lp())
            card.addView(ui.primary("Ubicar mis widgets").apply { setOnClickListener {
                Frost.learn(this@frostPlate); refreshCard(card)
                toast("Toca una vez cada widget que diga «Tócame».")
                try { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { ErrorLog.quiet(e, "Frost.home") }
            } }, lp())
        }
    }
    return card
}
