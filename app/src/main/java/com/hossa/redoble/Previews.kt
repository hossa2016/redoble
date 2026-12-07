package com.hossa.redoble

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build

/**
 * Android 15+: el selector de widgets del sistema muestra los de Prisma con tu estilo,
 * colores y fondo (no una captura genérica). Android permite unas 2 llamadas por hora:
 * se publican como mucho 2 por pasada, cada tipo con su propia firma, en rotación,
 * y con datos de muestra (no la canción que sonaba al salir de la app).
 */
object Previews {
    private val KINDS = listOf(Triple("full", 4, 4), Triple("clock", 4, 2), Triple("player", 4, 2), Triple("mini", 1, 1))
    private const val PER_PASS = 1  // el límite de Android es por paquete: una por hora nunca se rechaza

    fun publish(ctx: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val p = ctx.getSharedPreferences("previews", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - p.getLong("at", 0L) < 60 * 60_000L) return
        val sig = Backup.shareCode(ctx).hashCode()
        val mgr = AppWidgetManager.getInstance(ctx)
        val e = p.edit()
        var sent = 0
        for ((id, w, h) in KINDS) {
            if (sent >= PER_PASS) break
            if (p.getInt("sig_$id", 0) == sig) continue
            val cls = WidgetCatalog.byId(id)?.cls ?: continue
            val rv = try {
                if (id == "full") RockWidget.buildViews(ctx, (w * 80 * ctx.resources.displayMetrics.density).toInt(), preview = true, sample = true, hDp = h * 80)
                else Kit.previewViews(ctx, id, w * 80, h * 80)
            } catch (x: Exception) { null } ?: continue
            sent++
            try {
                if (mgr.setWidgetPreview(ComponentName(ctx, cls), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, rv)) e.putInt("sig_$id", sig)
            } catch (x: Exception) { ErrorLog.soft(ctx, x, "vista previa $id") }
        }
        if (sent > 0) e.putLong("at", now)
        e.apply()
    }
}
