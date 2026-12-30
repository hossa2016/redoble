package com.hossa.redoble

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout

// «Crear» (Inicio): un widget, un tema o un fondo propios. Y la pantalla para armar un tema desde cero.

/** Fila de accesos grandes: ícono y nombre. */
internal fun MainActivity.tileRow(tiles: List<Triple<String, Int, () -> Unit>>): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false
    tiles.forEachIndexed { n, (label, icon, act) ->
        addView(LinearLayout(this@tileRow).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = ui.plate(); isClickable = true; minimumHeight = ui.dp(78)
            setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(10))
            contentDescription = I18n.tr(this@tileRow, label)
            addView(ImageView(this@tileRow).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(ui.accentText)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
            addView(ui.text(label, ui.condSemi, 15f, Ui.HEAD).apply { gravity = Gravity.CENTER; maxLines = 2; setPadding(0, ui.dp(6), 0, 0) })
            setOnClickListener { act() }
        }, LinearLayout.LayoutParams(0, -1, 1f).apply { if (n > 0) marginStart = ui.dp(8) })
    }
}

/** Inicio › Crear. */
internal fun MainActivity.createRow(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; tag = "crear"
    setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(16))
    addView(ui.text("Crear", ui.condSemi, 19f, Ui.HEAD).apply { isAccessibilityHeading = true; setPadding(ui.dp(4), ui.dp(2), 0, ui.dp(8)) })
    addView(tileRow(listOf(
        Triple("Un widget", R.drawable.ic_grid) { openNewWidget() },
        Triple("Un tema", R.drawable.ic_palette) { openMaker() },
        Triple("Un fondo", R.drawable.ic_image) { createWallpaper() })))
}

/** Un fondo con algo propio: una foto (se elige dónde ponerla) o un video. */
internal fun MainActivity.createWallpaper() {
    ui.sheet("Crear un fondo", items = listOf("Con una foto mía", "Con un video mío"), onItem = { i ->
        if (i == 0) {
            onLayerImage = { uri -> loadPhoto(uri) {
                applyStillSheet({ w, h -> photo?.let { Graphics.makeWallpaper(it, w, h, Prefs.dim(this), 0, 50, 0) } }) { lock ->
                    if (!lock) { Prefs.setWallStyle(this, "photo"); Prefs.setWpMode(this, 0); WidgetUpdates.updateAll(this); build() }
                }
            } }
            layerImage.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else pickVideo.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.VideoOnly))
    })
}

/** Pide un nombre para un tema propio. */
internal fun MainActivity.askThemeName(title: String, value: String, vararg actions: Pair<String, (String) -> Unit>) {
    val field = ui.edit().apply {
        setText(value); setSelection(text?.length ?: 0); textSize = 18f; isSingleLine = true; hint = I18n.tr(this@askThemeName, "Nombre")
        filters = arrayOf(android.text.InputFilter.LengthFilter(MyThemes.NAME_MAX))
    }
    ui.sheet(title, content = ui.boxed(field, counter = MyThemes.NAME_MAX), actions = actions.map { (label, act) ->
        label to { act(field.text.toString().trim().ifBlank { newThemeName() }) } })
}

/** «Mi tema 1», «Mi tema 2»… el primero libre. */
internal fun MainActivity.newThemeName(): String {
    val used = MyThemes.all(this).map { it.name }.toSet(); val base = I18n.tr(this, "Mi tema {}")
    return generateSequence(1) { it + 1 }.map { base.replace("{}", it.toString()) }.first { it !in used }
}

/** Guarda el estilo que está puesto como un tema más. */
internal fun MainActivity.askSaveTheme() {
    if (MyThemes.all(this).size >= MyThemes.MAX) { toast("Ya tienes 30 temas. Borra alguno para guardar otro."); return }
    askThemeName("Guardar mi estilo como tema", newThemeName(), "Guardar" to { name: String ->
        // El fondo animado se reconoce por su escena; los demás guardan una imagen de muestra
        val pic = if (Prefs.wallStyle(this) == "anim" && Prefs.liveScene(this) != "propio") null else try {
            if (Prefs.wallStyle(this) == "anim") sceneFrame("propio") else stillWallpaper(450, 1000) } catch (e: Throwable) { ErrorLog.quiet(e, "askSaveTheme"); null }
        themeSaved(MyThemes.save(this, name, pic), name)
    })
}

private fun MainActivity.themeSaved(id: String?, name: String) {
    if (id == null) { toast("No se pudo guardar el tema"); return }
    themeSel = id; toast(I18n.tr(this, "«{}» guardado en Mis temas").replace("{}", name)); build()
}

/** Cambiar el nombre, compartir o borrar un tema propio. */
internal fun MainActivity.themeOptions(l: Gallery.Look) {
    ui.sheet(l.name, items = listOf("Cambiar nombre", "Compartir", "Borrar"), onItem = { i ->
        when (i) {
            0 -> askThemeName("Cambiar nombre", l.name, "Guardar" to { n: String -> MyThemes.rename(this, l.id, n); build() })
            1 -> {
                val text = I18n.tr(this, "Mi escenario en Glassbloom. Para usarlo: Glassbloom › Ajustes › Copias, ayuda y más › Usar un diseño compartido, y pega este código:\n\n{}").replace("{}", Backup.pack(l.code!!))
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), I18n.tr(this, "Compartir mi diseño")))
            }
            else -> ui.sheet(I18n.tr(this, "¿Borrar «{}»?").replace("{}", l.name), "Lo que tienes puesto no cambia.",
                actions = listOf("Borrar" to { MyThemes.delete(this, l.id); stageFrames.remove("tema_" + l.id); if (themeSel == l.id) themeSel = null; build() }))
        }
    })
}

// ------------------------------------------------------------------ Crear un tema

internal fun MainActivity.openMaker() {
    pushNav(); screen = "crear"
    // Parte de lo que ya se usa: así se cambia solo lo que se quiera
    val th = Prefs.theme(this).coerceIn(0, Themes.ALL.size - 1)
    draftLook = Gallery.Look("borrador", "", "", th, Prefs.liveScene(this).takeIf { s -> VideoScenes.all().any { it.id == s } } ?: "acanalado",
        Prefs.preset(this).takeIf { it in DESIGNS } ?: "completo", Prefs.accentIndex(this), Prefs.playerSkin(this),
        icons = Prefs.iconMode(this), own = Prefs.ownAccent(this, th))
    build(); scroll?.post { scroll?.scrollTo(0, 0) }
}

private val DESIGNS = linkedMapOf("completo" to "Todo", "musica" to "Música grande", "minimal" to "Mínimo")

/** Arma un tema por partes con la muestra a la vista. Nada cambia en el teléfono hasta «Guardar y usar». */
internal fun MainActivity.makerView(col: LinearLayout) {
    val a = this
    if (draftLook == null) draftLook = Gallery.current(this)?.takeIf { it.code == null } ?: Gallery.ALL.first()
    col.addView(backHeader("Crear un tema", backLabel()))
    val stage = FrameLayout(this)
    val screenDp = resources.displayMetrics.heightPixels / resources.displayMetrics.density
    col.addView(stage, LinearLayout.LayoutParams(-1, ui.dp((screenDp * 0.42f).coerceIn(320f, 420f))).apply { setMargins(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(6)) })
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    col.addView(box, LinearLayout.LayoutParams(-1, -2))
    val marks = ArrayList<() -> Unit>()   // cada fila sabe marcar lo elegido

    fun refresh() { stage.removeAllViews(); stage.addView(themeStage(draftLook!!), FrameLayout.LayoutParams(-1, -1)); marks.forEach { it() } }
    fun set(change: Gallery.Look.() -> Gallery.Look) { draftLook = draftLook!!.change(); refresh() }
    fun strip(title: String): LinearLayout {
        box.addView(ui.label(title), LinearLayout.LayoutParams(-2, -2).apply { setMargins(ui.dp(20), ui.dp(14), 0, ui.dp(6)) })
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(ui.dp(16), 0, ui.dp(16), 0) }
        box.addView(HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(row) }, LinearLayout.LayoutParams(-1, -2))
        return row
    }
    fun chips(title: String, names: List<String>, now: () -> Int, pick: (Int) -> Unit) {
        val row = strip(title)
        fun fill() { row.removeAllViews(); names.forEachIndexed { i, n -> val on = i == now()
            row.addView(ui.option(I18n.tr(a, n), on).apply { isSelected = on; setOnClickListener { tick(); pick(i) } }, LinearLayout.LayoutParams(-2, ui.dp(48)).apply { marginEnd = ui.dp(6) }) } }
        marks += ::fill
    }

    // Fondo: todas las escenas, las realistas primero
    val scenes = VideoScenes.all().sortedByDescending { VideoScenes.real(it.id) }
    strip("FONDO").let { row ->
        scenes.forEach { s -> row.addView(FrameLayout(a).apply {
            isClickable = true; isFocusable = true; contentDescription = I18n.tr(a, "Fondo {}").replace("{}", I18n.tr(a, s.name))
            addView(ImageView(a).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                scaleType = ImageView.ScaleType.CENTER_CROP; rounded(12); VideoScenes.setThumb(this, s.id) }, FrameLayout.LayoutParams(ui.dp(48), ui.dp(78), Gravity.CENTER))
            setOnClickListener { tick(); set { copy(scene = s.id) } }
        }, LinearLayout.LayoutParams(ui.dp(58), ui.dp(86))) }
        marks += { scenes.forEachIndexed { i, s -> val on = s.id == draftLook!!.scene; val v = row.getChildAt(i) as FrameLayout
            v.isSelected = on; v.getChildAt(0).foreground = ui.rect(Color.TRANSPARENT, 12f, if (on) Ui.HEAD else Ui.veil(0x2E), if (on) 2.5f else 1f) } }
        val at = scenes.indexOfFirst { it.id == draftLook!!.scene }
        row.post { (row.parent as? HorizontalScrollView)?.scrollTo((ui.dp(58) * at - ui.dp(120)).coerceAtLeast(0), 0) }
    }
    chips("ESTILO", Themes.ALL.map { it.name }, { draftLook!!.theme }) { set { copy(theme = it) } }
    // Color: el que trae el estilo o cualquiera de los de Glassbloom
    strip("COLOR").let { row ->
        fun fill() {
            row.removeAllViews()
            val d = draftLook!!; val free = Themes.ALL[d.theme].usesUserAccent
            if (!free) row.addView(ui.option(I18n.tr(a, "El del estilo"), !d.own).apply { isSelected = !d.own; setOnClickListener { tick(); set { copy(own = false) } } },
                LinearLayout.LayoutParams(-2, ui.dp(48)).apply { marginEnd = ui.dp(6) })
            Prefs.ACCENTS.forEachIndexed { i, c -> val on = (free || d.own) && i == d.accent
                row.addView(FrameLayout(a).apply {
                    isClickable = true; isFocusable = true; isSelected = on; contentDescription = I18n.tr(a, Prefs.NAMES[i])
                    addView(View(a).apply { background = ui.rect(c, 17f, if (on) Ui.HEAD else Ui.veil(0x2E), if (on) 3f else 1f) }, FrameLayout.LayoutParams(ui.dp(34), ui.dp(34), Gravity.CENTER))
                    setOnClickListener { tick(); set { copy(accent = i, own = true) } }
                }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
            }
        }
        marks += ::fill
    }
    chips("ÍCONOS", IconStyles.NAMES, { draftLook!!.icons }) { set { copy(icons = it) } }
    chips("DISEÑO DEL WIDGET COMPLETO", DESIGNS.values.toList(), { DESIGNS.keys.indexOf(draftLook!!.preset) }) { set { copy(preset = DESIGNS.keys.elementAt(it)) } }
    refresh()

    box.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(ui.dp(16), ui.dp(20), ui.dp(16), ui.dp(16))
        addView(ui.primary("Guardar tema").apply { setOnClickListener {
            if (MyThemes.all(a).size >= MyThemes.MAX) { toast("Ya tienes 30 temas. Borra alguno para guardar otro."); return@setOnClickListener }
            askThemeName("Ponle un nombre", newThemeName(), "Guardar y usar" to { n: String -> saveMaker(n, true) }, "Solo guardar" to { n: String -> saveMaker(n, false) })
        } }, LinearLayout.LayoutParams(-1, -2))
        addView(ui.note("Nada cambia en tu teléfono hasta que lo guardes y lo uses."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    })
}

internal fun MainActivity.saveMaker(name: String, use: Boolean) {
    val id = try { MyThemes.saveDraft(this, draftLook ?: return, name) } catch (e: Exception) { ErrorLog.soft(this, e, "crear tema"); null }
    if (id == null) { toast("No se pudo guardar el tema"); return }
    draftLook = null; styleTab = "estilo"; navStack.clear(); screen = "main"; themeSel = id
    if (Prefs.navTab(this) != 2) styleSnap = null
    Prefs.setNavTab(this, 2); scroll?.scrollTo(0, 0)
    if (use) MyThemes.all(this).firstOrNull { it.id == id }?.let { applyLook(it) } else themeSaved(id, name)
}
