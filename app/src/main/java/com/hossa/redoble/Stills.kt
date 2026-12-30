package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Fondos fijos de cristal, hechos para Glassbloom con `herramientas/fondos/cristal.py` (por fórmula:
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
    fun find(id: String) = if (id.startsWith(QUIET)) VideoScenes.find(id.removePrefix(QUIET)).let { Still(QUIET + it.id, it.name, it.desc, 0) }
        else ALL.firstOrNull { it.id == id } ?: ALL[0]

    /** Un fondo animado puesto quieto: un cuadro de su video, guardado como imagen. Su id lleva este prefijo. */
    const val QUIET = "v_"
    private fun quietFile(ctx: Context, scene: String) = File(File(ctx.filesDir, "quietos").apply { mkdirs() }, "$scene.jpg")

    /** Saca y guarda el cuadro quieto de [s] (su video ya debe estar en el teléfono). No llamar en el hilo principal. */
    fun quiet(ctx: Context, s: VideoScenes.Info): Still {
        val f = quietFile(ctx, s.id)
        if (!f.exists()) {
            val r = android.media.MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, VideoStore.uri(ctx, s.base) ?: throw IllegalStateException("sin video"))
                val ms = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L
                val b = r.getFrameAtTime(ms * 1000L / 3, android.media.MediaMetadataRetriever.OPTION_CLOSEST) ?: throw IllegalStateException("sin cuadro")
                val tmp = File(f.path + ".part")
                tmp.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                if (!tmp.renameTo(f)) throw IllegalStateException("sin espacio")
            } finally { try { r.release() } catch (e: Exception) { ErrorLog.quiet(e, "Stills:release") } }
        }
        return find(QUIET + s.id)
    }

    /** La imagen, leída a un tamaño cercano al pedido (entera ocupa 18 MB de memoria). */
    fun load(ctx: Context, s: Still, w: Int): Bitmap? {
        if (s.id.startsWith(QUIET)) {
            val id = s.id.removePrefix(QUIET); val f = quietFile(ctx, id)
            // En otro teléfono (copia de ajustes) el cuadro no viaja: mientras tanto, la miniatura
            if (!f.exists()) return VideoScenes.thumb(id)?.let { BitmapFactory.decodeResource(ctx.resources, it, BitmapFactory.Options().apply { inScaled = false }) }
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, b)
            var n = 1; while (b.outWidth / (n * 2) >= w) n *= 2
            return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n })
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(ctx.resources, s.res, o)
        var k = 1; while (o.outWidth / (k * 2) >= w) k *= 2
        return BitmapFactory.decodeResource(ctx.resources, s.res, BitmapFactory.Options().apply { inScaled = false; inSampleSize = k })
    }
    /** El fondo listo para una pantalla de [w] × [h]: la llena, centrado. */
    fun render(ctx: Context, s: Still, w: Int, h: Int): Bitmap? = load(ctx, s, w)?.let { Graphics.makeWallpaper(it, w, h, 0) }
}
