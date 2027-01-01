package com.hossa.redoble

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.service.dreams.DreamService
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * Protector de pantalla de Glassbloom (Android lo muestra mientras el teléfono carga o
 * está en su base). Es lo más cercano a la pantalla siempre activa que una app puede
 * ofrecer: hora, clima y reproductor de Glassbloom sobre el fondo elegido, con poco brillo.
 * Se mueve un poco cada minuto para no marcar la pantalla.
 */
class PrismaDream : DreamService() {
    private val main = Handler(Looper.getMainLooper())
    private var clockHost: FrameLayout? = null
    private var playerHost: FrameLayout? = null
    private var column: LinearLayout? = null
    private var video: VideoSurfaceView? = null

    private val refreshClock = object : Runnable {
        override fun run() {
            drawClock(); nudge()
            // Al empezar el minuto siguiente
            main.postDelayed(this, 60_000L - Now.ms() % 60_000L + 200)
        }
    }
    private val refreshPlayer = object : Runnable {
        override fun run() { drawPlayer(); main.postDelayed(this, 4_000) }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true      // los botones del reproductor funcionan
        isFullscreen = true
        // Animación de carga: cualquier toque la quita; empieza con brillo y a los 20 s baja
        if (Prefs.dreamBg(this) == "charge") {
            isInteractive = false; setContentView(ChargeView(this)); main.postDelayed({ isScreenBright = false }, 20_000L); return
        }
        isScreenBright = false    // brillo bajo, como la pantalla siempre activa

        // Esfera de cristal: solo la hora en vidrio sobre negro (lo que menos gasta)
        if (Prefs.dreamBg(this) == "orb") { setContentView(OrbClockView(this)); return }

        val dm = resources.displayMetrics
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        // Fondo: el animado elegido, la imagen del tema o negro puro
        when (Prefs.dreamBg(this)) {
            "black" -> {}
            else -> if (Prefs.wallStyle(this) == "anim") {
                video = VideoSurfaceView(this).apply { scene = VideoScenes.find(Prefs.liveScene(this@PrismaDream)) }
                root.addView(video, FrameLayout.LayoutParams(-1, -1))
            } else {
                val bmp = try {
                    Themes.styledWallpaper(this, Themes.current(this), dm.widthPixels / 2, dm.heightPixels / 2)
                } catch (e: Throwable) { null }
                if (bmp != null) root.addView(ImageView(this).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO;
                    scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(bmp)
                }, FrameLayout.LayoutParams(-1, -1))
            }
        }
        // Velo oscuro: menos brillo y menos gasto
        if (Prefs.dreamBg(this) != "black")
            root.addView(View(this).apply { setBackgroundColor(Color.argb(0x8C, 0, 0, 0)) }, FrameLayout.LayoutParams(-1, -1))

        val wDp = minOf((dm.widthPixels / dm.density).toInt() - 48, 420)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        clockHost = FrameLayout(this)
        playerHost = FrameLayout(this)
        column!!.addView(clockHost, LinearLayout.LayoutParams(dp(wDp), dp(230)))
        column!!.addView(playerHost, LinearLayout.LayoutParams(dp(wDp), dp(112)).apply { topMargin = dp(18) })
        root.addView(column, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        setContentView(root)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        if (Prefs.dreamBg(this) == "charge") return
        main.post(refreshClock); main.post(refreshPlayer)
    }

    override fun onDreamingStopped() {
        main.removeCallbacksAndMessages(null)
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        main.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun drawClock() {
        val host = clockHost ?: return
        try {
            val w = host.layoutParams.width
            val rv = RockWidget.buildViews(applicationContext, w, kind = Widgets.CLOCK, hDp = 230)
            host.removeAllViews()
            host.addView(rv.apply(applicationContext, host))
        } catch (e: Exception) { ErrorLog.quiet(e, "PrismaDream:105") }
    }

    private var lastPlayerKey: String? = null

    private fun drawPlayer() {
        val host = playerHost ?: return
        // Sin música no se muestra (pantalla más limpia)
        val playing = Prefs.lastPlaying(this)
        host.visibility = if (playing) View.VISIBLE else View.GONE
        if (!playing) { lastPlayerKey = null; return }
        // Solo se vuelve a armar si cambió la canción o el estado (no cada 4 s)
        val key = Player.nowTrack(this)?.let { it.first + "|" + it.second } + "|" + Player.playingNow(this) + "|" + (Player.nowArt(this) != null)
        if (key == lastPlayerKey && host.childCount > 0) return
        lastPlayerKey = key
        try {
            val wDp = (host.layoutParams.width / resources.displayMetrics.density).toInt()
            val rv = Widgets.playerViews(applicationContext, wDp, 112)
            host.removeAllViews()
            host.addView(rv.apply(applicationContext, host))
        } catch (e: Exception) { ErrorLog.quiet(e, "PrismaDream:125") }
    }

    /** Pequeño desplazamiento cada minuto para no dejar marcas en la pantalla. */
    private fun nudge() {
        val c = column ?: return
        val r = java.util.Random()
        c.animate().translationX((r.nextInt(41) - 20) * resources.displayMetrics.density)
            .translationY((r.nextInt(81) - 40) * resources.displayMetrics.density).setDuration(Tokens.Motion.SLOW).start()
    }
}
