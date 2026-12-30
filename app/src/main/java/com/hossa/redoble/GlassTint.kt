package com.hossa.redoble

import android.app.WallpaperManager
import android.content.Context

/**
 * Color del vidrio líquido (Ajustes › Vidrio líquido): «Del fondo» (de fábrica) toma el tono principal
 * del fondo de pantalla, oscurecido; «Neutro» no tiene color; «Azulado» es el de siempre.
 * Android informa los colores del fondo sin permisos; si no los da, se usa el neutro.
 */
object GlassTint {
    const val FONDO = "fondo"; const val NEUTRO = "neutro"; const val AZUL = "azul"
    /** Cuánto vale la última lectura si el proceso no recibió el aviso de cambio. */
    private const val FRESH_MS = 60_000L

    @Volatile private var wall: Int? = null
    @Volatile private var readAt = 0L

    /** Conecta el motor de vidrio y escucha los cambios de fondo (mientras la app esté viva). */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        LiquidGlass.ink = { ink(it) }
        try {
            WallpaperManager.getInstance(app).addOnColorsChangedListener({ _, which ->
                if (which and WallpaperManager.FLAG_SYSTEM != 0) onWallpaper(app)
            }, android.os.Handler(android.os.Looper.getMainLooper()))
        } catch (e: Exception) { ErrorLog.quiet(e, "GlassTint.start") }
    }

    fun ink(ctx: Context): Int = when (Prefs.glassTint(ctx)) {
        AZUL -> LiquidGlass.INK_BASE
        NEUTRO -> LiquidGlass.INK_NEUTRAL
        else -> fromWallpaper(ctx)
    }

    private fun fromWallpaper(ctx: Context): Int {
        val now = android.os.SystemClock.elapsedRealtime()
        wall?.let { if (now - readAt < FRESH_MS) return it }
        val c = try { WallpaperManager.getInstance(ctx).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb() }
            catch (e: Exception) { ErrorLog.quiet(e, "GlassTint.read"); null }
        return (if (c == null) LiquidGlass.INK_NEUTRAL else LiquidGlass.inkFrom(c)).also { wall = it; readAt = now }
    }

    /** Cambió el fondo: se redibuja solo si el color del vidrio es otro. */
    private fun onWallpaper(app: Context) {
        val old = wall; readAt = 0L
        if (Prefs.glassTint(app) != FONDO) return
        Draw.post(app, "color del vidrio") { if (fromWallpaper(app) != old) WidgetUpdates.updateAll(app) }
    }
}
