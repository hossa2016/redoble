package com.hossa.redoble

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextClock
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils

/**
 * Panel de Prisma (experimental): una manija fina en el borde de la pantalla que abre un
 * panel propio con la hora, la música, accesos rápidos, el volumen y las notificaciones.
 * Va encima de las apps (permiso «Mostrar sobre otras apps»); no reemplaza el de Xiaomi.
 */
class PanelService : Service() {
    private lateinit var wm: WindowManager
    private var handle: View? = null
    private var panel: View? = null
    private var torchOn = false
    private var torchId: String? = null
    private val torchCb = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { if (cameraId == torchId) torchOn = enabled }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        try {
            val cm = getSystemService(CAMERA_SERVICE) as CameraManager
            torchId = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            cm.registerTorchCallback(torchCb, null)
        } catch (e: Exception) { }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIF, notification())
        } catch (e: Exception) { }
        if (!Prefs.panelOn(this) || !canDraw(this)) { stopSelf(); return START_NOT_STICKY }
        running = true
        placeHandle()
        if (intent?.action == ACTION_OPEN) showPanel()
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        hidePanel(); handle?.let { try { wm.removeView(it) } catch (e: Exception) { } }; handle = null
        try { (getSystemService(CAMERA_SERVICE) as CameraManager).unregisterTorchCallback(torchCb) } catch (e: Exception) { }
        super.onDestroy()
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()
    private val overlayType get() = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    // ------------------------------------------------------------ manija

    @SuppressLint("ClickableViewAccessibility")
    private fun placeHandle() {
        handle?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        val right = Prefs.panelSide(this) != "izq"
        val th = Themes.saved(this)
        val v = FrameLayout(this)
        val bar = View(this).apply { background = GradientDrawable().apply { cornerRadius = dp(3f).toFloat(); setColor(ColorUtils.setAlphaComponent(th.accent(this@PanelService), 150)) } }
        v.addView(bar, FrameLayout.LayoutParams(dp(4f), dp(70f), (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL))
        v.contentDescription = I18n.tr(this, "Abrir el panel de Prisma")
        var x0 = 0f
        v.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> x0 = e.rawX
                MotionEvent.ACTION_UP -> {
                    val dx = e.rawX - x0
                    if (kotlin.math.abs(dx) < dp(6f) || (if (right) -dx else dx) > dp(18f)) showPanel()
                }
            }
            true
        }
        val h = resources.displayMetrics.heightPixels
        val lp = WindowManager.LayoutParams(dp(18f), dp(96f), overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or (if (right) Gravity.END else Gravity.START)
            y = (h * 0.85f * Prefs.panelPos(this@PanelService) / 100f).toInt()
        }
        try { wm.addView(v, lp); handle = v } catch (e: Exception) { ErrorLog.soft(this, e, "panel manija") }
    }

    // ------------------------------------------------------------ panel

    private fun hidePanel() { panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }; panel = null }

    private fun font(id: Int): Typeface? = try { ResourcesCompat.getFont(this, id) } catch (e: Exception) { null }

    private fun text(s: String, size: Float, color: Int, face: Int = R.font.jakarta_regular) = TextView(this).apply {
        text = s; setTextSize(TypedValue.COMPLEX_UNIT_SP, size); setTextColor(color); typeface = font(face)
    }

    private fun round(color: Int, r: Float, stroke: Int = 0) = GradientDrawable().apply {
        cornerRadius = dp(r).toFloat(); setColor(color); if (stroke != 0) setStroke(dp(1f), stroke)
    }

    private fun showPanel() {
        hidePanel()
        val th = Themes.saved(this)
        val acc = th.accent(this)
        val head = Color.parseColor("#F5F2EC"); val dim = Color.parseColor("#B9B2A7")
        val card = Color.parseColor("#E6181513")
        val root = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) { hidePanel(); return true }
                return super.dispatchKeyEvent(event)
            }
        }
        root.setBackgroundColor(Color.argb(150, 0, 0, 0))
        root.setOnClickListener { hidePanel() }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(36f), dp(18f), dp(24f))
            isClickable = true
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(ColorUtils.blendARGB(Themes.widgetColor(this@PanelService, th), Color.BLACK, 0.35f), Color.parseColor("#F20A0908")))
                .apply { cornerRadii = FloatArray(8) { i -> if (i >= 4) dp(28f).toFloat() else 0f } }
        }
        // Hora y fecha
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        top.addView(TextClock(this).apply {
            format12Hour = "h:mm"; format24Hour = "H:mm"; setTextSize(TypedValue.COMPLEX_UNIT_SP, 56f); setTextColor(head)
            typeface = font(R.font.jakarta_bold); includeFontPadding = false
        })
        top.addView(TextClock(this).apply {
            format12Hour = "EEE d MMM"; format24Hour = "EEE d MMM"; setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); setTextColor(acc)
            typeface = font(R.font.jakarta_semibold); setPadding(dp(12f), 0, 0, dp(10f))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(text("✕", 22f, dim).apply { setPadding(dp(12f), dp(8f), dp(4f), dp(14f)); contentDescription = I18n.tr(this@PanelService, "Cerrar"); setOnClickListener { hidePanel() } })
        col.addView(top)
        val bt = if (Prefs.btBattery(this)) BtBattery.all(this) else emptyList()
        val info = listOfNotNull(I18n.tr(this, "Batería") + " " + BatteryMonitor.level(this) + " %",
            Prefs.weatherNow(this).ifBlank { null }) + bt.map { "${it.first} ${it.second} %" }
        col.addView(text(info.joinToString("  ·  "), 13f, dim), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2f); bottomMargin = dp(14f) })

        // Música
        Player.nowTrack(this)?.let { (t, a) ->
            val m = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = round(card, 20f, ColorUtils.setAlphaComponent(acc, 60)); setPadding(dp(14f), dp(10f), dp(8f), dp(10f)) }
            val art = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true; background = round(Color.DKGRAY, 10f)
                Player.nowArt(this@PanelService)?.let { setImageBitmap(it) } }
            m.addView(art, LinearLayout.LayoutParams(dp(48f), dp(48f)))
            m.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(12f), 0, dp(6f), 0)
                addView(text(t, 16f, head, R.font.jakarta_semibold).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                addView(text(a, 13f, dim).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            listOf("⏮" to Player.ACTION_PREV, if (Player.playingNow(this)) "⏸" to Player.ACTION_PLAY_PAUSE else "▶" to Player.ACTION_PLAY_PAUSE,
                "⏭" to Player.ACTION_NEXT).forEach { (g, act) ->
                m.addView(text(g, 22f, head).apply { gravity = Gravity.CENTER
                    setOnClickListener { Player.handle(this@PanelService, act); postDelayed({ if (panel != null) showPanel() }, 500) } },
                    LinearLayout.LayoutParams(dp(42f), dp(48f)))
            }
            col.addView(m, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14f) })
        }

        // Accesos rápidos
        val sleepOn = SleepTimer.left(this) > 0
        val quick = listOf(
            Triple("Wi-Fi", false) { settingsPanel(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS) },
            Triple("Datos", false) { settingsPanel(if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_DATA_ROAMING_SETTINGS) },
            Triple("Bluetooth", false) { settingsPanel(Settings.ACTION_BLUETOOTH_SETTINGS) },
            Triple("Linterna", torchOn) { torch(); showPanel() },
            Triple(if (sleepOn) "${SleepTimer.left(this)} min" else "Dormir", sleepOn) { NewActions.handle(this, NewActions.SLEEP); showPanel() },
            Triple("Estilo", false) { Tiles.nextTheme(this); showPanel() },
            Triple("Prisma", false) { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); hidePanel() },
            Triple("Ajustes", false) { settingsPanel(Settings.ACTION_SETTINGS) })
        val glyph = mapOf("Wi-Fi" to "◠", "Datos" to "⇅", "Bluetooth" to "ᛒ", "Linterna" to "✦", "Estilo" to "◐", "Prisma" to "◆", "Ajustes" to "⚙")
        quick.chunked(4).forEach { row ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEach { (label, on, act) ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(6f), 0, dp(6f))
                    contentDescription = I18n.tr(this@PanelService, label); setOnClickListener { act() }
                }
                cell.addView(text(glyph[label] ?: "☾", 20f, if (on) Kit.onAccent(acc) else head).apply {
                    gravity = Gravity.CENTER; background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (on) acc else Color.parseColor("#33FFFFFF")) }
                }, LinearLayout.LayoutParams(dp(54f), dp(54f)))
                cell.addView(text(I18n.tr(this, label), 12f, dim).apply { gravity = Gravity.CENTER; maxLines = 1 }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4f) })
                r.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
            }
            col.addView(r)
        }

        // Volumen de la música
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val vol = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4f), dp(10f), dp(4f), dp(6f)) }
        vol.addView(text("🔊", 16f, head))
        vol.addView(SeekBar(this).apply {
            max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC); progress = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            progressTintList = android.content.res.ColorStateList.valueOf(acc); thumbTintList = android.content.res.ColorStateList.valueOf(acc)
            contentDescription = I18n.tr(this@PanelService, "Volumen")
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) try { am.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0) } catch (e: Exception) { } }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }, LinearLayout.LayoutParams(0, dp(40f), 1f))
        col.addView(vol)

        // Notificaciones
        val nl = MediaListener.instance
        val sbns = try { nl?.activeNotifications?.filter { it.isClearable && it.packageName != packageName && (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
                !it.notification.extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank() }
            ?.sortedByDescending { it.postTime }?.take(20) } catch (e: Exception) { null }
        val nhead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nhead.addView(text(I18n.tr(this, "NOTIFICACIONES"), 12f, acc, R.font.jakarta_semibold).apply { letterSpacing = 0.18f }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!sbns.isNullOrEmpty()) nhead.addView(text(I18n.tr(this, "Borrar todo"), 13f, dim).apply {
            setPadding(dp(10f), dp(8f), 0, dp(8f))
            setOnClickListener { try { nl?.cancelAllNotifications() } catch (e: Exception) { }; postDelayed({ showPanel() }, 300) }
        })
        col.addView(nhead, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10f); bottomMargin = dp(6f) })
        when {
            nl == null -> col.addView(text(I18n.tr(this, "Da a Prisma el acceso a notificaciones (el del reproductor) para verlas aquí."), 13f, dim))
            sbns.isNullOrEmpty() -> col.addView(text(I18n.tr(this, "Todo al día"), 14f, dim))
            else -> sbns.groupBy { it.packageName }.forEach { (pkg, list) -> col.addView(group(pkg, list, head, dim, card), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8f) }) }
        }

        val scroll = ScrollView(this).apply { isFillViewport = false; addView(col); isClickable = false }
        root.addView(scroll, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        val lp = WindowManager.LayoutParams(-1, -1, overlayType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        try { wm.addView(root, lp); panel = root; root.requestFocus() } catch (e: Exception) { ErrorLog.soft(this, e, "panel") }
    }

    /** Las notificaciones de una app juntas (como en las capturas: hasta 3 y «N más»). */
    private fun group(pkg: String, list: List<StatusBarNotification>, head: Int, dim: Int, card: Int): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = round(card, 20f); setPadding(dp(14f), dp(10f), dp(10f), dp(10f)) }
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
        val hdr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(ImageView(this).apply { try { setImageDrawable(packageManager.getApplicationIcon(pkg)) } catch (e: Exception) { } }, LinearLayout.LayoutParams(dp(20f), dp(20f)))
        hdr.addView(text(label + if (list.size > 1) " · ${list.size}" else "", 13f, dim, R.font.jakarta_semibold).apply { setPadding(dp(8f), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(hdr)
        list.take(3).forEach { sbn ->
            val ex = sbn.notification.extras
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6f), 0, 0) }
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(), 15f, head, R.font.jakarta_semibold).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                val body = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                if (body.isNotBlank()) addView(text(body, 13f, dim).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(text("✕", 15f, dim).apply {
                setPadding(dp(12f), dp(6f), dp(4f), dp(6f)); contentDescription = I18n.tr(this@PanelService, "Descartar")
                setOnClickListener { try { MediaListener.instance?.cancelNotification(sbn.key) } catch (e: Exception) { }; postDelayed({ showPanel() }, 250) }
            })
            row.setOnClickListener {
                try {
                    val o = if (Build.VERSION.SDK_INT >= 34) android.app.ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle() else null
                    sbn.notification.contentIntent?.send(this, 0, null, null, null, null, o)
                } catch (e: Exception) { }
                hidePanel()
            }
            box.addView(row)
        }
        if (list.size > 3) box.addView(text(I18n.tr(this, "{} más").replace("{}", (list.size - 3).toString()), 13f, dim).apply { setPadding(0, dp(6f), 0, 0) })
        return box
    }

    private fun settingsPanel(action: String) {
        try { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
        hidePanel()
    }

    private fun torch() {
        val id = torchId ?: return
        try { (getSystemService(CAMERA_SERVICE) as CameraManager).setTorchMode(id, !torchOn); torchOn = !torchOn } catch (e: Exception) { }
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) nm.createNotificationChannel(
            NotificationChannel(CHANNEL, I18n.tr(this, "Panel de Prisma"), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
        val open = PendingIntent.getActivity(this, 1, Intent(this, PanelOpenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(I18n.tr(this, "Panel de Prisma")).setContentText(I18n.tr(this, "Toca para abrirlo"))
            .setPriority(NotificationCompat.PRIORITY_MIN).setOngoing(true).setSilent(true).setShowWhen(false)
            .setContentIntent(open).build()
    }

    companion object {
        private const val CHANNEL = "panel"
        private const val NOTIF = 43
        const val ACTION_OPEN = "com.hossa.redoble.PANEL_OPEN"
        @Volatile var running = false
            private set

        fun canDraw(ctx: Context) = Settings.canDrawOverlays(ctx)

        /** Arranca, reacomoda o detiene el panel según los ajustes. */
        fun sync(ctx: Context) {
            if (Prefs.panelOn(ctx) && canDraw(ctx)) try { ContextCompat.startForegroundService(ctx, Intent(ctx, PanelService::class.java)) } catch (e: Exception) { }
            else try { ctx.stopService(Intent(ctx, PanelService::class.java)) } catch (e: Exception) { }
        }

        fun open(ctx: Context) {
            if (!Prefs.panelOn(ctx) || !canDraw(ctx)) return
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, PanelService::class.java).setAction(ACTION_OPEN)) } catch (e: Exception) { }
        }
    }
}

/** Abre el panel desde el botón del centro de control (y cierra la cortina). */
class PanelOpenActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        if (Prefs.panelOn(this) && PanelService.canDraw(this)) PanelService.open(this)
        else startActivity(Intent(this, MainActivity::class.java).putExtra("section", "panel"))
        finish()
    }
}
