package com.hossa.redoble

import android.content.Context
import kotlin.math.roundToInt

/**
 * Estilo propio por widget (★2): opacidad del fondo y redondez de las esquinas, guardados
 * para cada tipo de widget. Si no se tocan, cada widget usa lo de su estilo.
 */
object WidgetLook {
    /** Widgets que aceptan su propio aspecto (los dibujados y Agenda). */
    val KINDS = setOf("pixel", "headline", "pedal", "band", "golden", "sleep", "agenda", "mini", "week", "smart")

    private val cur = ThreadLocal<String?>()
    /** Copia (appWidgetId) que se está dibujando: su aspecto propio, si lo tiene, gana sobre el del tipo. */
    @PublishedApi internal val copy = ThreadLocal<Int?>()

    /** Dibuja [f] para la copia [id] (aspecto por copia). */
    inline fun <T> withCopy(id: Int, f: () -> T): T {
        val old = copy.get(); copy.set(id)
        try { return f() } finally { copy.set(old) }
    }
    /** Clave guardada: «kind@id» si la copia tiene la suya, si no «kind». */
    private fun key(ctx: Context, pre: String, kind: String, c: Int? = copy.get()): String =
        if (c != null && c >= 0 && sp(ctx).contains("$pre${kind}@$c")) "$pre${kind}@$c" else "$pre$kind"
    private fun own(kind: String, c: Int?) = if (c != null && c >= 0) "${kind}@$c" else kind
    private fun sp(ctx: Context) = ctx.getSharedPreferences("look", Context.MODE_PRIVATE)

    fun kindOf(cls: Class<*>): String? = WidgetCatalog.ALL.firstOrNull { it.cls == cls }?.id

    /** Dibuja [f] sabiendo de qué widget se trata (Kit.card lo usa para su fondo). */
    fun <T> with(kind: String?, f: () -> T): T {
        val old = cur.get(); cur.set(kind)
        try { return f() } finally { cur.set(old) }
    }
    fun current(): String? = cur.get()

    fun alpha(ctx: Context, kind: String, def: Int): Int = sp(ctx).getInt(key(ctx, "a_", kind), -1).takeIf { it >= 0 } ?: def
    /** Redondez como fracción del lado corto (0,11 = la del estilo). */
    fun radiusFrac(ctx: Context, kind: String, def: Float = 0.11f): Float = sp(ctx).getInt(key(ctx, "r_", kind), -1).takeIf { it >= 0 }?.div(100f) ?: def
    fun radiusDp(ctx: Context, kind: String, def: Float): Float = sp(ctx).getInt(key(ctx, "r_", kind), -1).takeIf { it >= 0 }?.let { it * 1.6f } ?: def

    /** Valores para los deslizadores (0–100 % y 0–25 %). */
    fun opacityPct(ctx: Context, kind: String, def: Int = 0xEB) = (alpha(ctx, kind, def) * 100 + 127) / 255
    fun cornersPct(ctx: Context, kind: String) = (radiusFrac(ctx, kind, DEF_R[kind] ?: 0.11f) * 100).toInt()
    /** Redondez y opacidad que trae cada widget si no se tocan. */
    val DEF_R = mapOf("mini" to 0.22f, "week" to 0.12f, "smart" to 0.12f)
    val DEF_A = mapOf("mini" to 0xE6, "week" to 0xE6, "smart" to 0xE6, "agenda" to 0xE6)
    /** ¿Tiene aspecto propio? Con [c]: esa copia en particular; sin él: el del tipo de widget. */
    fun custom(ctx: Context, kind: String, c: Int? = null) = own(kind, c).let { sp(ctx).contains("a_$it") || sp(ctx).contains("r_$it") }

    fun setOpacity(ctx: Context, kind: String, pct: Int, c: Int? = null) = sp(ctx).edit().putInt("a_" + own(kind, c), (pct.coerceIn(0, 100) * 255 + 50) / 100).apply()
    fun setCorners(ctx: Context, kind: String, pct: Int, c: Int? = null) = sp(ctx).edit().putInt("r_" + own(kind, c), pct.coerceIn(0, 25)).apply()
    fun reset(ctx: Context, kind: String, c: Int? = null) = own(kind, c).let { sp(ctx).edit().remove("a_$it").remove("r_$it").apply() }
    /** Aspecto por tipo de widget (sin los de cada copia, que dependen del teléfono), para copias y códigos. */
    fun exportTypes(ctx: Context): Map<String, Int> =
        sp(ctx).all.filter { (k, v) -> TYPE_KEY.matches(k) && v is Int }.mapValues { it.value as Int }

    /** Pone el aspecto por tipo de un código o copia. [replace]: borra antes los que no vengan. */
    fun importTypes(ctx: Context, m: Map<String, Int>, replace: Boolean) {
        val e = sp(ctx).edit()
        if (replace) sp(ctx).all.keys.filter { TYPE_KEY.matches(it) }.forEach { e.remove(it) }
        m.forEach { (k, v) ->
            if (!TYPE_KEY.matches(k) || k.substring(2) !in KINDS) return@forEach
            e.putInt(k, if (k.startsWith("a_")) v.coerceIn(0, 255) else v.coerceIn(0, 25))
        }
        e.apply()
    }
    private val TYPE_KEY = Regex("^[ar]_[a-z]+$")

    /** Teléfono nuevo: el aspecto propio de cada copia de [kind] pasa a su número nuevo. */
    fun restored(ctx: Context, kind: String?, old: IntArray, new: IntArray) {
        if (kind == null) return
        val p = sp(ctx); val e = p.edit(); val moved = ArrayList<Pair<String, Int>>()
        for (i in old.indices) for (pre in listOf("a_", "r_")) {
            val k = "$pre${kind}@${old[i]}"
            if (i < new.size && p.contains(k)) moved += "$pre${kind}@${new[i]}" to p.getInt(k, 0)
            e.remove(k)
        }
        moved.forEach { (k, v) -> e.putInt(k, v) }
        e.apply()
    }

    /** Lo propio de la copia [id] («a_» opacidad, «r_» esquinas), si lo tiene. */
    fun ownOf(ctx: Context, kind: String, id: Int): Map<String, Int> = listOf("a_", "r_").filter { sp(ctx).contains("$it$kind@$id") }.associateWith { sp(ctx).getInt("$it$kind@$id", 0) }
    fun setOwn(ctx: Context, kind: String, id: Int, a: Int, r: Int) = sp(ctx).edit().apply {
        if (a >= 0) putInt("a_$kind@$id", a.coerceIn(0, 255)); if (r >= 0) putInt("r_$kind@$id", r.coerceIn(0, 25)) }.apply()

    /** Al quitar una copia del inicio se borra su aspecto propio. */
    fun forget(ctx: Context, id: Int) {
        val e = sp(ctx).edit(); sp(ctx).all.keys.filter { it.endsWith("@$id") }.forEach { e.remove(it) }; e.apply()
    }

    /** Redibuja ese widget en el inicio. */
    fun redraw(ctx: Context, kind: String) {
        previewCache.remove(kind)
        when (kind) {
            "agenda" -> { AgendaWidget.updateAll(ctx); return }
            "mini" -> { MiniWidget.updateAll(ctx); return }
            "week" -> { WeekWidget.updateAll(ctx); return }
            "smart" -> { SmartWidget.updateAll(ctx); return }
        }
        @Suppress("UNCHECKED_CAST")
        WidgetCatalog.byId(kind)?.cls?.let { c -> if (CanvasWidget::class.java.isAssignableFrom(c)) Kit.update(ctx, c as Class<out CanvasWidget>) }
    }
}

/** «Su aspecto» en la ficha: opacidad y esquinas solo para este widget. */
internal fun MainActivity.lookPlate(kind: String): android.view.View {
    val card = ui.plateCard()
    // Copias puestas en el inicio: si hay más de una, cada una puede tener su propio aspecto
    val cls = WidgetCatalog.byId(kind)?.cls
    val copies = cls?.let { Kit.ids(this, it).toList() } ?: emptyList()
    if (lookCopy !in copies) lookCopy = -1
    val c: Int? = lookCopy.takeIf { it >= 0 }
    val custom = WidgetLook.custom(this, kind, c)
    card.addView(ui.sectionTitle("Su aspecto", if (custom) "Propio" else if (c != null) "Como las demás" else "El de tu estilo"))
    card.addView(ui.note(if (copies.size > 1) "Elige si el cambio es para todas las copias de este widget o solo para una."
        else "Solo para este widget: qué tan transparente es su fondo y qué tan redondas sus esquinas."))
    if (copies.size > 1) {
        val mgr = android.appwidget.AppWidgetManager.getInstance(this)
        val chips = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
        val opts = listOf(-1 to I18n.tr(this, "Todas")) + copies.mapIndexed { i, id ->
            val (w, h) = Widgets.sizeDp(this, mgr, id)
            val cells = if (w > 0 && h > 0) " · ${((w + 16) / 80f).roundToInt().coerceIn(1, 6)}×${((h + 16) / 90f).roundToInt().coerceIn(1, 6)}" else ""
            id to I18n.tr(this, "Copia {}").replace("{}", (i + 1).toString()) + cells
        }
        opts.forEach { (id, label) ->
            chips.addView((if (id == lookCopy) ui.primary(label) else ui.secondary(label)).apply {
                setOnClickListener { lookCopy = id }
            }, android.widget.LinearLayout.LayoutParams(-2, ui.dp(40)).apply { marginEnd = ui.dp(8) })
        }
        card.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
            android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    }
    // Los deslizadores muestran lo que ve esa copia (la suya o, si no tiene, la de todas)
    val opNow = if (c != null) WidgetLook.withCopy(c) { WidgetLook.opacityPct(this, kind, WidgetLook.DEF_A[kind] ?: 0xEB) } else WidgetLook.opacityPct(this, kind, WidgetLook.DEF_A[kind] ?: 0xEB)
    val coNow = if (c != null) WidgetLook.withCopy(c) { WidgetLook.cornersPct(this, kind) } else WidgetLook.cornersPct(this, kind)
    card.addView(sliderRow("Opacidad del fondo", opNow, 100, "%") { v, done ->
        // Una copia que empieza a ser propia guarda también lo otro, para no cambiar de golpe
        if (c != null && !WidgetLook.custom(this, kind, c)) WidgetLook.setCorners(this, kind, coNow, c)
        WidgetLook.setOpacity(this, kind, v, c); if (done) { WidgetLook.redraw(this, kind); build() }
    })
    if (kind != "agenda") card.addView(sliderRow("Esquinas", coNow, 25, "%") { v, done ->
        if (c != null && !WidgetLook.custom(this, kind, c)) WidgetLook.setOpacity(this, kind, opNow, c)
        WidgetLook.setCorners(this, kind, v, c); if (done) { WidgetLook.redraw(this, kind); build() }
    })
    if (custom) card.addView(ui.secondary(if (c != null) "Igual que las demás" else "Volver al de mi estilo").apply {
        setOnClickListener { WidgetLook.reset(this@lookPlate, kind, c); WidgetLook.redraw(this@lookPlate, kind); build() }
    }, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    return card
}
