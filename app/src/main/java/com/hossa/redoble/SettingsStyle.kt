package com.hossa.redoble

import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts

// Ajustes · Estilo: tema, fondos (de pantalla y del widget), foto y acento.
// Son extensiones de MainActivity para no tener un solo archivo de 1200 líneas.

internal fun MainActivity.smallPhoto(): Bitmap? {
    val p = photo ?: return null
    photoSmall?.let { return it }
    val s = 900f / maxOf(p.width, p.height)
    val sm = if (s < 1f) Bitmap.createScaledBitmap(p, (p.width * s).toInt(), (p.height * s).toInt(), true) else p
    photoSmall = sm
    return sm
}

internal fun MainActivity.renderPreview(iv: ImageView) {
    val sm = smallPhoto() ?: return
    val (w, h) = screenSize()
    val k = 360f / w
    iv.setImageBitmap(
        Graphics.makeWallpaper(sm, (w * k).toInt(), (h * k).toInt(), Prefs.dim(this),
            Prefs.wpMode(this), Prefs.wpPos(this), Prefs.wpZoom(this))
    )
}

internal fun MainActivity.thumb(res: Int): Bitmap? = thumbs[res] ?: try {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(resources, res, o)
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 360) s *= 2
    BitmapFactory.decodeResource(resources, res, BitmapFactory.Options().apply { inSampleSize = s })
        ?.also { thumbs[res] = it }
} catch (e: Exception) { null }

internal fun MainActivity.useSuggested(res: Int, name: String) {
    io.execute {
        val bmp = try { BitmapFactory.decodeResource(resources, res, BitmapFactory.Options().apply { inScaled = false }) } catch (e: Throwable) { null }
        if (bmp != null) {
            try { photoFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) } } catch (e: Exception) { ErrorLog.quiet(e, "SettingsStyle:62") }
            getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE).edit().putString("photoName", name).apply()
        }
        onUi {
            if (bmp == null) toast("No pudimos abrir ese fondo") else {
                photo = bmp; photoSmall = null
                Prefs.setWpPos(this, 50); Prefs.setWpZoom(this, 0)
                build()
            }
        }
    }
}

internal fun MainActivity.suggestedRow(): View {
    val current = if (photo != null) getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE).getString("photoName", "") else ""
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    suggested.forEachIndexed { i, (res, name) ->
        val on = name == current
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setOnClickListener { if (!on) useSuggested(res, name) }
        }
        val img = ImageView(this).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO;
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageBitmap(thumb(res))
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, ui.dp(12).toFloat())
                }
            }
            foreground = ui.rect(Color.TRANSPARENT, 12f, if (on) ui.accent else Ui.headA(0x33), if (on) 2.5f else 1f)
        }
        tile.addView(img, LinearLayout.LayoutParams(ui.dp(76), ui.dp(120)))
        tile.addView(ui.text(name, ui.cond, 13f, if (on) Ui.HEAD else Ui.MUTED).apply {
            gravity = Gravity.CENTER; maxLines = 1
        }, LinearLayout.LayoutParams(ui.dp(84), -2).apply { topMargin = ui.dp(6) })
        row.addView(tile, LinearLayout.LayoutParams(-2, -2).apply { if (i > 0) marginStart = ui.dp(8) })
    }
    return HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }
}

/**
 * Fondo de pantalla, todo en un solo lugar: el del tema, un color desvanecido,
 * un color fijo o una foto. Los ajustes finos de la foto van plegados.
 */
internal fun MainActivity.wallpaperPlate(): View {
    val card = ui.plateCard()
    val th = Themes.saved(this)
    card.addView(ui.sectionTitle("Fondo de pantalla"))
    val ws = Prefs.wallStyle(this)
    // Profundidad es un tipo más de fondo (PE-5)
    card.addView(ui.segmented(listOf("orig" to "Del tema", "fade" to "Degradado", "solid" to "Color", "photo" to "Foto", "anim" to "Animado", "depth" to "Profundidad"),
        if (fondoDepth) "depth" else ws) {
        if (it == "depth") fondoDepth = true
        else { fondoDepth = false; Prefs.setWallStyle(this, it); RockWidget.updateAll(this) }
        refreshCard(card)
    })
    if (fondoDepth) {
        card.addView(depthPlate().apply { background = null; setPadding(0, ui.dp(6), 0, 0) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        return card
    }

    if (ws == "fade" || ws == "solid") {
        card.addView(colorSwatches(Prefs.wallColor(this)) { Prefs.setWallColor(this, it); RockWidget.updateAll(this); refreshCard(card) })
    }
    if (ws == "anim") {
        animSection(card)
    } else if (ws != "photo") {
        // Mismo nombre de acción en todos los fondos: "Ver y aplicar" lleva a la pantalla completa, donde se aplica
        val apply = ui.primary("Ver y aplicar")
        apply.setOnClickListener { openFullPreview() }
        card.addView(apply, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(14) })
    } else {
        photoSection(card)
    }
    // Los fondos fijos preguntan dónde ponerlos; el animado lo confirma Android
    if (ws != "anim") card.addView(ui.note("Al aplicar eliges inicio, bloqueo o ambas."),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return card
}

/** Fondo animado: grilla de miniaturas de cada escena y botón para ponerlo. */
internal fun MainActivity.animSection(card: LinearLayout) {
    val info = VideoScenes.find(Prefs.liveScene(this))
    // Ancho real de la ventana (sirve también en pantalla dividida)
    val sw = resources.displayMetrics.widthPixels
    // Ancho útil de la tarjeta: pantalla menos márgenes (16) y relleno (18) a cada lado
    val gap = ui.dp(8)
    val tileW = (sw - ui.dp(16 + 18) * 2 - gap * 2) / 3
    val tileH = (tileW * 1.45f).toInt()
    // Catálogo: filtro por categoría o favoritas (se recuerda)
    val filter = Prefs.sceneFilter(this)
    val favs = Prefs.favScenes(this)
    val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    (listOf("" to "Todas", "fav" to "★ Favoritas") + VideoScenes.CATEGORIES).forEach { (k, name) ->
        val label = I18n.tr(this, name)
        chips.addView((if (k == filter) ui.primary(label) else ui.secondary(label)).apply {
            contentDescription = label + if (k == filter) ", " + I18n.tr(this@animSection, "elegido") else ""
            setOnClickListener { Prefs.setSceneFilter(this@animSection, k); refreshCard(card) }
        }, LinearLayout.LayoutParams(-2, ui.dp(40)).apply { marginEnd = ui.dp(8) })
    }
    card.addView(android.widget.HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false; clipToPadding = false
        setPadding(ui.dp(18), 0, ui.dp(18), 0); addView(chips)
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10); marginStart = -ui.dp(18); marginEnd = -ui.dp(18) })
    val shown = when (filter) {
        "" -> VideoScenes.ALL
        "fav" -> VideoScenes.ALL.filter { it.id in favs }
        else -> VideoScenes.ALL.filter { VideoScenes.category(it.id) == filter }
    }
    if (shown.isEmpty()) card.addView(ui.note("Todavía no tienes favoritas. Mantén presionada una escena para marcarla con ★."),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    shown.chunked(3).forEach { trio ->
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false }
        trio.forEachIndexed { i, s -> row.addView(sceneTile(s, s.id == info.id, tileW, tileH, s.id in favs) { refreshCard(card) },
            LinearLayout.LayoutParams(tileW, -2).apply { if (i > 0) marginStart = gap }) }
        grid.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    }
    card.addView(grid, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    // Descargar de una vez los fondos que no vienen dentro de la app (para tenerlos sin internet)
    val missing = VideoStore.missing(this)
    if (missing.isNotEmpty()) {
        val mb = Math.round(missing.sumOf { VideoStore.sizeMb(it) }).toInt().coerceAtLeast(1)
        val row = ui.actionRow("Descargar todos los fondos", R.drawable.ic_video,
            I18n.tr(this, "{} por bajar · {} MB · para usarlos sin internet").replaceFirst("{}", missing.size.toString()).replaceFirst("{}", mb.toString()))
        // Progreso y error dentro de la tarjeta (RP-2), no en un aviso que desaparece
        fun download() {
            var left = missing.size; var fails = 0
            busy["fondos"] = I18n.tr(this, "Descargando {} fondos…").replace("{}", missing.size.toString()); failed.remove("fondos"); refreshCard(card)
            missing.forEach { s -> VideoStore.fetch(this, s, done = { ok -> onUi {
                left--; if (!ok) fails++
                busy["fondos"] = I18n.tr(this, "Descargando {} fondos…").replace("{}", left.toString())
                if (left == 0) {
                    busy.remove("fondos")
                    if (fails == 0) toast("Fondos descargados") else failed["fondos"] = I18n.tr(this, "{} no se pudieron bajar: revisa tu internet.").replace("{}", fails.toString())
                    refreshCard(card)
                }
            } }) }
        }
        row.isEnabled = busy["fondos"] == null
        row.setOnClickListener { download() }
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
        busyRow("fondos") { download() }?.let { card.addView(it) }
    }
    // Videos bajados: cuánto ocupan y borrarlos (se vuelven a bajar al elegirlos)
    val mbDown = VideoStore.downloadedMb(this)
    if (mbDown >= 0.5) {
        val mbTxt = Math.round(mbDown).toInt().coerceAtLeast(1).toString()
        card.addView(ui.actionRow("Videos descargados", R.drawable.ic_video,
            I18n.tr(this, "Ocupan {} MB · toca para liberar espacio").replace("{}", mbTxt)).apply {
            setOnClickListener {
                ui.sheet("Liberar espacio", "Se borran los videos descargados, salvo el que usas ahora. Si eliges otro, se vuelve a bajar.",
                    actions = listOf("Borrar videos" to {
                        val keep = listOf(VideoScenes.find(Prefs.liveScene(this@animSection)), VideoScenes.find(Prefs.stageScene(this@animSection)))
                        VideoStore.clearDownloads(this@animSection, keep)
                        toast("Videos borrados"); refreshCard(card)
                    }))
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    }
    // Mi video: un clip propio como fondo animado (va con los demás fondos)
    busyRow("video")?.let { card.addView(it) }
    val hasOwn = java.io.File(filesDir, "video_propio.mp4").exists()
    card.addView(ui.actionRow(if (hasOwn) "Cambiar mi video" else "Usar un video mío", R.drawable.ic_video,
        if (hasOwn && info.id == "propio") "En uso" else "Hasta 80 MB · los cortos van mejor").apply {
        setOnClickListener { pickVideo.launch(androidx.activity.result.PickVisualMediaRequest(
            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.VideoOnly)) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    card.addView(ui.note("Toca uno para verlo en grande y aplicarlo.",
        "Al tocar uno lo ves a pantalla completa, donde puedes deslizar para ver los demás y aplicarlo. " +
        "Mantén presionada una escena para marcarla como favorita (★). " +
        "Los que tienen ↓ se descargan la primera vez (1 a 3 MB) y quedan guardados. " +
        "Se mueve solo con la pantalla encendida y en el inicio; al abrir una app o bloquear el teléfono se pausa para no gastar batería."),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
}

/** Miniatura de una escena: imagen, nombre debajo y borde del acento si es la elegida. */
internal fun MainActivity.sceneTile(s: VideoScenes.Info, on: Boolean, w: Int, h: Int, fav: Boolean = false, changed: () -> Unit = {}): View {
    val img = android.widget.ImageView(this).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO;
        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        VideoScenes.thumb(s.id)?.let { setImageResource(it) }
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) { outline.setRoundRect(0, 0, view.width, view.height, ui.dp(12).toFloat()) }
        }
    }
    val frame = FrameLayout(this).apply {
        addView(img, FrameLayout.LayoutParams(-1, -1))
        foreground = ui.rect(Color.TRANSPARENT, 12f, if (on) ui.accent else Ui.headA(0x24), if (on) 2.5f else 1f)
        if (!on && !VideoStore.ready(this@sceneTile, s)) addView(ui.text("↓", ui.condSemi, 13f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = ui.oval(Color.argb(0xB3, 0, 0, 0))
        }, FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.TOP or Gravity.END).apply { topMargin = ui.dp(6); marginEnd = ui.dp(6) })
        if (fav) addView(ui.text("★", ui.condSemi, 13f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = ui.oval(Color.argb(0xB3, 0, 0, 0))
        }, FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.TOP or Gravity.START).apply { topMargin = ui.dp(6); marginStart = ui.dp(6) })
        if (on) addView(ui.text("✓", ui.condSemi, 13f, ui.onAccent).apply {
            gravity = Gravity.CENTER
            background = ui.oval(ui.accent)
        }, FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.TOP or Gravity.END).apply { topMargin = ui.dp(6); marginEnd = ui.dp(6) })
    }
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(frame, LinearLayout.LayoutParams(w, h))
        addView(ui.text(s.name, if (on) ui.condSemi else ui.cond, 13f, if (on) Ui.HEAD else Ui.MUTED).apply {
            gravity = Gravity.CENTER
            ui.fitText(this, 13)
            setPadding(0, ui.dp(4), 0, 0)
        }, LinearLayout.LayoutParams(-1, ui.dp(26)))
        isClickable = true
        foreground = ui.rowBg()
        contentDescription = "${s.name}: ${s.desc}" + (if (on) ", elegido" else "") + (if (fav) ", " + I18n.tr(this@sceneTile, "favorita") else "") +
            (if (!VideoStore.ready(this@sceneTile, s)) ", " + I18n.tr(this@sceneTile, "se descarga al elegirlo") else "")
        // Tocar: verla a pantalla completa (ahí se aplica)
        setOnClickListener { openFullPreview(VideoScenes.ALL.indexOf(s)) }
        // Mantener presionado: favorita sí o no
        setOnLongClickListener {
            val nowFav = Prefs.toggleFavScene(this@sceneTile, s.id)
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            toast(if (nowFav) "Agregada a favoritas" else "Quitada de favoritas"); changed(); true
        }
    }
}

/** Fotos sugeridas o del celular, con vista previa; posición, zoom y oscurecer plegados. */
internal fun MainActivity.photoSection(card: LinearLayout) {
    card.addView(ui.label("Sugeridos"),
        LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(16); bottomMargin = ui.dp(8) })
    card.addView(suggestedRow(), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(16) })

    val (sw, sh) = screenSize()
    val pvW = ui.dp(150)
    val pvH = (pvW * sh.toFloat() / sw).toInt()
    val preview = FrameLayout(this).apply {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, ui.dp(16).toFloat())
            }
        }
    }
    val iv = ImageView(this).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO; scaleType = ImageView.ScaleType.FIT_XY }
    val hasPhoto = photo != null
    if (hasPhoto) {
        preview.background = ui.rect(Color.BLACK, 16f)
        preview.addView(iv, FrameLayout.LayoutParams(-1, -1))
        preview.foreground = ui.rect(Color.TRANSPARENT, 16f, Ui.headA(0x33), 1f)
        renderPreview(iv)
    } else {
        preview.background = GradientDrawable().apply {
            setColor(Ui.WELL); cornerRadius = ui.dp(16).toFloat()
            setStroke(ui.dp(1.5f), Ui.headA(0x47), ui.dp(6).toFloat(), ui.dp(4).toFloat())
        }
        preview.addView(ui.text("Elige un sugerido\no una foto tuya", ui.cond, 16f, Ui.MUTED).apply { gravity = Gravity.CENTER },
            FrameLayout.LayoutParams(-1, -1))
    }
    card.addView(preview, LinearLayout.LayoutParams(pvW, pvH).apply { gravity = Gravity.CENTER_HORIZONTAL })
    if (hasPhoto) {
        val name = getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE).getString("photoName", "Tu foto") ?: "Tu foto"
        card.addView(ui.ellipsize(ui.text(name, ui.cond, 14f, Ui.MUTED)).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })

        // Ajustes finos, plegados
        val more = ui.expander("Ajustar foto", photoOpen) { photoOpen = !photoOpen; refreshCard(card) }
        card.addView(more, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        if (photoOpen) {
            val mode = Prefs.wpMode(this)
            card.addView(ui.segmented(listOf(1 to "Foto completa", 0 to "Llenar pantalla"), mode) { m ->
                Prefs.setWpMode(this, m); Prefs.setWpPos(this, 50); Prefs.setWpZoom(this, 0); refreshCard(card)
            })
            card.addView(ui.note(
                if (mode == 1) "Se ve la foto entera." else "La foto cubre la pantalla.",
                if (mode == 1) "Se ve la foto entera; los bordes se funden con el negro."
                else "La foto cubre toda la pantalla; con Posición eliges qué parte se ve."
            ), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
            card.addView(sliderRow("Posición", Prefs.wpPos(this), 100, "%") { v, _ ->
                Prefs.setWpPos(this, v); renderPreview(iv)
            })
            card.addView(sliderRow("Zoom", Prefs.wpZoom(this), 100, "%") { v, _ ->
                Prefs.setWpZoom(this, v); renderPreview(iv)
            })
            card.addView(sliderRow("Oscurecer", Prefs.dim(this), 85, "%", showScale = true) { v, _ ->
                Prefs.setDim(this, v); renderPreview(iv)
            })
        }
    }

    val pick = ui.secondary("Elegir una foto").apply {
        setOnClickListener { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
    val apply = ui.primary("Ver y aplicar")
    apply.setOnClickListener { openFullPreview() }
    card.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(pick, LinearLayout.LayoutParams(0, ui.dp(48), 1f))
        addView(apply, LinearLayout.LayoutParams(0, ui.dp(48), 1f).apply { marginStart = ui.dp(10) })
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(16) })
}

/** Fila con etiqueta, valor y fader. onChange(valor, soltó) */
internal fun MainActivity.sliderRow(label: String, value: Int, max: Int, unit: String, showScale: Boolean = false,
                      onChange: (Int, Boolean) -> Unit): View {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) }
    }
    val valueTv = ui.text("$value $unit", ui.condMedium, 18f, Ui.HEAD)
    box.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(ui.text(label, ui.cond, 16f, Ui.HEAD), LinearLayout.LayoutParams(0, -2, 1f))
        addView(valueTv)
    })
    val sb = fader(max)
    sb.progress = value
    // TalkBack: el deslizador dice qué ajusta y cuánto vale
    val said = I18n.tr(this, label)
    sb.contentDescription = said
    fun state(v: Int) { if (android.os.Build.VERSION.SDK_INT >= 30) sb.stateDescription = "$v $unit".trim() }
    state(value)
    var last = 0L
    sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar, v: Int, fromUser: Boolean) {
            valueTv.text = "$v $unit"
            state(v)
            val now = System.currentTimeMillis()
            if (fromUser && now - last > 60) { last = now; onChange(v, false) }
        }
        override fun onStartTrackingTouch(s: SeekBar) {}
        override fun onStopTrackingTouch(s: SeekBar) = onChange(s.progress, true)
    })
    box.addView(sb, LinearLayout.LayoutParams(-1, ui.dp(48)))
    if (showScale) box.addView(LinearLayout(this).apply {
        setPadding(ui.dp(9), 0, ui.dp(9), 0)
        addView(ui.text("0", ui.cond, 12f, Ui.DIM), LinearLayout.LayoutParams(0, -2, 1f))
        addView(ui.text("$max", ui.cond, 12f, Ui.DIM))
    })
    return box
}

internal fun MainActivity.fader(maxValue: Int = 85): SeekBar {
    val track = ui.rect(Ui.WELL, 3f, Ui.veil(0x0F), 1f)
    val fill = ClipDrawable(ui.rect(ui.accent, 3f), Gravity.START, ClipDrawable.HORIZONTAL)
    val progress = LayerDrawable(arrayOf(track, fill)).apply {
        setId(0, android.R.id.background)
        setId(1, android.R.id.progress)
    }

    val w = ui.dp(22); val h = ui.dp(34)
    val shadow = GradientDrawable().apply {
        setColor(Color.parseColor("#CC000000")); cornerRadius = ui.dp(5).toFloat(); setSize(w, h)
    }
    val cap = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(Color.parseColor("#3A352F"), Color.parseColor("#F3EFE7"), Color.parseColor("#3A352F"))
    ).apply {
        cornerRadius = ui.dp(5).toFloat(); setStroke(ui.dp(1), Color.parseColor("#80000000")); setSize(w, h)
    }
    val line = GradientDrawable().apply { setColor(ui.accent); setSize(ui.dp(2), ui.dp(14)) }
    val thumb = LayerDrawable(arrayOf(shadow, cap, line)).apply {
        setLayerInset(0, ui.dp(1), ui.dp(3), ui.dp(1), 0)
        setLayerInset(1, 0, 0, 0, ui.dp(3))
        setLayerInset(2, (w - ui.dp(2)) / 2, (h - ui.dp(14)) / 2, (w - ui.dp(2)) / 2, (h - ui.dp(14)) / 2 + ui.dp(3))
    }

    return SeekBar(this).apply {
        max = maxValue
        progressDrawable = progress
        this.thumb = thumb
        splitTrack = false
        thumbOffset = ui.dp(11)
        setPadding(ui.dp(11), 0, ui.dp(11), 0)
        if (Build.VERSION.SDK_INT >= 29) { minHeight = ui.dp(6); maxHeight = ui.dp(6) }
        background = null
    }
}

internal fun MainActivity.accentPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Acento"))
    // Estilos con color propio (Glaciar, Ámbar, Esmeralda, Neón, Lujo): se puede usar el tuyo (PE-4)
    val th = Themes.saved(this)
    if (!th.usesUserAccent) {
        card.addView(switchRow(I18n.tr(this, "Usar mi color en {}").replace("{}", th.name), Prefs.ownAccent(this, th.id)) { on ->
            Prefs.setOwnAccent(this, th.id, on); RockWidget.updateAll(this); build()
        })
        card.addView(ui.note(if (Prefs.ownAccent(this, th.id)) "Este estilo usa el color que elijas abajo." else "Este estilo trae su propio color. Enciende el interruptor para cambiarlo."),
            LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(10) })
    }
    // Todos los colores a la vista en dos filas parejas (6 + 5), sin deslizar (PE-9)
    val sel = Prefs.accentIndex(this).coerceIn(0, Prefs.ACCENTS.size - 1)
    val perRow = (Prefs.ACCENTS.size + 1) / 2
    Prefs.ACCENTS.indices.chunked(perRow).forEach { rowIdx ->
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_HORIZONTAL; weightSum = perRow.toFloat() }
        rowIdx.forEach { i -> row.addView(knob(i, i == sel), LinearLayout.LayoutParams(0, -2, 1f)) }
        card.addView(row, LinearLayout.LayoutParams(-1, -2))
    }
    if (!th.usesUserAccent && !Prefs.ownAccent(this, th.id)) card.alpha = 1f
    card.addView(switchRow("Color de tu fondo", Prefs.bgAccent(this) != 0) { on ->
        if (!on) { Prefs.setBgAccent(this, 0); RockWidget.updateAll(this); build(); return@switchRow }
        io.execute {
            val bmp = try { stillWallpaper(160, 320) } catch (e: Throwable) { null }
            val c = bmp?.let { b ->
                val p = androidx.palette.graphics.Palette.from(b).generate()
                (p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.dominantSwatch)?.rgb
            } ?: 0
            onUi {
                if (c == 0) toast("No pude sacar un color de tu fondo")
                else { Prefs.setBgAccent(this, c or 0xFF000000.toInt()); Prefs.setSystemAccent(this, false); RockWidget.updateAll(this) }
                build()
            }
        }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(ui.note("Toma el color más vivo de tu fondo (escena, foto o video)."))
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        card.addView(switchRow("Color del sistema (Material You)", Prefs.systemAccent(this)) { on ->
            if (on) Prefs.setBgAccent(this, 0)
            Prefs.setSystemAccent(this, on); RockWidget.updateAll(this); build()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
        card.addView(ui.note("Usa el color que Android saca de tu fondo de pantalla."))
    }
    return card
}

internal fun MainActivity.knob(i: Int, selected: Boolean): View {
    val color = Prefs.ACCENTS[i]
    val outer = FrameLayout(this)
    if (selected) {
        outer.addView(View(this).apply {
            background = ui.oval(Color.TRANSPARENT, (color and 0x00FFFFFF) or 0x1F000000, 5f)
        }, FrameLayout.LayoutParams(ui.dp(62), ui.dp(62), Gravity.CENTER))
        outer.addView(View(this).apply {
            background = ui.oval(Color.TRANSPARENT, color, 1.5f)
        }, FrameLayout.LayoutParams(ui.dp(56), ui.dp(56), Gravity.CENTER))
    }
    val cap = FrameLayout(this).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = ui.dp(34).toFloat()
            setGradientCenter(0.5f, 0.35f)
            colors = intArrayOf(Color.parseColor("#3A342E"), Color.parseColor("#141110"))
            setStroke(ui.dp(1), Color.argb(0x1A, 255, 255, 255))
        }
        elevation = ui.dp(4).toFloat()
        outlineProvider = ViewOutlineProvider.BACKGROUND
        val gem = FrameLayout(this@knob).apply {
            background = ui.oval(color)
            addView(View(this@knob).apply {
                background = ui.oval(Color.argb(0x4D, 255, 255, 255)); alpha = 0.5f
            }, FrameLayout.LayoutParams(ui.dp(20), ui.dp(10), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = ui.dp(3)
            })
        }
        addView(gem, FrameLayout.LayoutParams(ui.dp(30), ui.dp(30), Gravity.CENTER))
    }
    outer.addView(cap, FrameLayout.LayoutParams(ui.dp(48), ui.dp(48), Gravity.CENTER))

    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(outer, LinearLayout.LayoutParams(ui.dp(64), ui.dp(64)))
        addView(ui.text(Prefs.NAMES[i], if (selected) ui.condSemi else ui.cond, 14f, if (selected) Ui.HEAD else Ui.MUTED).apply {
            gravity = Gravity.CENTER
            ui.fitText(this, 14, 12)
            setPadding(ui.dp(2), ui.dp(4), ui.dp(2), 0)
        }, LinearLayout.LayoutParams(-1, ui.dp(26)))
        isClickable = true
        contentDescription = "Color ${Prefs.NAMES[i]}" + if (selected) ", elegido" else ""
        setOnClickListener {
            animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).withEndAction {
                scaleX = 1f; scaleY = 1f
                Prefs.setAccentIndex(this@knob, i)
                Themes.saved(this@knob).let { t -> if (!t.usesUserAccent) Prefs.setOwnAccent(this@knob, t.id, true) }
                RockWidget.updateAll(this@knob)
                build()
            }.start()
        }
    }
}

internal fun MainActivity.themePlate(part: String = "all"): View {
    val card = ui.plateCard()
    val cur = Themes.saved(this)
    if (part == "letra") return fontSection(card, true)
    card.addView(ui.sectionTitle("Estilo", cur.name))
    val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    Themes.ALL.forEach { t ->
        strip.addView(themeTile(t, t.id == cur.id) {
            Prefs.setTheme(this, t.id)
            RockWidget.updateAll(this)
            build()
        })
    }
    card.addView(HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(strip)
        val idx = Themes.ALL.indexOfFirst { it.id == cur.id }
        post { strip.getChildAt(idx)?.let { c -> scrollTo((c.left - (width - c.width) / 2).coerceAtLeast(0), 0) } }
    })
    if (part == "tema") {
        card.addView(ui.note(I18n.tr(this, "{} estilos, cada uno con sus colores y letras. Debajo de la vista previa ves el resultado.").replace("{}", Themes.ALL.size.toString())),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
        return card
    }
    return fontSection(card, false)
}

/** Letra del widget, con muestra en la hora y aviso antes de encender la hora dibujada (PE-6). */
internal fun MainActivity.fontSection(card: LinearLayout, own: Boolean): View {
    if (own) card.addView(ui.sectionTitle("Letra"))
    // Una sola decisión de letra: del sistema, la del tema o una del Taller (antes eran tres ajustes que se pisaban)
    val fonts = Prefs.themeFonts(this)
    val liveOn = Prefs.liveUpdates(this)
    if (!own) card.addView(ui.text("Letra del widget", ui.cond, 17f, Ui.HEAD), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(16); bottomMargin = ui.dp(6) })
    var chosen: View? = null
    val curFont = if (!fonts) "sistema" else Prefs.workshopFont(this)
    // Muestra de la letra elegida en una hora de ejemplo
    val sampleId = TextArt.WORKSHOP_FONTS.firstOrNull { it.first == curFont }?.second?.takeIf { it != 0 }
        ?: if (curFont == "tema") TextArt.spec(Themes.saved(this).family).time else 0
    card.addView(ui.text(java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(this)) "H:mm" else "h:mm", java.util.Locale.US)
        .format(java.util.Date()) + "  " + java.text.SimpleDateFormat("EEE d", I18n.locale(this)).format(java.util.Date()),
        if (sampleId != 0) ui.font(sampleId) else android.graphics.Typeface.DEFAULT, 40f, Ui.HEAD).apply {
        gravity = Gravity.CENTER; background = ui.rect(Ui.WELL, 12f); setPadding(0, ui.dp(10), 0, ui.dp(10))
        contentDescription = I18n.tr(this@fontSection, "Muestra de la letra")
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(10) })
    card.addView(HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        post { chosen?.let { c -> smoothScrollTo((c.left - ui.dp(16)).coerceAtLeast(0), 0) } }
        addView(LinearLayout(this@fontSection).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, ui.dp(24), 0)
            (listOf("sistema" to 0) + TextArt.WORKSHOP_FONTS).forEach { (name, id) ->
                addView(ui.option(when (name) { "sistema" -> "Del sistema"; "tema" -> "Del tema"; else -> name }, name == curFont).apply {
                    if (id != 0) typeface = ui.font(id)
                    if (name == curFont) chosen = this
                    setOnClickListener {
                        if (name == "sistema") { Prefs.setThemeFonts(this@fontSection, false); Prefs.setThemeClock(this@fontSection, false) }
                        else { Prefs.setThemeFonts(this@fontSection, true); Prefs.setWorkshopFont(this@fontSection, name) }
                        RockWidget.updateAll(this@fontSection); refreshCard(card)
                    }
                }, LinearLayout.LayoutParams(-2, ui.dp(48)).apply { marginEnd = ui.dp(8) })
            }
        })
    })
    card.addView(ui.note(when (curFont) {
        "sistema" -> "Todo con la letra de tu teléfono."
        "tema" -> "Clima, batería, música y apps con la letra de cada tema."
        else -> I18n.tr(this, "Clima, batería, música y apps con {}.").replace("{}", curFont)
    }))
    if (fonts) {
        card.addView(switchRow("La hora y la fecha también", Prefs.themeClock(this) && liveOn) { on ->
            fun go() {
                Prefs.setThemeClock(this, on)
                if (on && !liveOn) { Prefs.setLiveUpdates(this, true); askNotifications(); LiveService.start(this) }
                RockWidget.updateAll(this); build()
                if (on) showKeepAliveSteps()
            }
            // Antes de encender: qué implica (notificación fija y permisos de Xiaomi)
            if (on && !liveOn) ui.sheet("Hora con esta letra",
                "Para dibujar la hora cada minuto, Prisma enciende la actualización en vivo, que muestra una notificación fija. " +
                "En Xiaomi conviene además dar Inicio automático.", actions = listOf("Encender" to { go() }), dismissLabel = "Cancelar")
            else go()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
        card.addView(ui.note(if (Prefs.themeClock(this) && liveOn) "Se dibuja cada minuto."
            else if (curFont != "tema") "Apagado: la hora no usa esta letra. Enciéndelo para que todo combine."
            else "Apagado: la hora usa la letra del sistema.",
            "Prisma Widgets dibuja la hora, el día y la fecha cada minuto con esta letra (enciende la actualización en vivo). " +
            "Si la actualización en vivo se detiene, el widget vuelve solo al reloj del sistema, que nunca se atrasa."))
    }
    return card
}

/**
 * HyperOS/MIUI cierra las apps en segundo plano. Para que la hora con la letra
 * del tema no se congele hay que darle Inicio automático y batería sin restricciones.
 */
internal fun MainActivity.showKeepAliveSteps() {
    val msg = "Para que HyperOS no cierre Prisma Widgets y la hora no se congele:\n\n" +
        "1. Activa Inicio automático.\n" +
        "2. En Batería (Ahorro de batería) elige Sin restricciones.\n" +
        "3. En Recientes, baja la tarjeta de Prisma Widgets para bloquearla (candado).\n\n" +
        "Si HyperOS la cierra igual, el widget usa el reloj del sistema hasta que vuelvas a abrir la app."
    ui.sheet("Mantener la hora al día", msg, actions = listOf(
        "Inicio automático" to { openAutostart() },
        "Batería" to { openAppInfo() }), dismissLabel = "Ahora no")
}

internal fun MainActivity.openAppInfo() {
    try {
        startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", packageName, null)))
    } catch (e: Exception) { ErrorLog.quiet(e, "SettingsStyle:607") }
}

/** Pantalla de Inicio automático de Xiaomi; en otros teléfonos, la información de la app. */
internal fun MainActivity.openAutostart() {
    try {
        startActivity(Intent().setComponent(android.content.ComponentName(
            "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
    } catch (e: Exception) { openAppInfo() }
}

/** Paleta de colores: oscuros, claros, personalizado y "del tema". */
internal fun MainActivity.colorSwatches(cur: Int, onPick: (Int) -> Unit): View {
    val th = Themes.saved(this)
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fun line(title: String, colors: List<Int>) {
        box.addView(ui.label(title), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(12) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        // Cada color es un círculo de verdad (antes se estiraba en óvalo) dentro de una
        // celda alta de 44 dp, más fácil de tocar. En modo claro el aro va oscuro para que se vea.
        val ring = if (Ui.light) Ui.HEAD else Color.WHITE
        colors.forEachIndexed { i, c ->
            val on = c == cur
            row.addView(FrameLayout(this).apply {
                addView(View(this@colorSwatches).apply {
                    background = ui.oval(c, if (on) ring else Ui.veil(0x33), if (on) 3f else 1f)
                }, FrameLayout.LayoutParams(ui.dp(30), ui.dp(30), Gravity.CENTER))
                background = ui.rowBg()
                contentDescription = I18n.tr(this@colorSwatches, colorName(c)) + if (on) ", " + I18n.tr(this@colorSwatches, "elegido") else ""
                setOnClickListener { onPick(c) }
            }, LinearLayout.LayoutParams(0, ui.dp(48), 1f))
        }
        box.addView(row, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(2) })
    }
    line("Oscuros", Prefs.DARK_TONES)
    line("Claros", Prefs.LIGHT_TONES)
    val custom = cur != 0 && cur !in Prefs.DARK_TONES && cur !in Prefs.LIGHT_TONES
    val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    bottom.addView(ui.secondary(if (custom) "Personalizado ✓" else "Personalizado").apply {
        setOnClickListener { customColor(if (cur != 0) cur else Themes.defaultBg(th), onPick) }
    }, LinearLayout.LayoutParams(0, -2, 1f))
    bottom.addView(ui.secondary(if (cur == 0) "Del tema ✓" else "Del tema").apply {
        setOnClickListener { onPick(0) }
    }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(8) })
    box.addView(bottom, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    return box
}

/** Fondo del widget: una capa detrás del reloj y el clima (normal, desvanecida o fija). */
internal fun MainActivity.widgetBgPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Tarjeta del widget"))
    val gs = Prefs.widgetStyle(this)
    card.addView(ui.segmented(listOf("orig" to "Sin fondo", "fade" to "Desvanecido", "solid" to "Fijo"), gs) {
        Prefs.setWidgetStyle(this, it); RockWidget.updateAll(this); refreshCard(card)
    })
    if (gs != "orig") card.addView(colorSwatches(Prefs.widgetColor(this)) {
        Prefs.setWidgetColor(this, it); RockWidget.updateAll(this); refreshCard(card)
    })
    card.addView(ui.note("Las letras se ajustan solas al color.", "Con colores claros, las letras del widget pasan a oscuras solas."),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return card
}

/** Selector de color libre: tono y brillo, con muestra. */
internal fun MainActivity.customColor(start: Int, onPick: (Int) -> Unit) {
    val hsv = FloatArray(3); Color.colorToHSV(start, hsv)
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val preview = View(this)
    fun col() = Color.HSVToColor(hsv)
    fun refresh() { preview.background = ui.rect(col(), 14f) }
    box.addView(preview, LinearLayout.LayoutParams(-1, ui.dp(64)))
    fun bar(label: String, max: Int, value: Int, set: (Int) -> Unit) {
        box.addView(ui.text(label, ui.cond, 14f, Ui.DIM), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(14) })
        box.addView(android.widget.SeekBar(this).apply {
            this.max = max; progress = value
            contentDescription = I18n.tr(this@customColor, label)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar, p: Int, u: Boolean) { set(p); refresh() }
                override fun onStartTrackingTouch(s: android.widget.SeekBar) {}
                override fun onStopTrackingTouch(s: android.widget.SeekBar) {}
            })
        })
    }
    // Brillo: de oscuro (0) a claro (100) jugando con valor y saturación
    val light0 = if (hsv[2] < 0.95f) (hsv[2] * 50).toInt() else (50 + (1 - hsv[1]) * 50).toInt()
    fun setLight(p: Int) {
        if (p <= 50) { hsv[2] = (p / 50f).coerceAtLeast(0.08f); hsv[1] = maxOf(hsv[1], 0.35f) }
        else { hsv[2] = 1f; hsv[1] = (1 - (p - 50) / 50f * 0.8f) }
    }
    if (hsv[1] < 0.15f) hsv[1] = 0.5f
    bar("Tono", 360, hsv[0].toInt()) { hsv[0] = it.toFloat() }
    bar("Brillo", 100, light0) { setLight(it) }
    refresh()
    // Mismo estilo de ventana que las demás: clara u oscura según la pantalla de ajustes
    ui.sheet("Color personalizado", content = box, actions = listOf("Usar este color" to { onPick(col() or 0xFF000000.toInt()) }))
}

internal fun MainActivity.screenSize(): Pair<Int, Int> {
    return if (Build.VERSION.SDK_INT >= 30) {
        val b = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        Pair(b.width(), b.height())
    } else {
        val dm = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        Pair(dm.widthPixels, dm.heightPixels)
    }
}

internal fun MainActivity.loadPhoto(uri: Uri) {
    val (w, h) = screenSize()
    io.execute {
        val bmp = try { decodeSampled(uri, w, h) } catch (e: Throwable) { null }  // incluye falta de memoria
        var name = "Tu foto"
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: name
            }
        } catch (e: Exception) { ErrorLog.quiet(e, "SettingsStyle:725") }
        if (bmp != null) {
            try { photoFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) } } catch (e: Exception) { ErrorLog.quiet(e, "SettingsStyle:727") }
            getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE).edit().putString("photoName", name).apply()
        }
        onUi {
            if (bmp == null) toast("No pudimos abrir esa foto") else {
                photo = bmp; photoSmall = null
                Prefs.setWpPos(this, 50); Prefs.setWpZoom(this, 0)
                build()
            }
        }
    }
}

internal fun MainActivity.decodeSampled(uri: Uri, reqW: Int, reqH: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    // Se reduce hasta ~4 MP (sobra para la pantalla y evita quedarse sin memoria)
    var sample = 1
    while ((opts.outWidth.toLong() / sample) * (opts.outHeight.toLong() / sample) > 4_000_000L) sample *= 2
    val real = BitmapFactory.Options().apply { inSampleSize = sample }
    return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, real) }
}


/** «Setlist del Día»: reglas automáticas, fechas especiales y video propio. */
internal fun MainActivity.rulesPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Cambio automático"))
    card.addView(ui.note("Cambia solo con el clima, la hora o tus audífonos.",
        "Tus ajustes no se tocan: al pasar el momento, todo vuelve. Si eliges algo a mano mientras una regla actúa, " +
        "manda lo que elegiste hasta el próximo cambio. La noche y los audífonos se revisan solos; la lluvia, con cada dato del clima."))
    fun rule(label: String, key: String, on: Boolean, hint: String) {
        card.addView(switchRow(label, on) { v -> Prefs.setRule(this, key, v); RockWidget.scheduleMidnight(this); Rules.forget(); RockWidget.updateAll(this); refreshCard(card) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        card.addView(ui.note(hint))
    }
    rule("Con lluvia", "ruleRain", Prefs.ruleRain(this), "Fondo «Lluvia y café».")
    rule("De noche", "ruleNight", Prefs.ruleNight(this), "8 p. m. a 5 a. m.: tema Ámbar y fondo Fogata.")
    rule("Con audífonos", "ruleHeadphones", Prefs.ruleHeadphones(this), "Reproductor grande en el widget Completo.")
    rule("Fin de semana", "ruleWeekend", Prefs.ruleWeekend(this), "Sábado y domingo: fondo Escenario.")
    rule("Concierto en tu agenda", "ruleGig", Prefs.ruleGig(this),
        if (Extras.hasCalendar(this)) "Si hoy hay un concierto o festival en tu calendario: fondo Concierto."
        else "Necesita leer tu agenda.")
    if (Prefs.ruleGig(this) && !Extras.hasCalendar(this)) card.addView(ui.secondary("Dar permiso de la agenda").apply {
        setOnClickListener { askCalendar() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    rule("Calma", "ruleCalm", Prefs.ruleCalm(this), "Con batería baja o «No molestar», el fondo animado va más lento para ahorrar.")

    encoreSection(card)

    return card
}


/** Nombre de cada muestra de color para TalkBack (AC-3). */
internal fun colorName(c: Int): String {
    val names = mapOf(
        "#0E3B5C" to "Azul noche", "#0B4F57" to "Azul petróleo", "#0F4A33" to "Verde bosque", "#5A1622" to "Vino",
        "#6B3A1E" to "Café", "#6E5520" to "Mostaza oscuro", "#24343B" to "Pizarra", "#2A2A2E" to "Grafito",
        "#F2C6D2" to "Rosa claro", "#D6DCE0" to "Gris perla", "#C6EBD9" to "Menta", "#C7E2F5" to "Celeste",
        "#F7D3BC" to "Durazno", "#F3EBD8" to "Crema", "#E4D9CC" to "Arena", "#CFDCC8" to "Salvia")
    return names.entries.firstOrNull { android.graphics.Color.parseColor(it.key) == c }?.value ?: "Color"
}


/** Fechas especiales (Encore): en Estilo › Automático y en una hoja desde Widgets. */
internal fun MainActivity.encoreSection(card: LinearLayout) {
    // Encore: fechas especiales
    card.addView(ui.label("FECHAS ESPECIALES"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(18); bottomMargin = ui.dp(4) })
    card.addView(ui.note("Ese día el widget lo celebra."))
    Encore.all(this).forEachIndexed { i, (md, text) ->
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = ui.dp(48)
            val shown = try { java.text.SimpleDateFormat("d MMM", I18n.locale(this@encoreSection))
                .format(java.text.SimpleDateFormat("MM-dd", java.util.Locale.US).parse(md)!!) } catch (e: Exception) { md }
            addView(ui.text("$shown · $text", ui.cond, 17f, Ui.HEAD), LinearLayout.LayoutParams(0, -2, 1f))
            addView(ui.textButton("Quitar").apply { setOnClickListener { Encore.remove(this@encoreSection, i); RockWidget.updateAll(this@encoreSection); refreshCard(card) } })
        })
    }
    card.addView(ui.actionRow("Agregar una fecha", R.drawable.ic_calendar).apply {
        setOnClickListener {
            val c = java.util.Calendar.getInstance()
            pickDate(c) { _, m, d ->
                val field = android.widget.EditText(this@encoreSection).apply {
                    hint = "Por ejemplo: Mi primer concierto"; setSingleLine()
                    setTextColor(if (Ui.light) 0xFF1C1A17.toInt() else 0xFFF2ECE4.toInt()); setHintTextColor(Ui.DIM)
                }
                ui.sheet("¿Qué se celebra?", content = field, actions = listOf("Guardar" to {
                    val t = field.text.toString().trim()
                    if (t.isNotEmpty()) { Encore.add(this@encoreSection, String.format(java.util.Locale.US, "%02d-%02d", m + 1, d), t.take(30)); RockWidget.updateAll(this@encoreSection); refreshCard(card) }
                }))
            }
        }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
}

internal fun MainActivity.encorePlate(): View = plate {
    ui.plateCard().apply { addView(ui.sectionTitle("Fechas especiales")); encoreSection(this) }
}
