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
 * Base de todos los widgets de Prisma: lo que manda el sistema (actualizar, cambio de
 * tamaño, borrar) se atiende en el hilo de dibujo, nunca en el principal.
 */
abstract class PrismaProvider : android.appwidget.AppWidgetProvider() {
    final override fun onReceive(ctx: android.content.Context, intent: android.content.Intent) =
        Draw.async(this, ctx, javaClass.simpleName) { handle(ctx, intent) }

    /** Por defecto, lo de siempre (onUpdate, onDeleted…), ya en el hilo de dibujo. */
    open fun handle(ctx: android.content.Context, intent: android.content.Intent) = super.onReceive(ctx, intent)
}
