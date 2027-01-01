package com.hossa.redoble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Servicio ligero que escucha la batería en tiempo real para que el widget
 * muestre al instante cuando se conecta o desconecta el cargador.
 */
class LiveService : Service() {

    private var lastLevel = -1
    private var lastPlugged = -1

    /** Lee el último estado de la batería (aviso fijo: no registra nada ni despierta la app). */
    private fun battery(ctx: Context) {
        val i = try { ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) } catch (e: Exception) { null } ?: return
        receiver.onReceive(ctx, i)
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_POWER_CONNECTED) Charge.onPlug(ctx)
            when (intent.action) {
                // Sin BATTERY_CHANGED (al cargar llega decenas de veces por hora y despierta la app):
                // la batería se lee del aviso fijo al conectar/desconectar, al encender la pantalla y en cada minuto
                Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_BATTERY_LOW, Intent.ACTION_BATTERY_OKAY ->
                    battery(ctx)
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = if (level >= 0) level * 100 / scale else -1
                    val plugged = if (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) 1 else 0
                    if (pct != lastLevel || plugged != lastPlugged) {
                        lastLevel = pct
                        lastPlugged = plugged
                        BatteryMonitor.refresh(ctx)
                    }
                }
                Intent.ACTION_TIME_TICK -> { if ((ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive) battery(ctx); Draw.post(ctx, "hora al minuto") { RockWidget.updateClock(ctx); try { CustomWidget.minute(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "LiveService:custom") } } }
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> { } // lo redibuja el widget (una sola vez)
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> Draw.post(ctx, "pantalla encendida") {
                    BatteryMonitor.refresh(ctx)
                    WidgetUpdates.onScreenOn(ctx)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, notification(), type)
        } catch (e: Exception) {
            // Android no lo dejó pasar a primer plano: queda anotado y la app lo muestra
            Prefs.setLivePaused(this, true)
            ErrorLog.soft(this, e, "en vivo: primer plano")
            try { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) } catch (x: Exception) { }
            stopSelf()
            return
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_LOW); addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        battery(this)   // estado inicial (antes llegaba con el registro de BATTERY_CHANGED)
        running = true
        // Ya hay quien avance la hora: pasar al reloj con la letra del tema
        val app = applicationContext
        Draw.post(app, "en vivo encendido") { WidgetUpdates.updateAll(app) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (e: Exception) { ErrorLog.quiet(e, "LiveService:96") }
        running = false
        // Sin servicio, volver al reloj del sistema (que avanza solo)
        val app = applicationContext
        Draw.post(app, "en vivo apagado") { WidgetUpdates.updateAll(app) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, I18n.tr(this, "Widget en vivo"), NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Mantiene la batería del widget al día"
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_app)
            .setContentTitle("Glassbloom")
            .setContentText(I18n.tr(this, "Widget en vivo"))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL = "en_vivo"
        private const val NOTIF_ID = 42

        /** Si el servicio está vivo en este proceso. */
        @Volatile var running = false
            private set

        fun stop(ctx: Context) {
            try { ctx.stopService(Intent(ctx, LiveService::class.java)) } catch (e: Exception) { ErrorLog.quiet(e, "LiveService:141") }
        }

        /** Arranca el servicio si se puede (desde segundo plano Android puede negarlo). */
        fun start(ctx: Context) {
            if (!Prefs.liveUpdates(ctx)) return
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, LiveService::class.java))
                Prefs.setLivePaused(ctx, false)
            } catch (e: Exception) {
                // Android 12+ no deja arrancarlo desde segundo plano (salvo batería sin restricciones):
                // queda anotado y la app lo muestra; se reanuda al abrir Glassbloom o tocar el widget
                Prefs.setLivePaused(ctx, true)
                ErrorLog.soft(ctx, e, "arranque en vivo")
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        // Solo los avisos del sistema que declara el manifiesto (otra app no puede forzarlo)
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Draw.async(this, ctx, "arranque") { boot(ctx) }
    }

    private fun boot(ctx: Context) {
        LiveService.start(ctx)
        WidgetUpdates.updateAll(ctx)
        BatteryMonitor.check(ctx)
        // «Bajar el Telón» sobrevive a un reinicio (las alarmas del sistema se borran al apagar)
        val left = Prefs.sleepAt(ctx) - Now.ms()
        if (left > 60_000L) SleepTimer.start(ctx, (left / 60_000L).toInt()) else if (Prefs.sleepAt(ctx) > 0) Prefs.setSleepAt(ctx, 0L)
    }
}
