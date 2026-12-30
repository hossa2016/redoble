package com.hossa.redoble

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/**
 * Editor de «Mi widget» (en su ficha): la lista de capas y los ajustes de la elegida.
 * Cada cambio se guarda al momento, redibuja el widget y la vista previa de la ficha.
 * Con varias copias puestas se elige a cuál aplicar (como «Su aspecto»).
 */
internal fun MainActivity.layersPlate(): View {
    val card = ui.plateCard()
    val copies = Kit.ids(this, CustomWidget::class.java).toList()
    val design = MyWidgets.isDesign(lookCopy)   // se está armando un diseño de «Mis widgets»
    if (lookCopy !in copies && !design) lookCopy = -1
    val c: Int? = lookCopy.takeIf { it >= 0 || design }
    val doc = Layers.load(this, c)
    card.addView(ui.sectionTitle("Capas", if (Layers.custom(this, c)) "A tu gusto" else "Plantilla"))
    card.addView(ui.note("Toca el nombre de una capa para abrir sus ajustes: posición, tamaño, color y más. Arrástrala desde ≡ para cambiar el orden. El ojo la oculta."))

    // Varias copias: a cuál aplicar
    if (copies.size > 1 && !design) card.addView(copyChips(copies), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })

    fun save(list: List<Layer>) {
        Layers.save(this, list, c); MyWidgets.touched(this, c)
        previewCache.remove("custom")
        try { CustomWidget.updateAll(this) } catch (e: Exception) { ErrorLog.quiet(e, "LayersEditor.save") }
        build()   // la ficha entera: así también se redibuja la vista previa de arriba
    }

    // Partir de un diseño hecho: lo primero, para no armar todo desde cero
    card.addView(ui.primary("Elegir una plantilla").apply {
        setOnClickListener {
            templateSheet { n ->
                val old = if (Layers.custom(this@layersPlate, c)) Layers.load(this@layersPlate, c) else null
                // La foto propia, si había, se conserva
                doc.firstOrNull { it.kind == "image" }?.let { n.add(minOf(1, n.size), it) }
                layerSel = null; save(n)
                undoBar(I18n.tr(this@layersPlate, "Plantilla aplicada")) {
                    layerSel = null
                    if (old != null) save(old) else { Layers.reset(this@layersPlate, c); previewCache.remove("custom"); CustomWidget.updateAll(this@layersPlate); build() }
                }
            }
        }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12); bottomMargin = ui.dp(6) })

    // La lista (las filas se guardan para saber adónde cae una capa arrastrada)
    val rows = ArrayList<View>()
    doc.forEachIndexed { i, l ->
        val name = Layers.name(this, l)
        val sub = if (!l.visible) I18n.tr(this, "Oculta") else when (l.kind) {
            "text" -> if (l.data == "free") "«${l.text.ifBlank { I18n.tr(this, "Buen día") }}»" else I18n.tr(this, LayerForms.current(l)?.name ?: "Texto")
            "glass" -> I18n.tr(this, listOf("Sutil", "Marcado", "Extremo")[l.level])
            "cover" -> I18n.tr(this, if (l.shape == "circle") "Círculo" else "Redondeada")
            "progress" -> I18n.tr(this, LayerForms.current(l)?.name ?: "Lisa")
            "buttons" -> I18n.tr(this, if (l.style == "icons") "Solo íconos" else "Píldoras")
            "shape" -> I18n.tr(this, Layers.SHAPES[l.shape] ?: "Círculo") + ", " + I18n.tr(this, Layers.COLORS[l.color] ?: "Blanco")
            "analog", "ring", "sky", "cal" -> I18n.tr(this, LayerForms.current(l)?.name ?: "Texto")
            "apps" -> CustomWidget.myApps(this, c).joinToString(", ") { Apps.label(this, it.second) }.ifBlank { I18n.tr(this, "Sin apps elegidas") }
            "image" -> I18n.tr(this, if (LayerImages.load(this, l.text) == null) "Sin imagen" else if (l.shape == "cover") "En lugar de la carátula" else "Fondo")
            else -> I18n.tr(this, "Adorno")
        }
        val on = l.id == layerSel
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = ui.rowBg(on); alpha = if (l.visible) 1f else 0.6f
        }
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true; isSelected = on
            setPadding(ui.dp(12), ui.dp(8), ui.dp(8), ui.dp(8)); minimumHeight = ui.dp(52)
            contentDescription = "$name, $sub"
            addView(ui.text(name, ui.condSemi, 16f, Ui.HEAD))
            addView(ui.text(sub, ui.cond, 13f, Ui.DIM))
            setOnClickListener { widgets.toggleLayer(l.id) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        // Indicador de que se abre: «Ajustar ⌄» (o «Cerrar ⌃» si está abierta)
        row.addView(ui.text(I18n.tr(this, if (on) "Cerrar ⌃" else "Ajustar ⌄"), ui.condSemi, 14f, ui.accentText).apply {
            gravity = Gravity.CENTER; isClickable = true; minimumHeight = ui.dp(48); setPadding(ui.dp(8), 0, ui.dp(8), 0)
            contentDescription = I18n.tr(this@layersPlate, if (on) "Cerrar ajustes de {}" else "Abrir ajustes de {}").replace("{}", name)
            setOnClickListener { widgets.toggleLayer(l.id) }
        }, LinearLayout.LayoutParams(-2, ui.dp(48)))
        fun icon(glyph: String, desc: String, act: () -> Unit) = ui.text(glyph, ui.condSemi, 18f, Ui.HEAD).apply {
            gravity = Gravity.CENTER; isClickable = true; contentDescription = desc; background = ui.rowBg(false)
            setOnClickListener { act() }
        }
        // Asa para arrastrar: mantén y mueve arriba o abajo. Con TalkBack: acciones «Subir» y «Bajar».
        row.addView(icon("≡", I18n.tr(this, "Mover {}").replace("{}", name)) {}.apply {
            var startY = 0f; var dragging = false
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { startY = e.rawY; dragging = true
                        v.parent.requestDisallowInterceptTouchEvent(true)   // que la página no se desplace
                        row.elevation = ui.dp(6).toFloat(); row.alpha = 0.9f; true }
                    android.view.MotionEvent.ACTION_MOVE -> { if (dragging) row.translationY = e.rawY - startY; true }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        dragging = false
                        val mid = row.top + row.translationY + row.height / 2f
                        row.translationY = 0f; row.elevation = 0f
                        // Cae en el lugar de la fila cuyo centro queda más cerca
                        val to = rows.indices.minByOrNull { j -> kotlin.math.abs(rows[j].top + rows[j].height / 2f - mid) } ?: i
                        if (e.actionMasked == android.view.MotionEvent.ACTION_UP && to != i) save(Layers.move(doc, i, to)) else row.alpha = if (l.visible) 1f else 0.6f
                        if (e.actionMasked == android.view.MotionEvent.ACTION_UP && to == i) v.performClick()
                        true
                    }
                    else -> false
                }
            }
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    if (i > 0) info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(R.id.a11y_up, I18n.tr(this@layersPlate, "Subir")))
                    if (i < doc.size - 1) info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(R.id.a11y_down, I18n.tr(this@layersPlate, "Bajar")))
                }
                override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean = when (action) {
                    R.id.a11y_up -> { save(Layers.move(doc, i, i - 1)); true }
                    R.id.a11y_down -> { save(Layers.move(doc, i, i + 1)); true }
                    else -> super.performAccessibilityAction(host, action, args)
                }
            }
        }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
        row.addView(icon(if (l.visible) "◉" else "○", I18n.tr(this, if (l.visible) "Ocultar {}" else "Mostrar {}").replace("{}", name)) {
            l.visible = !l.visible; save(doc)
        }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) }); rows += row

        // Ajustes de la capa elegida, justo debajo
        if (on) card.addView(layerSettings(l, doc) { save(it) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4); bottomMargin = ui.dp(6) })
    }

    // El próximo evento necesita permiso para leer la agenda
    if (doc.any { it.visible && it.kind == "text" && it.data == "event" } && !Extras.hasCalendar(this)) {
        card.addView(ui.note("Para mostrar tu próximo evento, Glassbloom necesita leer tu agenda. No sale de tu teléfono."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
        card.addView(ui.primary("Permitir la agenda").apply { setOnClickListener { askCalendar { previewCache.remove("custom") } } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    }

    // Agregar
    if (doc.size < Layers.MAX_LAYERS) card.addView(ui.secondary("+ Agregar capa").apply {
        setOnClickListener {
            val opts = listOf("time", "date", "battery", "weather", "event", "song", "artist", "free")
            val missing = listOf("analog", "ring", "apps", "shape", "image", "cover", "progress", "buttons", "drop", "glass").filter { k -> k == "shape" || doc.none { it.kind == k } }
            val labels = opts.map { I18n.tr(this@layersPlate, Layers.DATA_NAME.getValue(it)) } + missing.map { I18n.tr(this@layersPlate, Layers.KIND_NAME.getValue(it)) }
            ui.sheet("Agregar capa", items = labels, onItem = { idx ->
                val n = doc.toMutableList()
                val id = "x" + Now.ms().toString(36).takeLast(6)
                if (idx < opts.size) {
                    val d = opts[idx]
                    n += Layer(id, "text", data = d, size = if (d == "time") 24 else 13, bold = d == "time", text = if (d == "free") I18n.tr(this@layersPlate, "Buen día") else "")
                } else if (missing[idx - opts.size] == "image") {
                    // Primero se elige la foto; la capa se agrega debajo del vidrio (se dibuja de fondo)
                    pickLayerImage { name -> n.add(minOf(1, n.size), Layer(id, "image", text = name, shape = "back", level = 1)); layerSel = id; save(n) }
                    return@sheet
                } else if (missing[idx - opts.size] in Layers.ALWAYS_FREE) {
                    val k = missing[idx - opts.size]
                    n += Layer(id, k, size = when (k) { "analog" -> 80; "ring" -> 50; "apps" -> 34; else -> 60 },
                        color = when (k) { "ring" -> LayerForms.CHARGE; "shape" -> "lila"; else -> "ice" }, shape = if (k == "shape") "circle" else "round", x = 0.5f, y = 0.5f)
                } else n += Layers.template().first { it.kind == missing[idx - opts.size] }
                layerSel = n.last().id; save(n)
            })
        }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    if (Layers.custom(this, c) && !design) card.addView(ui.secondary(if (c != null) "Igual que las demás" else "Volver a la plantilla").apply {
        setOnClickListener { Layers.reset(this@layersPlate, c); layerSel = null; previewCache.remove("custom"); try { CustomWidget.updateAll(this@layersPlate) } catch (e: Exception) { ErrorLog.quiet(e, "LayersEditor.reset") }; build() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    return card
}

/** La copia puesta que da la forma a las muestras: la elegida, una del diseño abierto o la primera. */
internal fun MainActivity.refCopy(ids: IntArray): Int? = when {
    lookCopy >= 0 -> lookCopy
    MyWidgets.isDesign(lookCopy) -> MyWidgets.copies(this, lookCopy).firstOrNull { it in ids }
    else -> ids.firstOrNull()
}

/** Con varias copias puestas: a cuál se le aplica. Las hechas desde «Mis widgets» llevan su nombre y abren su diseño. */
internal fun MainActivity.copyChips(copies: List<Int>): View {
    val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    (listOf(-1 to I18n.tr(this, "Todas")) + copies.mapIndexed { i, id ->
        id to (MyWidgets.linkOf(this, id)?.let { MyWidgets.get(this, it)?.name } ?: I18n.tr(this, "Copia {}").replace("{}", (i + 1).toString())) }).forEach { (id, label) ->
        chips.addView((if (id == lookCopy) ui.primary(label) else ui.secondary(label)).apply {
            isSelected = id == lookCopy
            setOnClickListener { val d = MyWidgets.linkOf(this@copyChips, id); if (d != null) openDesign(d) else lookCopy = id }
        }, LinearLayout.LayoutParams(-2, ui.dp(40)).apply { marginEnd = ui.dp(8) })
    }
    return android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) }
}

/** Las plantillas dibujadas de verdad, con tus datos: se ve cómo queda antes de elegir. */
private fun MainActivity.templateSheet(pick: (MutableList<Layer>) -> Unit) {
    val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    var dialog: android.app.Dialog? = null
    val ctx = this
    // Con la forma del widget que está puesto (una plantilla ancha no es igual en uno cuadrado)
    val ref = refCopy(Kit.ids(this, CustomWidget::class.java))?.let { Kit.size(this, android.appwidget.AppWidgetManager.getInstance(this), it, 290, 140) }
    val wDp = ref?.wDp ?: 290; val hDp = ref?.hDp ?: 140
    val size = Kit.Size(wDp, hDp, ui.dp(wDp), ui.dp(hDp))
    Layers.PRESETS.forEachIndexed { i, (name, _) ->
        val img = android.widget.ImageView(this).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; scaleType = android.widget.ImageView.ScaleType.FIT_CENTER }
        list.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true; isFocusable = true; contentDescription = I18n.tr(ctx, name)
            addView(android.widget.FrameLayout(ctx).apply {
                rounded(18); background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFF23324F.toInt(), 0xFF4A3A63.toInt(), 0xFF1C2A3C.toInt()))
                addView(img, android.widget.FrameLayout.LayoutParams(-1, ui.dp(146), Gravity.CENTER))
            }, LinearLayout.LayoutParams(-1, ui.dp(158)))
            addView(ui.text(name, ui.condSemi, 16f, Ui.HEAD).apply { setPadding(ui.dp(4), ui.dp(6), 0, ui.dp(14)) })
            setOnClickListener { tick(); dialog?.dismiss(); pick(Layers.preset(i, wDp, hDp)) }
        }, LinearLayout.LayoutParams(-1, -2))
        io.execute {
            val b = try { CustomWidget.draw(this, size, Layers.preset(i, wDp, hDp), Player.nowTrack(this), Player.playingNow(this)) } catch (e: Throwable) { ErrorLog.quiet(e, "templateSheet"); null }
            onUi { b?.let { img.setImageBitmap(it) } }
        }
    }
    dialog = ui.sheet("Plantillas", message = I18n.tr(this, "Reemplaza las capas por las de la plantilla; después puedes cambiar cada una."), content = list)
}

/** Ajustes de una capa: chips por opción y tamaño con − y +. */
private fun MainActivity.layerSettings(l: Layer, doc: MutableList<Layer>, save: (MutableList<Layer>) -> Unit): View {
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(ui.dp(12), ui.dp(4), ui.dp(12), ui.dp(8))
    }
    fun group(label: String, opts: List<Pair<String, Boolean>>, pick: (Int) -> Unit) {
        box.addView(ui.label(label), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(4) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        opts.forEachIndexed { i, (name, on) ->
            val t = I18n.tr(this, name)
            row.addView((if (on) ui.primary(t) else ui.secondary(t)).apply {
                isSelected = on; setOnClickListener { pick(i); save(doc) }
            }, LinearLayout.LayoutParams(-2, ui.dp(44)).apply { marginEnd = ui.dp(8) })
        }
        // Una fila que se desliza de lado si no cabe (los datos son 7)
        box.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
    }
    fun colors() = group("COLOR", Layers.COLORS.map { it.value to (l.color == it.key) }) { l.color = Layers.COLORS.keys.elementAt(it) }
    // Cómo se ve su dato: cada forma, dibujada
    if (LayerForms.of(l).size > 1) {
        box.addView(ui.label("CÓMO SE VE"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(6) })
        box.addView(formGallery(l) { f ->
            fun put(photo: String) { val i = doc.indexOf(l); val old = l.photo; if (i >= 0) doc[i] = LayerForms.change(l, f, photo); save(doc)
                if (old.isNotBlank() && old != photo && !Layers.inUse(this, old)) LayerImages.delete(this, old) }
            if (f.form == "photo") pickLayerImage { put(it) } else put("")
        }, LinearLayout.LayoutParams(-1, -2))
    }
    when (l.kind) {
        "ring" -> {
            if (l.form == "photo") {
                box.addView(ui.note("Tu imagen se ve apagada y se llena de color según la carga. Toca «Tu imagen» para cambiarla."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
                group("FORMA", listOf("Redondeada" to (l.shape != "circle"), "Círculo" to (l.shape == "circle"))) { l.shape = if (it == 1) "circle" else "round" }
            }
            group("COLOR", listOf("Según la carga" to (l.color == LayerForms.CHARGE)) + Layers.COLORS.map { it.value to (l.color == it.key) }) { l.color = if (it == 0) LayerForms.CHARGE else Layers.COLORS.keys.elementAt(it - 1) }
            sizeRow(box, l.size, 15, 95, 5) { l.size = it; save(doc) }
        }
        "sky", "cal" -> { colors(); sizeRow(box, l.size, 20, 95, 5) { l.size = it; save(doc) } }
        "analog" -> { colors(); sizeRow(box, l.size, 30, 95, 5) { l.size = it; save(doc) } }
        "shape" -> {
            group("FORMA", Layers.SHAPES.map { it.value to (l.shape == it.key) }) { l.shape = Layers.SHAPES.keys.elementAt(it) }
            colors()
            group("INTENSIDAD", listOf("Suave", "Media", "Fuerte").mapIndexed { i, n -> n to (l.level == i) }) { l.level = it }
            sizeRow(box, l.size, 15, 160, 5) { l.size = it; save(doc) }
        }
        "apps" -> {
            box.addView(ui.note("Elige hasta 4 apps solo para este widget. Toca un ícono en el widget para abrirla."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
            box.addView(ui.secondary("Elegir las apps").apply { setOnClickListener { pickAppSet("custom", lookCopy.takeIf { it >= 0 || MyWidgets.isDesign(it) }) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
            sizeRow(box, l.size, 20, 56, 2) { l.size = it; save(doc) }
        }
        "text" -> {
            group("DATO", Layers.DATA.map { Layers.DATA_NAME.getValue(it) to (l.data == it) }) { l.data = Layers.DATA[it]; l.form = "" }
            if (l.data == "free") box.addView(ui.secondary(I18n.tr(this, "Escribir el texto")).apply {
                setOnClickListener {
                    val field = ui.edit().apply {
                        setText(l.text); setSelection(l.text.length); textSize = 18f; isSingleLine = true
                        hint = I18n.tr(this@layerSettings, "Texto")
                        filters = arrayOf(android.text.InputFilter.LengthFilter(40))
                    }
                    ui.sheet("Tu texto", content = ui.boxed(field, counter = 40), actions = listOf("Listo" to { l.text = field.text.toString().trim(); save(doc) }))
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
            group("PESO", listOf("Normal" to !l.bold, "Negrita" to l.bold)) { l.bold = it == 1 }
            group("ALINEACIÓN", listOf("Automática", "Izquierda", "Centro", "Derecha").mapIndexed { i, n -> n to (l.align == Layers.ALIGNS[i]) }) { l.align = Layers.ALIGNS[it] }
            colors()
            sizeRow(box, l.size, 8, Layers.TEXT_MAX, 0) { l.size = it; save(doc) }
        }
        "glass" -> group("INTENSIDAD", listOf("Sutil", "Marcado", "Extremo").mapIndexed { i, n -> n to (l.level == i) }) { l.level = it }
        "cover" -> group("FORMA", listOf("Redondeada" to (l.shape == "round"), "Círculo" to (l.shape == "circle"))) { l.shape = if (it == 1) "circle" else "round" }
        "progress" -> group("COLOR", listOf("Color de la carátula" to (l.color != "ice"), "Plateado hielo" to (l.color == "ice"))) { l.color = if (it == 1) "ice" else "cover" }
        "buttons" -> group("ESTILO", listOf("Píldoras" to (l.style != "icons"), "Solo íconos" to (l.style == "icons"))) { l.style = if (it == 1) "icons" else "pills" }
        "drop" -> sizeRow(box, l.size, 8, 26) { l.size = it; save(doc) }
        "image" -> {
            box.addView(ui.secondary(I18n.tr(this, "Cambiar imagen")).apply {
                setOnClickListener { pickLayerImage { name -> val old = l.text; l.text = name; save(doc); if (old.isNotBlank() && !Layers.inUse(this@layerSettings, old)) LayerImages.delete(this@layerSettings, old) } }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
            group("USO", listOf("Fondo" to (l.shape != "cover"), "En lugar de la carátula" to (l.shape == "cover"))) { l.shape = if (it == 1) "cover" else "back" }
            if (l.shape != "cover") group("OSCURECER", listOf("Poco", "Medio", "Mucho").mapIndexed { i, n -> n to (l.level == i) }) { l.level = it }
            box.addView(ui.note("La imagen se queda en este teléfono: no viaja en el código para compartir."),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        }
    }
    // Posición: automática (en la columna) o libre (arrastrando un punto sobre la vista previa)
    if (l.kind in Layers.ALWAYS_FREE) {
        box.addView(ui.label("POSICIÓN"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(4) })
        box.addView(posPad(l, doc, save), LinearLayout.LayoutParams(-1, -2))
    } else if (l.kind in Layers.MOVABLE) {
        group("POSICIÓN", listOf("Automática" to !l.free, "Libre" to l.free)) {
            if (it == 1 && !l.free) { l.x = 0.5f; l.y = 0.5f } else if (it == 0) { l.x = -1f; l.y = -1f }
        }
        if (l.free) box.addView(posPad(l, doc, save), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    }
    // Los textos agregados se pueden quitar; las capas base solo se ocultan
    if (l.kind == "text" || l.kind in Layers.ALWAYS_FREE || l.id.startsWith("x")) box.addView(ui.secondary("Quitar esta capa").apply {
        setOnClickListener {
            doc.remove(l); layerSel = null; save(doc)
            if (l.photo.isNotBlank() && !Layers.inUse(this@layerSettings, l.photo)) LayerImages.delete(this@layerSettings, l.photo)
        }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return box
}

private fun MainActivity.sizeRow(box: LinearLayout, value: Int, min: Int, max: Int, step: Int = 1, set: (Int) -> Unit) {
    // Paso 0: de a poco en las letras chicas y más rápido en las grandes
    fun by(v: Int) = if (step > 0) step else if (v < 20) 1 else if (v < 40) 2 else 5
    box.addView(ui.label("TAMAÑO"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(4) })
    box.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(ui.secondary("−").apply { contentDescription = I18n.tr(this@sizeRow, "Más pequeño"); setOnClickListener { set((value - by(value - 1)).coerceAtLeast(min)) } },
            LinearLayout.LayoutParams(ui.dp(56), ui.dp(48)))
        addView(ui.text("$value", ui.condSemi, 17f, Ui.HEAD).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(ui.secondary("+").apply { contentDescription = I18n.tr(this@sizeRow, "Más grande"); setOnClickListener { set((value + by(value)).coerceAtMost(max)) } },
            LinearLayout.LayoutParams(ui.dp(56), ui.dp(48)))
    })
}

/** Abre el selector de fotos del sistema (sin pedir permisos) y guarda una copia reducida. */
internal fun MainActivity.pickLayerImage(done: (String) -> Unit) {
    onLayerImage = { uri ->
        val name = LayerImages.save(this, uri)
        if (name != null) done(name) else toast("No se pudo leer esa imagen")
    }
    layerImage.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
}

/**
 * Panel de posición: la vista previa del widget con un punto que se arrastra; al soltar se guarda.
 * Debajo, flechas para ajustes finos (y para TalkBack).
 */
private fun MainActivity.posPad(l: Layer, doc: MutableList<Layer>, save: (MutableList<Layer>) -> Unit): View {
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val mgr = android.appwidget.AppWidgetManager.getInstance(this)
    val ids = Kit.ids(this, CustomWidget::class.java)
    val ref = refCopy(ids)?.let { Kit.size(this, mgr, it, 290, 140) }
    val wDp = ref?.wDp ?: 290; val hDp = ref?.hDp ?: 140
    val bw = ui.dp(300); val bh = (bw * hDp / wDp.toFloat()).toInt().coerceIn(ui.dp(90), ui.dp(340))
    val bg = try { CustomWidget.draw(this, Kit.Size(wDp, hDp, bw, bh), doc, Player.nowTrack(this), Player.playingNow(this), mine = CustomWidget.myApps(this, lookCopy)) }
        catch (e: Exception) { ErrorLog.quiet(e, "posPad"); null }
    val pad = PosPad(this, bg, l.x, l.y, Layers.name(this, l)) { fx, fy -> l.x = fx; l.y = fy; save(doc) }
    col.addView(pad, LinearLayout.LayoutParams(-1, -2))
    col.addView(ui.note("Arrastra el punto adonde quieras la capa."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    val arrows = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
    listOf(Triple("←", "Mover a la izquierda", -0.03f to 0f), Triple("→", "Mover a la derecha", 0.03f to 0f),
        Triple("↑", "Mover arriba", 0f to -0.05f), Triple("↓", "Mover abajo", 0f to 0.05f)).forEach { (g, d, delta) ->
        arrows.addView(ui.secondary(g).apply {
            contentDescription = I18n.tr(this@posPad, d)
            setOnClickListener { l.x = (l.x + delta.first).coerceIn(0f, 1f); l.y = (l.y + delta.second).coerceIn(0f, 1f); save(doc) }
        }, LinearLayout.LayoutParams(ui.dp(56), ui.dp(48)).apply { marginEnd = ui.dp(8) })
    }
    col.addView(arrows, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    return col
}

private class PosPad(ctx: android.content.Context, val bg: android.graphics.Bitmap?, var fx: Float, var fy: Float, name: String,
                     val done: (Float, Float) -> Unit) : View(ctx) {
    private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val bp = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    private val r = android.graphics.RectF()
    private val aspect = bg?.let { it.height / it.width.toFloat() } ?: 0.48f
    init {
        contentDescription = I18n.tr(ctx, "Posición de {}").replace("{}", name)
        isClickable = true
    }
    override fun onMeasure(w: Int, h: Int) {
        val W = MeasureSpec.getSize(w); setMeasuredDimension(W, (W * aspect).toInt())
    }
    override fun onDraw(c: android.graphics.Canvas) {
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        if (bg != null) c.drawBitmap(bg, null, r, bp)
        else { p.color = 0x33FFFFFF; c.drawRoundRect(r, r.height() * 0.14f, r.height() * 0.14f, p) }
        // Guías al centro, para alinear
        p.color = 0x40FFFFFF; p.strokeWidth = 2f
        c.drawLine(r.centerX(), 0f, r.centerX(), r.bottom, p); c.drawLine(0f, r.centerY(), r.right, r.centerY(), p)
        val x = fx * width; val y = fy * height; val rad = resources.displayMetrics.density * 11
        p.color = 0x66000000; c.drawCircle(x, y, rad + 3, p)
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(x, y, rad, p)
        p.color = 0xFF3D7BD9.toInt(); c.drawCircle(x, y, rad * 0.5f, p)
    }
    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        when (e.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                fx = (e.x / width).coerceIn(0f, 1f); fy = (e.y / height).coerceIn(0f, 1f)
                // Imán suave al centro
                if (kotlin.math.abs(fx - 0.5f) < 0.025f) fx = 0.5f
                if (kotlin.math.abs(fy - 0.5f) < 0.04f) fy = 0.5f
                invalidate()
            }
            android.view.MotionEvent.ACTION_UP -> { performClick(); done(fx, fy) }
            android.view.MotionEvent.ACTION_CANCEL -> {}
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
