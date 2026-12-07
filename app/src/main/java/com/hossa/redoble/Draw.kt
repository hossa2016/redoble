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
