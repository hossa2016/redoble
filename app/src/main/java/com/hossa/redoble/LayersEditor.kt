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
    if (lookCopy !in copies) lookCopy = -1
    val c: Int? = lookCopy.takeIf { it >= 0 }
    val doc = Layers.load(this, c)
    card.addView(ui.sectionTitle("Capas", if (Layers.custom(this, c)) "A tu gusto" else "Plantilla"))
    card.addView(ui.note("Toca una capa para cambiarla. El ojo la oculta y la flecha la sube: los textos se ordenan como en esta lista."))

    // Varias copias: a cuál aplicar
    if (copies.size > 1) {
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        (listOf(-1 to I18n.tr(this, "Todas")) + copies.mapIndexed { i, id -> id to I18n.tr(this, "Copia {}").replace("{}", (i + 1).toString()) }).forEach { (id, label) ->
            chips.addView((if (id == lookCopy) ui.primary(label) else ui.secondary(label)).apply {
                isSelected = id == lookCopy
                setOnClickListener { lookCopy = id; layerSel = null; refreshCard(card) }
            }, LinearLayout.LayoutParams(-2, ui.dp(40)).apply { marginEnd = ui.dp(8) })
        }
        card.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    }

    fun save(list: List<Layer>) {
        Layers.save(this, list, c)
        previewCache.remove("custom")
        try { CustomWidget.updateAll(this) } catch (e: Exception) { ErrorLog.quiet(e, "LayersEditor.save") }
        build()   // la ficha entera: así también se redibuja la vista previa de arriba
    }

    // La lista
    doc.forEachIndexed { i, l ->
        val name = Layers.name(this, l)
        val sub = if (!l.visible) I18n.tr(this, "Oculta") else when (l.kind) {
            "text" -> if (l.data == "free") "«${l.text.ifBlank { I18n.tr(this, "Buen día") }}»" else I18n.tr(this, "Texto")
            "glass" -> I18n.tr(this, listOf("Sutil", "Marcado", "Extremo")[l.level])
            "cover" -> I18n.tr(this, if (l.shape == "circle") "Círculo" else "Redondeada")
            "progress" -> I18n.tr(this, if (l.color == "ice") "Plateado hielo" else "Color de la carátula")
            "buttons" -> I18n.tr(this, if (l.style == "icons") "Solo íconos" else "Píldoras")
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
            setOnClickListener { layerSel = if (on) null else l.id; refreshCard(card) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        fun icon(glyph: String, desc: String, act: () -> Unit) = ui.text(glyph, ui.condSemi, 18f, Ui.HEAD).apply {
            gravity = Gravity.CENTER; isClickable = true; contentDescription = desc; background = ui.rowBg(false)
            setOnClickListener { act() }
        }
        if (i > 0) row.addView(icon("↑", I18n.tr(this, "Subir {}").replace("{}", name)) {
            val n = doc.toMutableList(); val t = n[i - 1]; n[i - 1] = n[i]; n[i] = t; save(n)
        }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
        row.addView(icon(if (l.visible) "◉" else "○", I18n.tr(this, if (l.visible) "Ocultar {}" else "Mostrar {}").replace("{}", name)) {
            l.visible = !l.visible; save(doc)
        }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })

        // Ajustes de la capa elegida, justo debajo
        if (on) card.addView(layerSettings(l, doc) { save(it) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4); bottomMargin = ui.dp(6) })
    }

    // Agregar
    if (doc.size < Layers.MAX_LAYERS) card.addView(ui.secondary("+ Agregar capa").apply {
        setOnClickListener {
            val opts = listOf("time", "date", "battery", "weather", "song", "artist", "free")
            val missing = listOf("image", "cover", "progress", "buttons", "drop", "glass").filter { k -> doc.none { it.kind == k } }
            val labels = opts.map { I18n.tr(this@layersPlate, Layers.DATA_NAME.getValue(it)) } + missing.map { I18n.tr(this@layersPlate, Layers.KIND_NAME.getValue(it)) }
            ui.sheet("Agregar capa", items = labels, onItem = { idx ->
                val n = doc.toMutableList()
                val id = "x" + System.currentTimeMillis().toString(36).takeLast(6)
                if (idx < opts.size) {
                    val d = opts[idx]
                    n += Layer(id, "text", data = d, size = if (d == "time") 24 else 13, bold = d == "time", text = if (d == "free") I18n.tr(this@layersPlate, "Buen día") else "")
                } else if (missing[idx - opts.size] == "image") {
                    // Primero se elige la foto; la capa se agrega debajo del vidrio (se dibuja de fondo)
                    pickLayerImage { name -> n.add(minOf(1, n.size), Layer(id, "image", text = name, shape = "back", level = 1)); layerSel = id; save(n) }
                    return@sheet
                } else n += Layers.template().first { it.kind == missing[idx - opts.size] }
                layerSel = n.last().id; save(n)
            })
        }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    if (Layers.custom(this, c)) card.addView(ui.secondary(if (c != null) "Igual que las demás" else "Volver a la plantilla").apply {
        setOnClickListener { Layers.reset(this@layersPlate, c); layerSel = null; previewCache.remove("custom"); try { CustomWidget.updateAll(this@layersPlate) } catch (e: Exception) { ErrorLog.quiet(e, "LayersEditor.reset") }; build() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    if (doc.any { it.visible && it.kind == "text" && it.data == "time" } && !LiveService.running)
        card.addView(ui.note("Para que la hora avance sola, activa «Hora y batería en vivo» en Ajustes › Batería."),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return card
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
    when (l.kind) {
        "text" -> {
            group("DATO", Layers.DATA.map { Layers.DATA_NAME.getValue(it) to (l.data == it) }) { l.data = Layers.DATA[it] }
            if (l.data == "free") box.addView(ui.secondary(I18n.tr(this, "Escribir el texto")).apply {
                setOnClickListener {
                    val field = android.widget.EditText(this@layerSettings).apply {
                        setText(l.text); setSelection(l.text.length); setTextColor(Ui.HEAD); typeface = ui.cond; textSize = 18f
                        background = ui.field(); setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12)); isSingleLine = true
                        filters = arrayOf(android.text.InputFilter.LengthFilter(40))
                    }
                    ui.sheet("Tu texto", content = field, actions = listOf("Listo" to { l.text = field.text.toString().trim(); save(doc) }))
                }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
            group("PESO", listOf("Normal" to !l.bold, "Negrita" to l.bold)) { l.bold = it == 1 }
            group("COLOR", listOf("Blanco" to (l.color == "white"), "Hielo" to (l.color == "ice"), "Carátula" to (l.color == "cover"))) { l.color = listOf("white", "ice", "cover")[it] }
            sizeRow(box, l.size, 8, 34) { l.size = it; save(doc) }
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
    // Los textos agregados se pueden quitar; las capas base solo se ocultan
    if (l.kind == "text" || l.id.startsWith("x")) box.addView(ui.secondary("Quitar esta capa").apply {
        setOnClickListener {
            doc.remove(l); layerSel = null; save(doc)
            if (l.kind == "image" && !Layers.inUse(this@layerSettings, l.text)) LayerImages.delete(this@layerSettings, l.text)
        }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return box
}

private fun MainActivity.sizeRow(box: LinearLayout, value: Int, min: Int, max: Int, set: (Int) -> Unit) {
    box.addView(ui.label("TAMAÑO"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(4) })
    box.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        addView(ui.secondary("−").apply { contentDescription = I18n.tr(this@sizeRow, "Más pequeño"); setOnClickListener { set((value - 1).coerceAtLeast(min)) } },
            LinearLayout.LayoutParams(ui.dp(56), ui.dp(48)))
        addView(ui.text("$value", ui.condSemi, 17f, Ui.HEAD).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(ui.secondary("+").apply { contentDescription = I18n.tr(this@sizeRow, "Más grande"); setOnClickListener { set((value + 1).coerceAtMost(max)) } },
            LinearLayout.LayoutParams(ui.dp(56), ui.dp(48)))
    })
}

/** Abre el selector de fotos del sistema (sin pedir permisos) y guarda una copia reducida. */
private fun MainActivity.pickLayerImage(done: (String) -> Unit) {
    onLayerImage = { uri ->
        val name = LayerImages.save(this, uri)
        if (name != null) done(name) else toast("No se pudo leer esa imagen")
    }
    layerImage.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
}
