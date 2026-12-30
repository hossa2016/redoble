package com.hossa.redoble

import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

// «¿Qué widget quieres crear?» (todos dibujados), la pantalla de un diseño de «Mis widgets» y las apps de cada widget.

internal fun MainActivity.openNewWidget() {
    pushNav(); screen = "nuevo"; build(); scroll?.post { scroll?.scrollTo(0, 0) }
}

internal fun MainActivity.openDesign(id: Int) {
    if (screen != "d:$id") pushNav()
    screen = "d:$id"; lookCopy = id; layerSel = null; Prefs.setNavTab(this, 1)
    build(); scroll?.post { scroll?.scrollTo(0, 0) }
}

/** Cómo se ve un widget de tipo [kind] con ese contenido (se llama fuera del hilo principal). */
private fun MainActivity.kindPicture(kind: String, sz: Kit.Size, doc: List<Layer>?, set: AppSets.Set?): Bitmap? = try {
    val apps = (set ?: AppSets.load(this, kind)).let { AppSets.ordered(this, it) }.filter { AppSets.installed(this, it) }
    when (kind) {
        "star" -> StarAppsWidget.draw(this, sz, apps, set?.layout ?: "hero", icons = (set ?: AppSets.load(this, kind)).icons)
        "drops" -> DropsDockWidget.picture(this, sz, apps, (set ?: AppSets.load(this, kind)).icons == "mono")
        else -> CustomWidget.draw(this, sz, doc ?: Layers.load(this), Player.nowTrack(this), Player.playingNow(this), mine = apps.take(4).mapIndexed { i, p -> i to p })
    }
} catch (e: Throwable) { ErrorLog.quiet(e, "kindPicture"); null }

private fun kindSize(kind: String) = if (kind == "drops") 290 to 80 else 290 to 140

/** Una muestra sobre un fondo de color; el dibujo llega en cuanto está listo. */
private fun MainActivity.pictureBox(hDp: Int, make: () -> Bitmap?): View = FrameLayout(this).apply {
    rounded(16); setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6))
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF23324F.toInt(), 0xFF4A3A63.toInt(), 0xFF1C2A3C.toInt()))
    val img = ImageView(this@pictureBox).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    addView(img, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
    layoutParams = LinearLayout.LayoutParams(-1, ui.dp(hDp))
    io.execute { val b = make(); if (b != null) onUi { img.setImageBitmap(b) } }
}

/** Uno de los que se vuelven a poner, con su diseño y sus apps. */
internal fun MainActivity.designPicture(i: PlacedWidgets.Item): View = kindSize(i.kind).let { (w, h) ->
    pictureBox(110) { kindPicture(i.kind, Kit.Size(w, h, w * 2, h * 2), i.doc, i.set) } }

internal fun MainActivity.newWidgetView(col: LinearLayout) {
    MyWidgets.purge(this)
    val a = this
    col.addView(backHeader("¿Qué widget quieres crear?", backLabel()))
    fun section(title: String, note: String? = null) {
        col.addView(ui.text(title, ui.condSemi, 19f, Ui.HEAD).apply { isAccessibilityHeading = true }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(20), ui.dp(12), ui.dp(20), 0) })
        if (note != null) col.addView(ui.bodyText(note, Ui.MUTED, 15f), LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(20), ui.dp(2), ui.dp(20), 0) })
    }
    fun grid(tiles: List<View>) = tiles.chunked(2).forEach { pair ->
        col.addView(LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false; setPadding(ui.dp(16), 0, ui.dp(16), 0)
            pair.forEachIndexed { n, v -> addView(v, LinearLayout.LayoutParams(0, -1, 1f).apply { if (n > 0) marginStart = ui.dp(10) }) }
            if (pair.size == 1) addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = ui.dp(10) })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    }
    fun tile(name: String, sub: String?, kind: String, doc: List<Layer>? = null, set: AppSets.Set? = null, act: () -> Unit) = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL; background = ui.plate(); isClickable = true; isFocusable = true
        setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(10))
        contentDescription = I18n.tr(a, name) + (sub?.let { ", " + I18n.tr(a, it) } ?: "")
        val (w, h) = kindSize(kind)
        addView(pictureBox(84) { kindPicture(kind, Kit.Size(w, h, w * 2, h * 2), doc, set) })
        addView(ui.text(name, ui.condSemi, 16f, Ui.HEAD).apply { maxLines = 1; ui.fitText(this, 16, 12) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        if (sub != null) addView(ui.text(sub, ui.cond, 14f, Ui.DIM).apply { maxLines = 1; ui.fitText(this, 14, 12) })
        setOnClickListener { tick(); act() }
    }
    fun start(kind: String, name: String, doc: List<Layer>? = null, set: AppSets.Set? = null) {
        val id = MyWidgets.create(a, kind, I18n.tr(a, name), doc, set)
        if (id == null) toast("Ya tienes 30 widgets guardados. Borra alguno para crear otro.") else openDesign(id)
    }

    val mine = MyWidgets.all(this)
    if (mine.isNotEmpty()) {
        section("Mis widgets", "Toca uno para cambiarlo o ponerlo en tu pantalla.")
        grid(mine.map { d -> tile(d.name, if (MyWidgets.copies(a, d.id).isEmpty()) "No está puesto" else "En tu pantalla", d.kind,
            if (d.kind == "custom") Layers.load(a, d.id) else null, AppSets.load(a, d.kind, d.id)) { openDesign(d.id) } })
    }
    section("Con tus apps", "Cada widget puede tener sus propias apps.")
    grid(AppSets.LAYOUTS.map { (k, n) -> AppSets.load(a, "star").copy(layout = k, auto = false).let { s -> tile(n, "Apps destacadas", "star", set = s) { start("star", n, set = s) } } } +
        AppSets.load(a, "drops").copy(auto = false).let { s -> tile("Accesos en gotas", "Todas iguales", "drops", set = s) { start("drops", "Accesos en gotas", set = s) } })
    section("Diséñalo a tu gusto", "Parte de una plantilla y cambia cada pieza.")
    val blank = listOf(Layer("glass", "glass", level = 1))
    grid(listOf(tile("Empezar vacío", "Solo el cristal", "custom", blank) { start("custom", "Mi widget", blank) }) +
        Layers.PRESETS.indices.map { i -> Layers.PRESETS[i].first.let { n -> tile(n, null, "custom", Layers.preset(i, 290, 140)) { start("custom", n, Layers.preset(i, 290, 140)) } } })
    section("Listos para poner", "Los de cristal ya hechos. Los demás están en Widgets.")
    grid(listOf("lens", "glassplayer", "vial", "bubble").mapNotNull { WidgetCatalog.byId(it) }.map { widgetCard(it) })
    col.addView(ui.secondary("Ver todos los widgets").apply { setOnClickListener { goTabKeep(1) } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(10)) })
}

/** Un diseño: cómo queda, ponerlo, sus piezas, su nombre. */
internal fun MainActivity.designView(id: Int, col: LinearLayout) {
    val d = MyWidgets.get(this, id) ?: run { screen = "main"; navStack.clear(); col.post { build() }; return }
    val k = WidgetCatalog.byId(d.kind)!!
    if (lookCopy != id) lookCopy = id
    val placed = MyWidgets.copies(this, id)
    col.addView(backHeader(d.name, backLabel()))
    val (w0, h0) = kindSize(d.kind)
    val sz = placed.firstOrNull()?.let { Kit.size(this, android.appwidget.AppWidgetManager.getInstance(this), it, w0, h0) } ?: Kit.Size(w0, h0, ui.dp(w0), ui.dp(h0))
    val doc = if (d.kind == "custom") Layers.load(this, id) else null; val set = AppSets.load(this, d.kind, id)
    col.addView(ui.plateCard().apply {
        addView(pictureBox((sz.hDp * 300 / sz.wDp).coerceIn(96, 300)) { kindPicture(d.kind, sz, doc, set) })
        addView(LinearLayout(this@designView).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(statusChip(placed.isNotEmpty()), LinearLayout.LayoutParams(0, -2, 1f))
            addView(ui.text(k.name, ui.cond, 15f, Ui.DIM))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
        addView((if (placed.isEmpty()) ui.primary("Agregar a mi pantalla") else ui.secondary("Agregar otra copia")).apply { setOnClickListener { placeDesign(id) } },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
        addView(ui.note(if (placed.isEmpty()) "Se guarda solo en Mis widgets." else "Lo que cambies aquí se ve en tu pantalla al momento."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    })
    if (d.kind == "custom") col.addView(plate { stateCard("layers", layersPlate()) })
    else col.addView(plate { stateCard("apps", appSetPlate(d.kind)) })
    col.addView(ui.plateCard().apply {
        addView(ui.actionRow("Cambiar nombre", R.drawable.ic_edit, d.name).apply { setOnClickListener { renameDesign(d) } })
        addView(ui.textButton("Borrar este diseño").apply { setOnClickListener {
            ui.sheet(I18n.tr(this@designView, "¿Borrar «{}»?").replace("{}", d.name), if (placed.isEmpty()) "Se quita de Mis widgets." else "Se quita de Mis widgets. El que tienes en tu pantalla se queda como está.",
                actions = listOf("Borrar" to { MyWidgets.delete(this@designView, id); lookCopy = -1; goBack() }))
        } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    })
}

private fun MainActivity.renameDesign(d: MyWidgets.Design) {
    val field = ui.edit().apply {
        setText(d.name); setSelection(d.name.length); textSize = 18f; isSingleLine = true; hint = I18n.tr(this@renameDesign, "Nombre")
        filters = arrayOf(android.text.InputFilter.LengthFilter(MyWidgets.NAME_MAX))
    }
    ui.sheet("Cambiar nombre", content = ui.boxed(field, counter = MyWidgets.NAME_MAX), actions = listOf("Guardar" to { MyWidgets.rename(this, d.id, field.text.toString()); build() }))
}

/** Pone una copia unida a este diseño: la que aparezca nueva de su tipo será suya. */
internal fun MainActivity.placeDesign(id: Int) {
    val k = MyWidgets.get(this, id)?.let { WidgetCatalog.byId(it.kind) } ?: return
    PlacedWidgets.clearExpected(this); MyWidgets.expect(this, id, Kit.ids(this, k.cls))
    addWidget(k.cls)
}

/** En la ficha de un tipo: sus diseños guardados y «Crear otro». Null si no hay ninguno. */
internal fun MainActivity.designsPlate(kind: String): View? {
    val list = MyWidgets.all(this).filter { it.kind == kind }; if (list.isEmpty()) return null
    return ui.plateCard().apply {
        addView(ui.sectionTitle("Mis widgets"))
        list.forEach { d -> addView(ui.actionRow(d.name, R.drawable.ic_grid, if (MyWidgets.copies(this@designsPlate, d.id).isEmpty()) "No está puesto" else "En tu pantalla").apply {
            setOnClickListener { openDesign(d.id) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) }) }
        addView(ui.secondary("Crear otro").apply { setOnClickListener { openNewWidget() } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    }
}

// ------------------------------------------------------------------ las apps de un widget

/** Guarda las apps de [kind] (de la copia o diseño [id], o de todas) y redibuja. */
private fun MainActivity.saveAppSet(kind: String, s: AppSets.Set?, id: Int?) {
    if (s == null) AppSets.reset(this, kind, id) else AppSets.save(this, kind, s, id)
    MyWidgets.touched(this, id); previewCache.remove(kind)
    WidgetCatalog.byId(kind)?.cls?.let { @Suppress("UNCHECKED_CAST") Kit.update(this, it as Class<out CanvasWidget>) }
    build()
}

/** Elegir varias apps de una vez para ese widget. */
internal fun MainActivity.pickAppSet(kind: String, id: Int?) {
    val s = AppSets.load(this, kind, id)
    AppPicker(this, ui, 0, 0, s.apps.filter { AppSets.installed(this, it) }.take(AppSets.max(kind)), AppSets.max(kind), { saveAppSet(kind, s.copy(apps = it), id) }) {}.show()
}

/** «Sus apps»: cuáles lleva este widget y, en «Apps destacadas», cuáles resaltan. */
internal fun MainActivity.appSetPlate(kind: String): View {
    val card = ui.plateCard(); val a = this
    val copies = Kit.ids(this, WidgetCatalog.byId(kind)!!.cls).toList(); val design = MyWidgets.isDesign(lookCopy)
    if (lookCopy !in copies && !design) lookCopy = -1
    val id: Int? = lookCopy.takeIf { it >= 0 || design }
    val own = AppSets.own(this, kind, id); val s = AppSets.load(this, kind, id); val star = kind == "star"
    card.addView(ui.sectionTitle("Sus apps", if (own != null) "Elegidas para este widget" else "Las de «Mis apps»"))
    if (copies.size > 1 && !design) card.addView(copyChips(copies), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6); bottomMargin = ui.dp(6) })
    if (star) {
        card.addView(ui.label("DISEÑO"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(6); bottomMargin = ui.dp(6) })
        card.addView(ui.segmented(AppSets.LAYOUTS.map { it.key to it.value }, s.layout) { saveAppSet(kind, s.copy(layout = it), id) })
        card.addView(switchRow("Más grandes las que más abro", s.auto) { saveAppSet(kind, s.copy(auto = it), id) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        card.addView(ui.note(if (s.auto) "Cuenta solo lo que abres desde este widget, sin permisos y sin salir de tu teléfono."
            else "Toca una app para ponerla grande o pequeña."))
    }
    // El color de los íconos: en gotas no hay grandes ni pequeñas
    card.addView(ui.label("ÍCONOS"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(12); bottomMargin = ui.dp(6) })
    card.addView(ui.segmented(AppSets.ICONS.filter { star || it.key != "mix" }.map { it.key to it.value }, if (star || s.icons != "mix") s.icons else "color") { saveAppSet(kind, s.copy(icons = it), id) })
    val sizes = if (star) StarAppsWidget.sizes(s.layout) else emptyList()
    val names = listOf("Pequeña", "Mediana", "Grande")
    val apps = AppSets.ordered(this, s).filter { AppSets.installed(this, it) }.take(if (star) sizes.size else AppSets.max(kind))
    /** Lleva la app [i] al primer lugar de ese tamaño; la que estaba ahí toma el suyo. */
    fun resize(i: Int, size: Int) {
        val to = sizes.indexOf(size); val l = apps.toMutableList(); if (to >= l.size) return
        val t = l[to]; l[to] = l[i]; l[i] = t
        saveAppSet(kind, s.copy(apps = l), id)
    }
    apps.forEachIndexed { i, pkg ->
        val size = sizes.getOrNull(i)
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = ui.dp(56); isClickable = true
            background = ui.rowBg(); setPadding(ui.dp(8), 0, ui.dp(8), 0)
            contentDescription = Apps.label(a, pkg) + (size?.let { ", " + I18n.tr(a, names[it]) } ?: "")
            addView(ui.appHolder(pkg, 38, 19))
            addView(ui.ellipsize(ui.text(Apps.label(a, pkg), ui.cond, 18f, Ui.HEAD)), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(12) })
            addView(ui.text(if (size != null) names[size] else "›", if (size == 2) ui.condSemi else ui.cond, 15f, if (size == 2) ui.accentText else Ui.DIM))
            setOnClickListener {
                val acts = ArrayList<Pair<String, () -> Unit>>()
                if (star && !s.auto) sizes.distinct().filter { it != size && sizes.indexOf(it) < apps.size }.forEach { z -> acts += names[z] to { resize(i, z) } }
                if (!star && i > 0) acts += "Subir" to { saveAppSet(kind, s.copy(apps = apps.toMutableList().apply { add(i - 1, removeAt(i)) }), id) }
                acts += "Quitar" to { saveAppSet(kind, s.copy(apps = apps - pkg), id) }
                ui.sheet(Apps.label(a, pkg), items = acts.map { it.first }, onItem = { acts[it].second() })
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    }
    if (apps.isEmpty()) card.addView(ui.note("Todavía no hay apps. Elige las que quieras."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    card.addView((if (own == null || apps.isEmpty()) ui.primary("Elegir las apps") else ui.secondary("Elegir las apps")).apply { setOnClickListener { pickAppSet(kind, id) } },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    if (own != null && !design) card.addView(ui.textButton("Volver a «Mis apps»").apply { setOnClickListener { saveAppSet(kind, null, id) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    return card
}
