package com.hossa.redoble

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils

// Pantalla Temas (Estilo › Temas): la muestra grande del tema, su nombre, los demás a un toque y «Usar este tema».
// Se desliza sobre la muestra para pasar al siguiente. Debajo, los estilos que no tocan el fondo.

internal fun MainActivity.themesView(col: LinearLayout) {
    val inUse = Gallery.current(this)
    val looks = Gallery.looks(this)
    var sel = looks.firstOrNull { it.id == themeSel } ?: inUse ?: Gallery.ALL.first()

    val stage = FrameLayout(this)
    val screenDp = resources.displayMetrics.heightPixels / resources.displayMetrics.density
    col.addView(stage, LinearLayout.LayoutParams(-1, ui.dp((screenDp * 0.48f).coerceIn(340f, 460f))).apply { setMargins(ui.dp(16), ui.dp(4), ui.dp(16), 0) })

    val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(20), ui.dp(14), ui.dp(20), 0) }
    col.addView(info, LinearLayout.LayoutParams(-1, -2))

    val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(ui.dp(16), 0, ui.dp(16), 0) }
    val scroller = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) }
    col.addView(scroller, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })

    val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(20)) }
    col.addView(foot, LinearLayout.LayoutParams(-1, -2))

    fun show(l: Gallery.Look, animate: Boolean) {
        sel = l; themeSel = l.id
        // La muestra entra con un fundido corto; la anterior se quita al terminar
        val old = stage.getChildAt(stage.childCount - 1)
        val fresh = themeStage(l); stage.addView(fresh, FrameLayout.LayoutParams(-1, -1))
        if (animate && old != null && Ui.motionOn(this)) {
            fresh.alpha = 0f
            fresh.animate().alpha(1f).setDuration(Tokens.Motion.FAST).withEndAction { while (stage.childCount > 1) stage.removeViewAt(0) }.start()
        } else while (stage.childCount > 1) stage.removeViewAt(0)

        info.removeAllViews()
        info.addView(ui.text(l.name, ui.anton, 30f, Ui.HEAD, 0.02f).apply { isAccessibilityHeading = true })
        info.addView(ui.bodyText(l.desc, Ui.MUTED, 16f))

        for (i in 0 until strip.childCount) strip.getChildAt(i).let { v ->
            val on = looks[i].id == l.id
            v.isSelected = on
            (v as FrameLayout).getChildAt(0).foreground = ui.rect(Color.TRANSPARENT, 14f, if (on) Ui.HEAD else Ui.veil(0x2E), if (on) 2.5f else 1f)
            if (on) scroller.post { scroller.smoothScrollTo((v.left - (scroller.width - v.width) / 2).coerceAtLeast(0), 0) }
        }

        foot.removeAllViews()
        foot.addView(when {
            l.id != inUse?.id -> ui.primary("Usar este tema").apply { setOnClickListener { tick(); applyLook(l) } }
            Prefs.wallStyle(this) == "anim" && !ourWallpaper() -> ui.primary("Poner fondo animado").apply { setOnClickListener { launchLiveWallpaper() } }
            else -> ui.secondary("En uso").apply { isEnabled = false }
        }, LinearLayout.LayoutParams(-1, -2))
        // Los propios se pueden renombrar, compartir y borrar; y el estilo de ahora, guardar como uno más
        foot.addView((if (l.code != null) ui.secondary("Opciones de este tema").apply { setOnClickListener { tick(); themeOptions(l) } }
            else ui.secondary("Guardar mi estilo como tema").apply { setOnClickListener { tick(); askSaveTheme() } }),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        val snap = styleSnap
        if (snap != null && snap != Backup.shareCode(this)) foot.addView(ui.textButton("Deshacer cambios").apply {
            setOnClickListener {
                Backup.restoreStyle(this@themesView, snap); Graphics.clearIcons(); themeSel = null
                WidgetUpdates.updateAll(this@themesView); Player.updateAll(this@themesView); Stage.changed(this@themesView)
                toast("Estilo como estaba"); build()
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
        I18n.translateTree(this, foot)
    }

    looks.forEach { l ->
        strip.addView(FrameLayout(this).apply {
            isClickable = true; isFocusable = true
            contentDescription = I18n.tr(this@themesView, "Tema {}").replace("{}", I18n.tr(this@themesView, l.name)) +
                if (l.id == inUse?.id) ", " + I18n.tr(this@themesView, "En uso") else ""
            addView(ImageView(this@themesView).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType = ImageView.ScaleType.CENTER_CROP; rounded(14)
                lookThumb(this, l)
            }, FrameLayout.LayoutParams(ui.dp(48), ui.dp(48), Gravity.CENTER))
            setOnClickListener { if (l.id != sel.id) { tick(); show(l, true) } }
        }, LinearLayout.LayoutParams(ui.dp(58), ui.dp(56)))
    }
    show(sel, false)

    swipeStage(stage) { step -> val n = looks.size; show(looks[(looks.indexOfFirst { it.id == sel.id } + step + n) % n], true) }

    col.addView(plate { themePlate("tema") })
}

/** Deslizar sobre la muestra: siguiente (1) o anterior (-1), sin robarle el gesto vertical a la pantalla. Un toque corto llama a [tap]. */
internal fun MainActivity.swipeStage(stage: View, tap: (() -> Unit)? = null, step: (Int) -> Unit) {
    var x0 = 0f; var y0 = 0f
    val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
    stage.setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y }
            MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(e.x - x0) > slop && kotlin.math.abs(e.x - x0) > kotlin.math.abs(e.y - y0)) v.parent.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP -> {
                val dx = e.x - x0
                if (kotlin.math.abs(dx) > ui.dp(48)) step(if (dx < 0) 1 else -1)
                else if (kotlin.math.abs(dx) < slop && kotlin.math.abs(e.y - y0) < slop) tap?.invoke()
            }
        }
        true
    }
}

internal fun View.rounded(dp: Int) {
    clipToOutline = true
    outlineProvider = object : android.view.ViewOutlineProvider() {
        override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, dp * v.resources.displayMetrics.density) }
    }
}

/** Cuadro nítido de cada escena que ya está en el teléfono (la miniatura es muy pequeña para la muestra grande). */
internal val stageFrames = object : android.util.LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }

/** La escena en [img]: su miniatura y, si el video ya está en el teléfono, un cuadro nítido en cuanto se lee. */
internal fun MainActivity.sceneImage(img: ImageView, s: VideoScenes.Info) {
    stageFrames.get(s.id)?.let { img.setImageBitmap(it); return }
    VideoScenes.setThumb(img, s.id)
    if (VideoStore.ready(this, s)) io.execute {
        val b = try { sceneFrame(s.base) } catch (e: Throwable) { ErrorLog.quiet(e, "ThemesScreen:frame"); null }
        if (b != null) onUi { stageFrames.put(s.id, b); img.setImageBitmap(b) }
    }
}

/**
 * Muestra de un tema: su escena con hora, clima, batería y reproductor en los colores y la letra del tema.
 * Es una muestra, no el widget: la letra no crece con la del teléfono para que se vea igual con la letra grande.
 */
internal fun MainActivity.themeStage(l: Gallery.Look): View = FrameLayout(this).apply {
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    tag = "muestra"; rounded(28); background = ui.rect(Color.BLACK, 28f)
    val a = this@themeStage
    val t = Themes.ALL[l.theme.coerceIn(0, Themes.ALL.size - 1)]
    val acc = if (t.usesUserAccent || l.own) Prefs.ACCENTS[l.accent.coerceIn(0, Prefs.ACCENTS.size - 1)] else t.accentFixed()
    val font = TextArt.spec(t.family)

    val img = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    addView(img, FrameLayout.LayoutParams(-1, -1))
    if (l.pic != null) lookThumb(img, l) else sceneImage(img, VideoScenes.find(l.scene))
    addView(View(a).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.argb(0x59, 5, 7, 12), Color.argb(0x1A, 5, 7, 12), Color.argb(0x73, 5, 7, 12)))
    }, FrameLayout.LayoutParams(-1, -1))

    fun txt(s: String, face: android.graphics.Typeface, size: Float, color: Int) = TextView(a).apply {
        text = I18n.tr(a, s); typeface = face; setTextSize(TypedValue.COMPLEX_UNIT_SP, size / resources.configuration.fontScale); setTextColor(color)
        maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; includeFontPadding = false
    }
    fun card() = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        background = if (t.id == Themes.LIQUIDO) androidx.core.content.ContextCompat.getDrawable(a, R.drawable.bg_liquid_card)
            else ui.rect(ColorUtils.setAlphaComponent(sampleBg(t), 0xC4), 22f, if (t.light) Color.argb(0x40, 0, 0, 0) else Color.argb(0x3D, 255, 255, 255), 1f)
        setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(12))
    }
    val body = a.font(font.body); val med = a.font(font.med)

    val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(ui.dp(20), 0, ui.dp(20), 0) }
    box.addView(card().apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(txt(java.text.SimpleDateFormat(I18n.dateFormat(a, "EEEE, d 'de' MMMM"), I18n.locale(a)).format(Now.date()).replaceFirstChar { it.uppercase() }, med, 15f, acc))
        addView(txt(Kit.hm(a), a.font(font.time), 62f, t.head).apply { setPadding(0, ui.dp(4), 0, 0); includeFontPadding = true })
    }, LinearLayout.LayoutParams(-1, ui.dp(120)))

    // Con el clima y la batería de verdad; sin clima reciente, unos de ejemplo
    val fresh = Prefs.weatherFresh(a) && Prefs.weatherCode(a) >= 0
    val code = if (fresh) Prefs.weatherCode(a) else 2
    val level = BatteryMonitor.level(a).takeIf { it >= 0 } ?: 72
    box.addView(LinearLayout(a).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(card().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(a).apply { setImageBitmap(TextArt.icon(code, ui.dp(26), t.head, acc)) }, LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)))
            addView(txt("${if (fresh) Prefs.weatherTemp(a) else 22}°", a.font(font.time), 30f, t.head).apply { includeFontPadding = true })
        }, LinearLayout.LayoutParams(0, ui.dp(92), 1f))
        addView(card().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(txt("Batería", med, 14f, t.dim))
            addView(txt("$level %", med, 24f, t.head).apply { setPadding(0, ui.dp(4), 0, ui.dp(8)) })
            addView(FrameLayout(a).apply {
                background = ui.rect(ColorUtils.setAlphaComponent(t.head, 0x33), 3f)
                addView(LinearLayout(a).apply {
                    addView(View(a).apply { background = ui.rect(acc, 3f) }, LinearLayout.LayoutParams(0, -1, level.toFloat()))
                    addView(View(a), LinearLayout.LayoutParams(0, -1, 100f - level))
                }, FrameLayout.LayoutParams(-1, -1))
            }, LinearLayout.LayoutParams(-1, ui.dp(6)))
        }, LinearLayout.LayoutParams(0, ui.dp(92), 1f).apply { marginStart = ui.dp(10) })
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })

    // El reproductor, solo en los temas que lo traen
    if (l.preset != "minimal") box.addView(card().apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(ui.dp(12), 0, ui.dp(16), 0)
        addView(FrameLayout(a).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(acc, ColorUtils.blendARGB(acc, Color.BLACK, 0.6f))).apply { cornerRadius = ui.dp(12).toFloat() }
            addView(ImageView(a).apply { setImageResource(R.drawable.ic_music); imageTintList = ColorStateList.valueOf(Kit.onAccent(acc)) },
                FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER))
        }, LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)))
        addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            addView(txt("Tu canción", med, 16f, t.head)); addView(txt("Tu artista", body, 14f, t.dim).apply { setPadding(0, ui.dp(4), 0, 0) })
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(12) })
    }, LinearLayout.LayoutParams(-1, ui.dp(66)).apply { topMargin = ui.dp(10) })
    addView(box, FrameLayout.LayoutParams(-1, -1))
}

/** Color de la tarjeta de muestra. El de Neón salía verde oliva: va su negro de siempre. */
internal fun sampleBg(t: Theme): Int = if (t.family == "neon") t.bg else Themes.defaultBg(t)

private fun MainActivity.font(id: Int) = ui.font(id)

/** Un cuadro del video de la escena, a un ancho cómodo para la muestra. */
internal fun MainActivity.sceneFrame(base: String): Bitmap? {
    val uri = VideoStore.uri(this, base) ?: return null
    val r = android.media.MediaMetadataRetriever()
    try {
        r.setDataSource(this, uri)
        val b = r.getFrameAtTime(1_000_000L) ?: return null
        val k = 900f / b.width
        return if (k < 1f) Bitmap.createScaledBitmap(b, 900, (b.height * k).toInt(), true) else b
    } finally { try { r.release() } catch (e: Exception) { ErrorLog.quiet(e, "ThemesScreen:release") } }
}
