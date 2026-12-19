package com.hossa.redoble

import android.content.Context
import android.content.Intent
import java.io.File

/** Registro de errores en el teléfono; el usuario decide si lo comparte. */
object ErrorLog {
    private const val MAX = 40_000
    fun file(ctx: Context) = File(ctx.filesDir, "errores.txt")

    @Synchronized
    fun write(ctx: Context, e: Throwable, note: String = "cierre") {
        val f = file(ctx)
        val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
        val head = "=== ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} · $note · " +
            "Prisma ${version(ctx)} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n"
        val old = if (f.exists()) f.readText() else ""
        f.writeText((old + head + sw.toString().take(6000) + "\n").takeLast(MAX))
    }

    /** Para los errores que la app atrapa y sigue funcionando. */
    private val lastSoft = HashMap<String, Long>()
    fun soft(ctx: Context, e: Throwable, where: String) {
        // El mismo error, como mucho una vez cada 10 min: el registro no se llena con repeticiones
        val key = where + "|" + e.javaClass.name
        val now = System.currentTimeMillis()
        synchronized(lastSoft) { if (now - (lastSoft[key] ?: 0L) < 10 * 60_000L) return; lastSoft[key] = now }
        try { write(ctx, e, where) } catch (x: Throwable) { }
    }

    /** Contexto de la app, para registrar desde lugares sin Context a mano. */
    @Volatile var app: Context? = null
    /** Error atrapado donde antes se ignoraba en silencio: queda en el registro (con el mismo límite). */
    fun quiet(e: Throwable, where: String) { app?.let { soft(it, e, where) } }

    private fun version(ctx: Context): String = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }

    fun has(ctx: Context) = file(ctx).let { it.exists() && it.length() > 0 }
    fun clear(ctx: Context) { file(ctx).delete() }

    /** Abre «Compartir» con el texto del registro. */
    fun share(ctx: Context) {
        val text = file(ctx).takeIf { it.exists() }?.readText() ?: return
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Prisma Widgets · informe de errores")
            putExtra(Intent.EXTRA_TEXT, text)
        }, "Enviar informe de errores").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
