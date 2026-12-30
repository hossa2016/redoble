package com.hossa.redoble

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Pantalla Fondos (Estilo › Fondos): igual que Temas, pero solo cambia el fondo de pantalla.
// Arriba, los de Glassbloom (animados y fijos) por grupos; debajo, foto propia, colores y videos.

/** Un fondo de la colección: una escena animada o una imagen fija. */
internal class Wall(val scene: VideoScenes.Info?, val still: Stills.Still?) {
    /** Clave única (también la de favoritos: las escenas conservan la suya de siempre). */
    val key = scene?.id ?: ("f_" + still!!.id)
    val name = scene?.name ?: still!!.name
    val desc = scene?.desc ?: still!!.desc
}

private val WALL_GROUPS = VideoScenes.CATEGORIES + ("fav" to "★ Favoritos")

internal fun MainActivity.wallsIn(group: String): List<Wall> {
    val scenes = VideoScenes.all().map { Wall(it, null) }; val stills = Stills.ALL.map { Wall(null, it) }
    return when (group) {
        "cristal" -> scenes.filter { VideoScenes.category(it.key) == group } + stills
        "fav" -> Prefs.favScenes(this).let { f -> (scenes + stills).filter { it.key in f } }
        else -> scenes.filter { VideoScenes.category(it.key) == group }.sortedByDescending { VideoScenes.real(it.key) }
    }
}

/** El fondo que Glassbloom puso por última vez, si es de la colección. */
private fun MainActivity.wallInUse(): String? = when (Prefs.wallStyle(this)) {
    "anim" -> Prefs.liveScene(this).takeIf { ourWallpaper() }
    "cristal" -> Prefs.stillWall(this).let { if (it.startsWith(Stills.QUIET)) it else "f_$it" }
    else -> null
}

internal fun MainActivity.wallsView(col: LinearLayout) {
    val groups = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(ui.dp(16), 0, ui.dp(16), 0) }
    val group = Prefs.sceneFilter(this).takeIf { g -> WALL_GROUPS.any { it.first == g } } ?: "cristal"
    WALL_GROUPS.forEach { (id, label) ->
        groups.addView(ui.option(label, id == group).apply {
            textSize = 15f; isSelected = id == group; tabRole(this); minHeight = ui.dp(48)
            contentDescription = I18n.tr(this@wallsView, label)
            setOnClickListener { if (id != group) { tick(); Prefs.setSceneFilter(this@wallsView, id); wallSel = null; stateCards["styleTab"]?.get()?.let { fillStyleTab(it as LinearLayout) } } }
        }, LinearLayout.LayoutParams(-2, ui.dp(48)).apply { marginEnd = ui.dp(6) })
    }
    val groupScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(groups) }
    col.addView(groupScroll, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(8) })
    groupScroll.post { groups.getChildAt(WALL_GROUPS.indexOfFirst { it.first == group })?.let { groupScroll.scrollTo((it.left - ui.dp(48)).coerceAtLeast(0), 0) } }

    val walls = wallsIn(group)
    if (walls.isEmpty()) col.addView(ui.note("Todavía no tienes favoritos. Toca la estrella de un fondo para guardarlo aquí."),
        LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(24)) })
    else wallShow(col, walls)

    col.addView(plate { wallpaperPlate() }); col.addView(plate { videosPlate() }); col.addView(plate { widgetBgPlate() })
}

private fun MainActivity.wallShow(col: LinearLayout, walls: List<Wall>) {
    val used = wallInUse()
    var sel = walls.firstOrNull { it.key == wallSel } ?: walls.firstOrNull { it.key == used } ?: walls.first()

    val stage = FrameLayout(this)
    val screenDp = resources.displayMetrics.heightPixels / resources.displayMetrics.density
    col.addView(stage, LinearLayout.LayoutParams(-1, ui.dp((screenDp * 0.385f).coerceIn(290f, 420f))).apply { setMargins(ui.dp(16), 0, ui.dp(16), 0) })
    val info = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(ui.dp(20), ui.dp(12), ui.dp(12), 0) }
    col.addView(info, LinearLayout.LayoutParams(-1, -2))
    val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(ui.dp(16), 0, ui.dp(16), 0) }
    val scroller = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) }
    col.addView(scroller, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(20)) }
    col.addView(foot, LinearLayout.LayoutParams(-1, -2))

    fun star(w: Wall): View = ui.text(if (w.key in Prefs.favScenes(this)) "★" else "☆", android.graphics.Typeface.DEFAULT, 26f, ui.accentText).apply {
        gravity = Gravity.CENTER; isClickable = true; background = ui.rowBg()
        val fav = w.key in Prefs.favScenes(this@wallShow); isSelected = fav
        contentDescription = I18n.tr(this@wallShow, if (fav) "Quitar de favoritos" else "Guardar en favoritos")
        setOnClickListener { v ->
            tick(); Prefs.toggleFavScene(this@wallShow, w.key)
            info.removeView(v); info.addView(star(w), LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
        }
    }

    fun show(w: Wall, animate: Boolean) {
        sel = w; wallSel = w.key
        val old = stage.getChildAt(stage.childCount - 1)
        val fresh = wallStage(w); stage.addView(fresh, FrameLayout.LayoutParams(-1, -1))
        if (animate && old != null && Ui.motionOn(this)) {
            fresh.alpha = 0f
            fresh.animate().alpha(1f).setDuration(Tokens.Motion.FAST).withEndAction { while (stage.childCount > 1) stage.removeViewAt(0) }.start()
        } else while (stage.childCount > 1) stage.removeViewAt(0)

        info.removeAllViews()
        info.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(ui.text(w.name, ui.anton, 26f, Ui.HEAD, 0.02f).apply { isAccessibilityHeading = true })
            addView(ui.bodyText(w.desc, Ui.MUTED, 15f))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        info.addView(star(w), LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))

        for (i in 0 until strip.childCount) strip.getChildAt(i).let { v ->
            val on = walls[i].key == w.key
            v.isSelected = on
            (v as FrameLayout).getChildAt(0).foreground = ui.rect(Color.TRANSPARENT, 12f, if (on) Ui.HEAD else Ui.veil(0x2E), if (on) 2.5f else 1f)
            if (on) scroller.post { scroller.smoothScrollTo((v.left - (scroller.width - v.width) / 2).coerceAtLeast(0), 0) }
        }

        foot.removeAllViews()
        val live = w.scene != null && w.key == used
        val main = (if (live) ui.secondary("Elegir inicio, bloqueo o ambas") else ui.primary("Poner este fondo")).apply {
            setOnClickListener {
                tick()
                if (live) launchLiveWallpaper() else if (w.scene != null) chooseScene(w.scene) {} else applyStillSheet({ sw, sh -> Stills.render(this@wallShow, w.still!!, sw, sh) }) { stillApplied(w.still!!.id, it) }
            }
        }
        val s = w.scene
        if (s == null) foot.addView(main, LinearLayout.LayoutParams(-1, -2))
        // Los animados también se pueden poner quietos: gastan menos y sirven para el bloqueo
        else foot.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false
            ui.fitText(main, 17, 12)
            addView(main, LinearLayout.LayoutParams(0, -1, 1.5f))
            addView(ui.secondary("Poner quieto").apply { ui.fitText(this, 17, 12); setOnClickListener { tick(); applyQuiet(s) } },
                LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = ui.dp(10) })
        }, LinearLayout.LayoutParams(-1, ui.dp(52)))
        val line = when {
            live -> "En uso"
            used == Stills.QUIET + w.key -> "En uso, quieto"
            s == null -> "Fijo: eliges inicio, bloqueo o ambas."
            !VideoStore.ready(this, s) -> I18n.tr(this, "Animado ({} MB): toca la muestra para bajarlo y verlo moverse.").replace("{}", Math.round(VideoStore.sizeMb(s)).coerceAtLeast(1).toString())
            else -> "Animado: Android te pide confirmarlo."
        }
        foot.addView(ui.text(line, ui.cond, 14f, Ui.MUTED).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        I18n.translateTree(this, foot); I18n.translateTree(this, info)
    }

    walls.forEach { w ->
        strip.addView(FrameLayout(this).apply {
            isClickable = true; isFocusable = true
            contentDescription = I18n.tr(this@wallShow, "Fondo {}").replace("{}", I18n.tr(this@wallShow, w.name)) + ", " +
                I18n.tr(this@wallShow, if (w.key == used) "En uso" else if (w.scene != null) "Animado" else "Fijo")
            addView(ImageView(this@wallShow).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType = ImageView.ScaleType.CENTER_CROP; rounded(12)
                if (w.scene != null) VideoScenes.setThumb(this, w.scene.id) else wallImage(this, w.still!!, ui.dp(48))
            }, FrameLayout.LayoutParams(ui.dp(48), ui.dp(78), Gravity.CENTER))
            setOnClickListener { if (w.key != sel.key) { tick(); show(w, true) } }
        }, LinearLayout.LayoutParams(ui.dp(58), ui.dp(86)))
    }
    show(sel, false)
    swipeStage(stage, tap = { openFullPreview(sel.scene?.let { s -> VideoScenes.all().indexOf(s) }, sel.still?.id) }) { step ->
        val i = walls.indexOfFirst { it.key == sel.key }
        if (walls.size > 1) show(walls[(i + step + walls.size) % walls.size], true)
    }
}

/** Pone una imagen fija en [v] sin leerla en el hilo principal; las ya leídas se recuerdan. */
private fun MainActivity.wallImage(v: ImageView, s: Stills.Still, w: Int) {
    val key = "${s.id}@$w"
    stageFrames.get(key)?.let { v.setImageBitmap(it); return }
    io.execute {
        val b = try { Stills.load(this, s, w) } catch (e: Throwable) { ErrorLog.quiet(e, "WallsScreen:image"); null }
        if (b != null) onUi { stageFrames.put(key, b); v.setImageBitmap(b) }
    }
}

/** Muestra grande: el fondo como se verá, con la hora encima. Los animados que ya están en el teléfono se mueven. */
private fun MainActivity.wallStage(w: Wall): View = FrameLayout(this).apply {
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    rounded(28); background = ui.rect(Color.BLACK, 28f)
    val a = this@wallStage
    val img = ImageView(a).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    addView(img, FrameLayout.LayoutParams(-1, -1))
    val s = w.scene
    if (s == null) wallImage(img, w.still!!, 720) else {
        sceneImage(img, s)
        if (VideoStore.ready(a, s) && Ui.motionOn(a)) {
            val host = this
            // Un momento después: al pasar rápido de uno a otro no se abren videos de más
            postDelayed({
                if (host.isAttachedToWindow && wallSel == w.key && alive()) {
                    wallVideo?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
                    wallVideo = VideoPreview(a).apply { scene = s }.also { host.addView(it, 1, FrameLayout.LayoutParams(-1, -1)) }
                }
            }, 350)
        }
    }
    addView(View(a).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.argb(0x66, 5, 7, 12), Color.TRANSPARENT, Color.TRANSPARENT))
    }, FrameLayout.LayoutParams(-1, -1))
    fun txt(t: String, face: android.graphics.Typeface, size: Float) = TextView(a).apply {
        text = t; typeface = face; setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 1
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size / resources.configuration.fontScale); setShadowLayer(ui.dp(6).toFloat(), 0f, ui.dp(1).toFloat(), Color.argb(0x80, 0, 0, 0))
    }
    addView(LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; setPadding(ui.dp(16), ui.dp(28), ui.dp(16), 0)
        addView(txt(java.text.SimpleDateFormat(I18n.dateFormat(a, "EEEE, d 'de' MMMM"), I18n.locale(a)).format(Now.date()).replaceFirstChar { it.uppercase() }, ui.font(com.hossa.redoble.designsystem.R.font.inter_medium), 16f))
        addView(txt(Kit.hm(a), ui.font(com.hossa.redoble.designsystem.R.font.intertight_extralight), 72f))
    }, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
}

/** Aplica una escena animada. Si el fondo de Glassbloom ya está puesto, pregunta si se queda en las mismas pantallas. */
internal fun MainActivity.chooseScene(s: VideoScenes.Info, done: () -> Unit) {
    val ours = try { WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName } catch (e: Exception) { false }
    fun set(pick: Boolean) {
        Prefs.setLiveScene(this, s.id); Prefs.setWallStyle(this, "anim")
        WidgetUpdates.updateAll(this)
        done()
        if (!VideoStore.ready(this, s)) {
            VideoStore.fetch(this, s)
            toast(I18n.tr(this, "Se está descargando «{}»: el fondo cambia solo al terminar").replace("{}", I18n.tr(this, s.name)))
        } else if (!pick) toast(I18n.tr(this, "Fondo aplicado") + ": " + I18n.tr(this, s.name))
        if (pick) launchLiveWallpaper() else build()
    }
    if (!ours) { set(true); return }
    ui.sheet("Aplicar en", "El fondo animado ya está puesto. Puedes cambiarlo ahí mismo o volver a elegir las pantallas.",
        items = listOf("Donde ya está", "Elegir inicio, bloqueo o ambas"), onItem = { i -> set(i == 1) })
}

/** Pone quieto un fondo animado: si hace falta baja su video, saca un cuadro y pregunta dónde ponerlo. */
internal fun MainActivity.applyQuiet(s: VideoScenes.Info) {
    fun go() = applyStillSheet({ sw, sh -> Stills.render(this, Stills.quiet(this, s), sw, sh) }) { stillApplied(Stills.QUIET + s.id, it) }
    if (VideoStore.ready(this, s)) { go(); return }
    toast("Descargando el video…")
    VideoStore.fetch(this, s, done = { ok -> onUi { if (ok) go() else toast("Sin internet: el video se descarga cuando haya conexión") } })
}

/** Una imagen fija quedó puesta. Solo en el bloqueo, el fondo de inicio sigue siendo el de antes. */
internal fun MainActivity.stillApplied(id: String, lockOnly: Boolean) {
    if (lockOnly) return
    Prefs.setStillWall(this, id); Prefs.setWallStyle(this, "cristal")
    WidgetUpdates.updateAll(this); build()
}

/** Aplica una imagen fija: pregunta inicio, bloqueo o ambas. [done] solo si quedó puesta. */
internal fun MainActivity.applyStillSheet(make: (Int, Int) -> Bitmap?, done: (lockOnly: Boolean) -> Unit) {
    val flags = intArrayOf(WallpaperManager.FLAG_SYSTEM, WallpaperManager.FLAG_LOCK, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
    ui.sheet("Aplicar en", items = listOf("Pantalla de inicio", "Pantalla de bloqueo", "Ambas"), onItem = { i ->
        toast("Aplicando…")
        val (sw, sh) = screenSize()
        io.execute {
            val ok = try {
                val wall = make(sw, sh) ?: throw IllegalStateException("sin imagen")
                WallpaperManager.getInstance(this).setBitmap(wall, android.graphics.Rect(0, 0, sw, sh), true, flags[i]); true
            } catch (e: Throwable) { ErrorLog.quiet(e, "WallsScreen:apply"); false }
            onUi { toast(if (ok) "Fondo aplicado" else "No se pudo aplicar"); if (ok) done(i == 1) }
        }
    })
}
