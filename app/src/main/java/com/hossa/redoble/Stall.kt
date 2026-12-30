package com.hossa.redoble

import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * Vigila que Glassbloom responda mientras se ve en pantalla. Si el hilo principal pasa más de 3 segundos ocupado, anota en
 * el registro del teléfono qué estaba haciendo (Android a veces entrega el informe de un bloqueo sin ese dato).
 */
object Stall {
    private const val EVERY = 1000L
    private const val LIMIT = 3000L
    @Volatile private var run = 0

    fun start(ctx: Context) {
        if (android.os.Build.FINGERPRINT == "robolectric") return   // en las pruebas el hilo principal no avanza solo
        val app = ctx.applicationContext; val me = ++run; val main = Handler(Looper.getMainLooper())
        Thread({
            var told = false
            while (run == me) {
                val answered = java.util.concurrent.atomic.AtomicBoolean(false)
                main.post { answered.set(true) }
                var waited = 0L
                while (!answered.get() && run == me) {
                    try { Thread.sleep(100) } catch (e: InterruptedException) { return@Thread }
                    waited += 100
                    if (waited >= LIMIT && !told) { told = true; note(app, waited, Looper.getMainLooper().thread.stackTrace) }
                }
                if (answered.get()) told = false
                try { Thread.sleep(EVERY) } catch (e: InterruptedException) { return@Thread }
            }
        }, "prisma-vigia").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }
    fun stop() { run++ }

    internal fun note(ctx: Context, ms: Long, stack: Array<StackTraceElement>) = try {
        Rescue.appendNote(ctx, "=== ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(Now.ms()))}" +
            " · trabado $ms ms · Glassbloom ${BuildConfig.VERSION_NAME}\n" + stack.take(40).joinToString("\n") { "  $it" } + "\n")
    } catch (e: Throwable) { }
}
