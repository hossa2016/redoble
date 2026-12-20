package com.hossa.redoble

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.LinearLayout
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * «Nunca congelado» (★1): un guardián que revisa cada 30 min si HyperOS dejó correr a Prisma.
 * Si hubo un hueco largo (la app estuvo frenada y el widget pudo quedarse con la hora vieja),
 * lo anota, repara el widget y avisa con un botón para arreglarlo. Incluye una prueba de 15 min.
 */
object Guard {
    private const val CHANNEL = "guardian"
    private const val EXPECTED_MIN = 30L
    private fun sp(ctx: Context) = ctx.getSharedPreferences("guard", Context.MODE_PRIVATE)

    /** Veces que el sistema cerró la app en los últimos 7 días (Android 11+; null si no se puede saber). */
    fun systemKills(ctx: Context): Int? {
        if (android.os.Build.VERSION.SDK_INT < 30) return null
        return try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val since = System.currentTimeMillis() - 7 * 24 * 3600_000L
            val sure = setOf(android.app.ApplicationExitInfo.REASON_LOW_MEMORY, android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE)
            val maybe = setOf(android.app.ApplicationExitInfo.REASON_SIGNALED, android.app.ApplicationExitInfo.REASON_OTHER)
            am.getHistoricalProcessExitReasons(ctx.packageName, 0, 100).count { e ->
                if (e.timestamp < since) return@count false
                if (e.reason in sure) return@count true
                // HyperOS anota como «otro» o «señal» también cuando la persona desliza Prisma fuera de Recientes:
                // solo cuenta si no fue la persona y la app no estaba a la vista
                val d = (e.description ?: "").lowercase()
                e.reason in maybe && e.importance >= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_SERVICE &&
                    listOf("remove task", "swipe", "user", "recents", "clear").none { d.contains(it) }
            }
        } catch (e: Exception) { null }
    }

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<GuardWorker>(EXPECTED_MIN, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("guardian", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /**
     * Lo llama el guardián (y la app al abrir). Un bloqueo real es: la hora va dibujada por Prisma
     * («Actualización en vivo»), la pantalla está encendida y el widget lleva más de 10 min sin redibujarse.
     * Así no cuentan las pausas normales de Android con la pantalla apagada ni el teléfono apagado (E1).
     */
    fun check(ctx: Context, fromWorker: Boolean) {
        val s = sp(ctx); val now = System.currentTimeMillis()
        if (fromWorker) s.edit().putLong("lastRun", now).apply()
        // Los avisos de la 19.4.3 contaban como bloqueo el reloj del sistema (que nunca se congela): se borran una vez
        if (!s.getBoolean("reset1944", false)) s.edit().remove("gaps").putBoolean("reset1944", true).apply()
        // Solo se puede congelar la hora que dibuja Prisma (con la letra del tema). Con el reloj del sistema
        // la hora avanza sola aunque Prisma no redibuje: ahí no hay nada que vigilar.
        val drawnClock = Prefs.themeFonts(ctx) && Prefs.themeClock(ctx) && Prefs.liveUpdates(ctx) &&
            (Prefs.el(ctx, "hora") || Widgets.has(ctx, Widgets.CLOCK))
        if (!WidgetUpdates.hasWidgets(ctx) || !drawnClock) return
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        if (!pm.isInteractive) return
        val last = Prefs.lastDraw(ctx); if (last == 0L) return
        val staleMin = (now - last) / 60_000L
        if (staleMin > 10) {
            // Un solo registro por bloqueo (no se cuenta dos veces el mismo)
            val log = (s.getString("gaps", "") ?: "").split(';').filter { it.isNotBlank() }
                .filter { now - (it.substringBefore(',').toLongOrNull() ?: 0L) < 7 * 86_400_000L }
            val lastLogged = log.lastOrNull()?.substringBefore(',')?.toLongOrNull() ?: 0L
            if (now - lastLogged > 30 * 60_000L) {
                s.edit().putString("gaps", (log + "$now,$staleMin").takeLast(20).joinToString(";")).apply()
                if (fromWorker) notifyFrozen(ctx, staleMin)
            }
            // Worker: espera el dibujo. Desde la app (hilo principal): solo se encola, nunca se bloquea la pantalla
            try { if (fromWorker) WidgetUpdates.updateAllSync(ctx) else WidgetUpdates.updateAll(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "Guard:85") }
        }
    }

    /** Bloqueos de los últimos 7 días: (cuántos, el más largo en minutos). */
    fun week(ctx: Context): Pair<Int, Long> {
        val now = System.currentTimeMillis()
        val g = (sp(ctx).getString("gaps", "") ?: "").split(';').filter { it.isNotBlank() }
            .mapNotNull { e -> e.split(',').takeIf { it.size == 2 }?.let { (it[0].toLongOrNull() ?: 0L) to (it[1].toLongOrNull() ?: 0L) } }
            .filter { now - it.first < 7 * 86_400_000L }
        return g.size to (g.maxOfOrNull { it.second } ?: 0L)
    }

    // ---------------------------------------------------------------- prueba de 15 minutos

    fun startTest(ctx: Context) {
        sp(ctx).edit().putLong("testStart", System.currentTimeMillis()).remove("testResult").apply()
        WorkManager.getInstance(ctx).enqueueUniqueWork("guardian_test", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<GuardTestWorker>().setInitialDelay(15, TimeUnit.MINUTES).build())
    }

    fun finishTest(ctx: Context) {
        val s = sp(ctx); val start = s.getLong("testStart", 0L); if (start == 0L) return
        val late = (System.currentTimeMillis() - start) / 60_000L - 15
        s.edit().putString("testResult", if (late <= 10) "ok" else "tarde:$late").putLong("testEnd", System.currentTimeMillis()).apply()
        notifyTest(ctx, late <= 10)
    }

    /** "corriendo", "ok", "tarde", "fallo" (no terminó a tiempo) o null (nunca se hizo). */
    fun testState(ctx: Context): String? {
        val s = sp(ctx); val start = s.getLong("testStart", 0L)
        if (System.currentTimeMillis() - s.getLong("testEnd", System.currentTimeMillis()) > 7 * 86_400_000L) return null
        s.getString("testResult", null)?.let { return it.substringBefore(':') }
        if (start == 0L) return null
        val min = (System.currentTimeMillis() - start) / 60_000L
        return if (min < 40) "corriendo" else "fallo"
    }
    fun testMinutesLeft(ctx: Context) = (15 - (System.currentTimeMillis() - sp(ctx).getLong("testStart", 0L)) / 60_000L).coerceAtLeast(0)

    /** Estado para «Todo listo»: ok si la prueba salió bien y no hubo bloqueos; falta si hubo. */
    fun state(ctx: Context): String {
        val (n, _) = week(ctx); val t = testState(ctx)
        return when { n > 0 || t == "fallo" || t == "tarde" -> "falta"; t == "ok" -> "ok"; else -> "opcional" }
    }

    // ---------------------------------------------------------------- avisos

    private fun canNotify(ctx: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun channel(ctx: Context): NotificationManager {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, I18n.tr(ctx, "Guardián del widget"), NotificationManager.IMPORTANCE_LOW))
        return nm
    }

    private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 350, Intent(ctx, MainActivity::class.java).putExtra("guard", true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun notifyFrozen(ctx: Context, gapMin: Long) {
        val s = sp(ctx); val now = System.currentTimeMillis()
        if (!canNotify(ctx) || now - s.getLong("lastNotice", 0L) < 12 * 3_600_000L) return
        s.edit().putLong("lastNotice", now).apply()
        val time = if (gapMin >= 120) I18n.tr(ctx, "{} h").replace("{}", (gapMin / 60).toString()) else I18n.tr(ctx, "{} min").replace("{}", gapMin.toString())
        channel(ctx).notify(350, NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(I18n.tr(ctx, "Tu widget estuvo quieto {}").replace("{}", time))
            .setContentText(I18n.tr(ctx, "HyperOS frenó a Prisma. Ya lo repararon; toca para que no vuelva a pasar."))
            .setAutoCancel(true).setContentIntent(open(ctx)).build())
    }

    private fun notifyTest(ctx: Context, ok: Boolean) {
        if (!canNotify(ctx)) return
        channel(ctx).notify(351, NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(I18n.tr(ctx, if (ok) "Prueba superada" else "La prueba llegó tarde"))
            .setContentText(I18n.tr(ctx, if (ok) "HyperOS deja trabajar a Prisma: tu widget no se va a congelar." else "HyperOS está frenando a Prisma. Toca para ver los pasos."))
            .setAutoCancel(true).setContentIntent(open(ctx)).build())
    }
}

class GuardWorker(ctx: Context, p: WorkerParameters) : Worker(ctx, p) {
    override fun doWork(): Result {
        val ctx = applicationContext
        try { Guard.check(ctx, fromWorker = true) } catch (e: Exception) { ErrorLog.soft(ctx, e, "guardián") }
        // El mismo despertar pone la batería al día (antes era otro trabajo cada 15 min)
        try { Draw.sync(ctx, "batería") { BatteryMonitor.refresh(ctx) } } catch (e: Exception) { ErrorLog.soft(ctx, e, "batería") }
        if (Prefs.liveUpdates(ctx) && (android.os.Build.VERSION.SDK_INT < 31 || Reliable.batteryFree(ctx))) LiveService.start(ctx)
        return Result.success()
    }
}

class GuardTestWorker(ctx: Context, p: WorkerParameters) : Worker(ctx, p) {
    override fun doWork(): Result { try { Guard.finishTest(applicationContext) } catch (e: Exception) { ErrorLog.quiet(e, "Guard:178") }; return Result.success() }
}

/** Pantalla del guardián: cómo va y los 3 pasos para que HyperOS no congele el widget. */
internal fun MainActivity.showGuard() {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val (n, longest) = Guard.week(this)
    fun line(ok: Boolean?, text: String) = box.addView(ui.text((when (ok) { true -> "✓  "; false -> "✗  "; null -> "•  " }) + text, ui.cond, 16f,
        when (ok) { true -> Ui.OK; false -> Ui.ALERT; null -> Ui.MUTED }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    line(n == 0, if (n == 0) I18n.tr(this, "Sin bloqueos en los últimos 7 días")
        else I18n.tr(this, if (n == 1) "1 bloqueo esta semana ({} min)" else "{} bloqueos esta semana (el más largo: {} min)")
            .let { if (n == 1) it.replace("{}", longest.toString()) else it.replaceFirst("{}", n.toString()).replaceFirst("{}", longest.toString()) })
    // Evidencia real (Android 11+): cuántas veces el sistema cerró Prisma esta semana
    Guard.systemKills(this)?.let { k ->
        line(k == 0, if (k == 0) I18n.tr(this, "El teléfono no cerró Prisma esta semana")
            else if (k == 1) I18n.tr(this, "El teléfono cerró Prisma una vez esta semana")
            else I18n.tr(this, "El teléfono cerró Prisma {} veces esta semana").replace("{}", k.toString()))
    }
    when (Guard.testState(this)) {
        "ok" -> line(true, I18n.tr(this, "Prueba de 15 min: superada"))
        "tarde", "fallo" -> line(false, I18n.tr(this, "Prueba de 15 min: HyperOS frenó a Prisma"))
        "corriendo" -> line(null, I18n.tr(this, "Prueba en curso: faltan {} min").replace("{}", Guard.testMinutesLeft(this).toString()))
        else -> line(null, I18n.tr(this, "Todavía no hiciste la prueba de 15 min"))
    }
    box.addView(ui.note("Haz estos pasos una vez. Después, la prueba te dice si quedó bien.", sp = 15f),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    fun step(title: String, sub: String, act: (() -> Unit)?) = box.addView(ui.actionRow(title, R.drawable.ic_check, I18n.tr(this, sub)).apply {
        if (act != null) setOnClickListener { act() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    step("1. Ahorro de batería: Sin restricciones", "Info de la app › Ahorro de batería › Sin restricciones") {
        toast("Busca «Ahorro de batería» y elige «Sin restricciones»"); openAppInfo() }
    if (AddFlow.isXiaomi()) step("2. Inicio automático", "Actívalo para Prisma") { openAutostart() }
    step(if (AddFlow.isXiaomi()) "3. Bloquear en Recientes" else "2. Bloquear en Recientes",
        "Abre Recientes, mantén presionada la tarjeta de Prisma y toca el candado", null)
    ui.sheet("Nunca congelado", null, content = box, actions = listOf(
        (if (Guard.testState(this) == "corriendo") "Reiniciar la prueba" else "Probar 15 minutos") to {
            Guard.startTest(this); toast("Prueba iniciada: en 15 min te aviso cómo salió")
            if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            build()
        }), dismissLabel = "Listo")
}
