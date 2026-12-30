package com.hossa.redoble

import android.content.Context

/**
 * «Suavizar el fondo»: el fondo animado de Glassbloom se ve suave en el inicio, para que los widgets y los
 * íconos se lean mejor. En la pantalla de bloqueo sigue nítido. Apagado de fábrica.
 */
object Soften {
    const val OFF = 0; const val LOW = 1; const val MID = 2; const val HIGH = 3

    private fun sp(ctx: Context) = ctx.getSharedPreferences("soften", Context.MODE_PRIVATE)
    fun level(ctx: Context) = sp(ctx).getInt("level", OFF).coerceIn(OFF, HIGH)
    fun setLevel(ctx: Context, v: Int) {
        sp(ctx).edit().putInt("level", v.coerceIn(OFF, HIGH)).apply()
        listeners.forEach { try { it() } catch (e: Exception) { ErrorLog.quiet(e, "Soften") } }
    }

    private val listeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()
    fun listen(l: () -> Unit) { listeners += l }
    fun unlisten(l: () -> Unit) { listeners -= l }

    /** ¿El fondo animado de Glassbloom es el que está puesto en el inicio? */
    fun wallpaperIsOurs(ctx: Context) = try {
        android.app.WallpaperManager.getInstance(ctx).wallpaperInfo?.component?.className == PrismaWallpaper::class.java.name
    } catch (e: Exception) { false }
}

/** Tarjeta «Suavizar el fondo» en Ajustes › Vidrio líquido. */
internal fun MainActivity.softenPlate(): android.view.View {
    val card = ui.plateCard()
    val lp = { android.widget.LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) } }
    card.addView(ui.sectionTitle("Suavizar el fondo"))
    card.addView(ui.segmented(listOf(Soften.OFF to "Nítido", Soften.LOW to "Suave", Soften.MID to "Medio", Soften.HIGH to "Fuerte"), Soften.level(this)) { v ->
        Soften.setLevel(this, v); refreshCard(card)
    })
    card.addView(ui.note("Difumina el fondo de tu inicio para que los widgets se lean mejor. La pantalla de bloqueo sigue nítida."), lp())
    if (Soften.level(this) != Soften.OFF && !Soften.wallpaperIsOurs(this))
        card.addView(ui.note("Falta poner un fondo animado de Glassbloom en la pantalla de inicio (Estilo › Fondos)."), lp())
    return card
}
