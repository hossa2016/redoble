package com.hossa.redoble

import android.content.Context

/**
 * Estilo propio por widget (★2): opacidad del fondo y redondez de las esquinas, guardados
 * para cada tipo de widget. Si no se tocan, cada widget usa lo de su estilo.
 */
object WidgetLook {
    /** Widgets que aceptan su propio aspecto (los dibujados y Agenda). */
    val KINDS = setOf("pixel", "headline", "pedal", "band", "golden", "sleep", "agenda", "mini", "week", "smart")

    private val cur = ThreadLocal<String?>()
    private fun sp(ctx: Context) = ctx.getSharedPreferences("look", Context.MODE_PRIVATE)

    fun kindOf(cls: Class<*>): String? = WidgetCatalog.ALL.firstOrNull { it.cls == cls }?.id

    /** Dibuja [f] sabiendo de qué widget se trata (Kit.card lo usa para su fondo). */
    fun <T> with(kind: String?, f: () -> T): T {
        val old = cur.get(); cur.set(kind)
        try { return f() } finally { cur.set(old) }
    }
    fun current(): String? = cur.get()

    fun alpha(ctx: Context, kind: String, def: Int): Int = sp(ctx).getInt("a_$kind", -1).takeIf { it >= 0 } ?: def
    /** Redondez como fracción del lado corto (0,11 = la del estilo). */
    fun radiusFrac(ctx: Context, kind: String, def: Float = 0.11f): Float = sp(ctx).getInt("r_$kind", -1).takeIf { it >= 0 }?.div(100f) ?: def
    fun radiusDp(ctx: Context, kind: String, def: Float): Float = sp(ctx).getInt("r_$kind", -1).takeIf { it >= 0 }?.let { it * 1.6f } ?: def

    /** Valores para los deslizadores (0–100 % y 0–25 %). */
    fun opacityPct(ctx: Context, kind: String, def: Int = 0xEB) = (alpha(ctx, kind, def) * 100 + 127) / 255
    fun cornersPct(ctx: Context, kind: String) = (radiusFrac(ctx, kind, DEF_R[kind] ?: 0.11f) * 100).toInt()
    /** Redondez y opacidad que trae cada widget si no se tocan. */
    val DEF_R = mapOf("mini" to 0.22f, "week" to 0.12f, "smart" to 0.12f)
    val DEF_A = mapOf("mini" to 0xE6, "week" to 0xE6, "smart" to 0xE6, "agenda" to 0xE6)
    fun custom(ctx: Context, kind: String) = sp(ctx).contains("a_$kind") || sp(ctx).contains("r_$kind")

    fun setOpacity(ctx: Context, kind: String, pct: Int) = sp(ctx).edit().putInt("a_$kind", (pct.coerceIn(0, 100) * 255 + 50) / 100).apply()
    fun setCorners(ctx: Context, kind: String, pct: Int) = sp(ctx).edit().putInt("r_$kind", pct.coerceIn(0, 25)).apply()
    fun reset(ctx: Context, kind: String) = sp(ctx).edit().remove("a_$kind").remove("r_$kind").apply()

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
    card.addView(ui.sectionTitle("Su aspecto", if (WidgetLook.custom(this, kind)) "Propio" else "El de tu estilo"))
    card.addView(ui.note("Solo para este widget: qué tan transparente es su fondo y qué tan redondas sus esquinas."))
    card.addView(sliderRow("Opacidad del fondo", WidgetLook.opacityPct(this, kind, WidgetLook.DEF_A[kind] ?: 0xEB), 100, "%") { v, done ->
        WidgetLook.setOpacity(this, kind, v); if (done) { WidgetLook.redraw(this, kind); build() }
    })
    if (kind != "agenda") card.addView(sliderRow("Esquinas", WidgetLook.cornersPct(this, kind), 25, "%") { v, done ->
        WidgetLook.setCorners(this, kind, v); if (done) { WidgetLook.redraw(this, kind); build() }
    })
    if (WidgetLook.custom(this, kind)) card.addView(ui.secondary("Volver al de mi estilo").apply {
        setOnClickListener { WidgetLook.reset(this@lookPlate, kind); WidgetLook.redraw(this@lookPlate, kind); build() }
    }, android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    return card
}
