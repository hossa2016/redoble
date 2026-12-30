package com.hossa.redoble

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Batería del widget:
 * - Con el servicio en vivo activo: al instante (escucha los cambios de batería).
 * - Sin él: cada 15 minutos (WorkManager) y al conectar el cargador.
 * Sin alarmas exactas: Google Play no las permite para este tipo de app.
 */
object BatteryMonitor {
    /** Conectado a corriente (más fiable en Xiaomi que BatteryManager.isCharging). */
    fun isCharging(ctx: Context): Boolean {
        try {
            val i = ctx.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (i != null) {
                val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                if (plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING) return true
            }
        } catch (e: Exception) { ErrorLog.quiet(e, "BatteryMonitor:36") }
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.isCharging
    }

    /**
     * Porcentaje de batería, el mismo de la barra de estado. Si cambió desde la última lectura, se ponen al
     * día todos los widgets: antes, el que se redibujaba por otro motivo marcaba 91 % y los demás seguían en 92 %.
     */
    fun level(ctx: Context): Int {
        val v = read(ctx)
        val before = lastRead.getAndSet(v)
        if (before != NONE && before != v) Draw.handler.post { Draw.coalesce(ctx.applicationContext, "batería") { refresh(ctx.applicationContext) } }
        return v
    }
    private const val NONE = -2
    private val lastRead = java.util.concurrent.atomic.AtomicInteger(NONE)

    private fun read(ctx: Context): Int {
        // Primero el aviso fijo del sistema: es el número que muestra la barra de estado
        try {
            val i = ctx.applicationContext.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val l = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val sc = (i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
            if (l >= 0) return (l * 100 / sc).coerceIn(0, 100)
        } catch (e: Exception) { ErrorLog.quiet(e, "BatteryMonitor:level") }
        // Plan B: la propiedad. Si tampoco informa (valor fuera de rango) es -1, no 0 %: si no, todo creería que está vacía
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 } ?: -1
    }

    /** Programa la revisión periódica y, si no está cargando, el aviso de cargador. */
    fun check(ctx: Context) {
        schedulePeriodic(ctx)
        if (!isCharging(ctx)) watchCharger(ctx)
    }

    /** Actualiza solo el medidor y el texto de batería en todos los widgets. */
    fun refresh(ctx: Context) {
        // Nunca con el candado del dibujo desde el hilo principal: va al hilo de dibujo
        if (!Draw.onThread()) { Draw.coalesce(ctx, "batería") { refresh(ctx) }; return }
        lastRead.set(read(ctx))   // ya se están poniendo al día: que las lecturas de aquí no pidan otra vuelta
        synchronized(RockWidget) { refreshLocked(ctx) }
    }

    private fun refreshLocked(ctx: Context) {
        try { MiniWidget.updateAll(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "BatteryMonitor:69") }
        try { if (Kit.placed(ctx, VialBatteryWidget::class.java)) VialBatteryWidget.refreshIfChanged(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "BatteryMonitor:70") }
        try { CustomWidget.battery(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "BatteryMonitor:custom") }
        val mgr = AppWidgetManager.getInstance(ctx)
        // El Completo y el de Hora y clima usan el mismo diseño: se actualizan igual
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, RockWidget::class.java)) + Widgets.ids(ctx, Widgets.CLOCK)
        if (ids.isEmpty()) return
        val v = RemoteViews(ctx.packageName, Themes.widget(ctx).layout)
        FullStyle.applyBattery(ctx, v)
        for (id in ids) mgr.partiallyUpdateAppWidget(id, v)
    }

    private fun watchCharger(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<ChargerWorker>()
            .setConstraints(Constraints.Builder().setRequiresCharging(true).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("cargador", ExistingWorkPolicy.KEEP, req)
    }

    /**
     * Un solo despertar periódico: el guardián (cada 30 min) también pone la batería al día.
     * El trabajo de batería de 15 min de versiones anteriores se cancela.
     */
    private fun schedulePeriodic(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork("bateria")
        Guard.schedule(ctx)
    }
}

/** Cada 15 minutos, con o sin cargador: batería al día e intento de reanudar el servicio. */
open class BatteryWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        try {
            Draw.sync(applicationContext, "batería") { BatteryMonitor.refresh(applicationContext) }
            BatteryMonitor.check(applicationContext)
        } catch (e: Exception) { ErrorLog.soft(applicationContext, e, "batería") }
        // Desde segundo plano Android 12+ solo deja arrancarlo con la batería sin restricción
        if (android.os.Build.VERSION.SDK_INT < 31 || Reliable.batteryFree(applicationContext)) LiveService.start(applicationContext)
        return Result.success()
    }
}

/** Se ejecuta al conectar el cargador (mismo trabajo; se conserva el nombre por los trabajos ya programados). */
class ChargerWorker(ctx: Context, params: WorkerParameters) : BatteryWorker(ctx, params)
