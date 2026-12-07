package com.hossa.redoble

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build

/**
 * Android 15+: el selector de widgets del sistema muestra los de Prisma con el estilo,
 * los colores y el fondo que elegiste (no una captura genérica). Android limita estas
 * llamadas (unas 2 por hora), así que solo se publica si el estilo cambió.
 */
object Previews {
    private val KINDS = listOf("full" to 4 to 4, "clock" to 4 to 2, "player" to 4 to 2)

    fun publish(ctx: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val sig = Backup.shareCode(ctx).hashCode()
        val p = ctx.getSharedPreferences("previews", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (p.getInt("sig", 0) == sig || now - p.getLong("at", 0L) < 40 * 60_000L) return
        val mgr = AppWidgetManager.getInstance(ctx)
        var any = false
        for ((kc, h) in KINDS) {
            val (id, w) = kc
            val cls = WidgetCatalog.byId(id)?.cls ?: continue
            val rv = Kit.previewViews(ctx, id, w * 80, h * 80) ?: continue
            try {
                if (mgr.setWidgetPreview(ComponentName(ctx, cls), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, rv)) any = true
            } catch (e: Exception) { ErrorLog.soft(ctx, e, "vista previa $id") }
        }
        if (any) p.edit().putInt("sig", sig).putLong("at", now).apply()
    }
}
