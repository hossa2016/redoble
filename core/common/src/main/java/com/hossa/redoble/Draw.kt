package com.hossa.redoble

import android.content.BroadcastReceiver
import android.os.Handler
import android.os.HandlerThread

/**
 * Un solo hilo para dibujar los widgets: nunca en el hilo principal (evita que la app
 * o el launcher se traben) y nunca dos dibujos a la vez.
 */
object Draw {
    private val thread = HandlerThread("prisma-dibujo").apply { start() }
    val handler = Handler(thread.looper)

    /** Corre el trabajo en el hilo de dibujo; los errores quedan en el registro. */
    fun post(ctx: android.content.Context, where: String, block: () -> Unit) {
        val app = ctx.applicationContext
        handler.post { try { block() } catch (e: Throwable) { ErrorLog.soft(app, e, where) } }
    }

    /** ¿Ya estamos en el hilo de dibujo? */
    fun onThread(): Boolean = android.os.Looper.myLooper() == thread.looper

    private val queued = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Corre [block] en el hilo de dibujo: al momento si ya estamos ahí; si no, se encola
     * una sola vez aunque lo pidan muchas veces seguidas (las llamadas se agrupan).
     */
    fun coalesce(ctx: android.content.Context, key: String, block: () -> Unit) {
        if (onThread()) { block(); return }
        if (!queued.add(key)) return
        val app = ctx.applicationContext
        handler.post {
            queued.remove(key)
            try { block() } catch (e: Throwable) { ErrorLog.soft(app, e, key) }
        }
    }

    /**
     * Para workers y receptores sin goAsync: corre [block] en el hilo de dibujo y espera a que termine
     * (como mucho [timeoutMs]). Así el sistema no congela el proceso con el dibujo a medias.
     */
    fun sync(ctx: android.content.Context, where: String, timeoutMs: Long = 8_000L, block: () -> Unit) {
        if (onThread()) { block(); return }
        // Desde el hilo principal nunca se espera (sería un ANR): se encola y listo
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) { coalesce(ctx, where, block); return }
        val done = java.util.concurrent.CountDownLatch(1)
        val app = ctx.applicationContext
        handler.post { try { block() } catch (e: Throwable) { ErrorLog.soft(app, e, where) } finally { done.countDown() } }
        try { done.await(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (e: InterruptedException) { }
    }

    /** Para receptores: mantiene vivo el aviso mientras se dibuja (goAsync). */
    fun async(r: BroadcastReceiver, ctx: android.content.Context, where: String, block: () -> Unit) {
        val pending = try { r.goAsync() } catch (e: Throwable) { null }
        val app = ctx.applicationContext
        handler.post {
            try { block() } catch (e: Throwable) { ErrorLog.soft(app, e, where) }
            finally { try { pending?.finish() } catch (e: Throwable) { } }
        }
    }
}

/**
 * Base de todos los widgets de Glassbloom: lo que manda el sistema (actualizar, cambio de
 * tamaño, borrar) se atiende en el hilo de dibujo, nunca en el principal.
 */
abstract class PrismaProvider : android.appwidget.AppWidgetProvider() {
    final override fun onReceive(ctx: android.content.Context, intent: android.content.Intent) =
        Draw.async(this, ctx, javaClass.simpleName) {
            if (intent.action == android.appwidget.AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                intent.getIntArrayExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_IDS)?.let { onArrive?.invoke(ctx, javaClass, it) }
            handle(ctx, intent)
        }

    companion object {
        /** Antes de dibujar los que manda el sistema: la app mira si alguno es uno que se está volviendo a poner. */
        @Volatile var onArrive: ((android.content.Context, Class<*>, IntArray) -> Unit)? = null
    }

    /** Por defecto, lo de siempre (onUpdate, onDeleted…), ya en el hilo de dibujo. */
    open fun handle(ctx: android.content.Context, intent: android.content.Intent) = super.onReceive(ctx, intent)
}
