package com.hossa.redoble

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/**
 * Cuándo se redibujan los widgets: todos juntos ([updateAll]), agrupando avisos seguidos
 * ([requestUpdate]) y sin gastar con la pantalla apagada (quedan pendientes para [onScreenOn]).
 * Cómo se dibuja cada uno está en su clase (el Completo, en [RockWidget]).
 */
object WidgetUpdates {
    /** ¿Hay algún widget de Glassbloom puesto (el Completo o una de las piezas)? */
    fun hasWidgets(ctx: Context): Boolean =
        intArrayOf(Widgets.FULL, Widgets.CLOCK, Widgets.APPS, Widgets.PLAYER).any { Widgets.has(ctx, it) } ||
            listOf(MiniWidget::class.java, WeekWidget::class.java, SmartWidget::class.java, AgendaWidget::class.java).any {
                try { AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, it)).isNotEmpty() } catch (e: Exception) { false }
            } || Kit.anyPlaced(ctx)

    /** Redibuja todo, siempre en el hilo de dibujo (desde otro hilo se encola y se agrupa). */
    fun updateAll(ctx: Context) = Draw.coalesce(ctx, "redibujar todo") { updateAllNow(ctx) }

    /** Para workers: redibuja y espera a que termine (el worker no debe acabar con el dibujo encolado). */
    fun updateAllSync(ctx: Context) = Draw.sync(ctx, "redibujar todo (worker)") { updateAllNow(ctx) }

    @Synchronized
    internal fun updateAllNow(ctx: Context) {
        RockWidget.forgetPlayerSig()
        val mgr = AppWidgetManager.getInstance(ctx)
        var ok = false; var any = false
        for (id in mgr.getAppWidgetIds(ComponentName(ctx, RockWidget::class.java))) {
            any = true
            try { RockWidget.update(ctx, mgr, id); ok = true } catch (e: Exception) { ErrorLog.soft(ctx, e, "widget Completo") }
        }
        Widgets.updatePieces(ctx)
        MiniWidget.updateAll(ctx)
        WeekWidget.updateAll(ctx)
        SmartWidget.updateAll(ctx)
        AgendaWidget.updateAll(ctx)
        Kit.updateAll(ctx)
        if (ok || !any) Prefs.setLastDraw(ctx)
    }

    // Los redibujos agrupados corren en el hilo de dibujo, no en el principal
    private val mainH get() = Draw.handler
    @Volatile private var appCtx: Context? = null
    @Volatile private var pendingWhileOff = false
    @Volatile private var pendingFull = false
    private val debounced = Runnable {
        val c = appCtx ?: return@Runnable
        if (pendingFull) { pendingFull = false; updateAll(c) } else RockWidget.updatePlayer(c)
    }

    /** ¿Pantalla encendida? (si no se sabe, sí) */
    fun screenOn(ctx: Context) = try {
        (ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive
    } catch (e: Exception) { true }

    /**
     * Pide un redibujo agrupando cambios seguidos (reproductor). Con la pantalla
     * apagada no redibuja: lo deja pendiente para cuando se encienda (si el
     * servicio en vivo está activo para avisar).
     */
    fun requestUpdate(ctx: Context, delayMs: Long = 600, playerOnly: Boolean = false) {
        val app = ctx.applicationContext
        if (!screenOn(app) && LiveService.running) { pendingWhileOff = true; return }
        if (!playerOnly) pendingFull = true
        appCtx = app
        mainH.removeCallbacks(debounced)
        mainH.postDelayed(debounced, delayMs)
    }

    /** Al encender la pantalla: hora al día y lo que quedó pendiente. */
    fun onScreenOn(ctx: Context) {
        Rules.check(ctx)
        if (pendingWhileOff) { pendingWhileOff = false; updateAll(ctx) } else RockWidget.updateClock(ctx)
        try { Kit.update(ctx, GoldenWidget::class.java) } catch (e: Exception) { ErrorLog.quiet(e, "WidgetUpdates.onScreenOn") }
    }
}
