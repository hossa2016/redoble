package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Fondos fijos de cristal, hechos para Prisma con `herramientas/fondos/cristal.py` (por fórmula:
 * no llevan fotos ni imágenes de terceros).
 */
object Stills {
    class Still(val id: String, val name: String, val desc: String, val res: Int)

    val ALL = listOf(
        Still("acanalado_hielo", "Hielo acanalado", "Luz azul detrás de un vidrio con estrías", R.drawable.fijo_acanalado_hielo),
        Still("pliegues_esmeralda", "Seda esmeralda", "Pliegues de vidrio verde con brillos finos", R.drawable.fijo_pliegues_esmeralda),
        Still("facetas_hielo", "Cristal de hielo", "Facetas talladas en azul y turquesa", R.drawable.fijo_facetas_hielo),
        Still("acanalado_cobre", "Cobre acanalado", "Brasas de color detrás de un vidrio con estrías", R.drawable.fijo_acanalado_cobre),
        Still("gotas_esmeralda", "Gotas verdes", "Gotas de vidrio sobre verdes profundos", R.drawable.fijo_gotas_esmeralda),
        Still("pliegues_amanecer", "Seda de amanecer", "Pliegues de coral, ámbar y azul", R.drawable.fijo_pliegues_amanecer),
        Still("facetas_amanecer", "Cristal de amanecer", "Facetas talladas con todos los colores del alba", R.drawable.fijo_facetas_amanecer),
        Still("acanalado_lila", "Lila acanalado", "Lilas, rosa y azul detrás de un vidrio con estrías", R.drawable.fijo_acanalado_lila),
        Still("facetas_lila", "Amatista", "Facetas talladas en lila y violeta", R.drawable.fijo_facetas_lila),
        Still("anillos_noche", "Eclipse", "Aros de luz sobre negro, suave con la batería", R.drawable.fijo_anillos_noche),
    )
    fun find(id: String) = ALL.firstOrNull { it.id == id } ?: ALL[0]

    /** La imagen, leída a un tamaño cercano al pedido (entera ocupa 18 MB de memoria). */
    fun load(ctx: Context, s: Still, w: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(ctx.resources, s.res, o)
        var k = 1; while (o.outWidth / (k * 2) >= w) k *= 2
        return BitmapFactory.decodeResource(ctx.resources, s.res, BitmapFactory.Options().apply { inScaled = false; inSampleSize = k })
    }
    /** El fondo listo para una pantalla de [w] × [h]: la llena, centrado. */
    fun render(ctx: Context, s: Still, w: Int, h: Int): Bitmap? = load(ctx, s, w)?.let { Graphics.makeWallpaper(it, w, h, 0) }
}
