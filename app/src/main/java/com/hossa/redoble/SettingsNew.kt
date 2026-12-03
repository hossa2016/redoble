package com.hossa.redoble

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar

// Ajustes de lo nuevo en la 18: Cartel, extras de los widgets, Profundidad, íconos del
// teléfono, botones del centro de control y el panel propio.

private fun MainActivity.field(value: String, hint: String): EditText = EditText(this).apply {
    setText(value); this.hint = I18n.tr(this@field, hint); setSingleLine()
    filters = arrayOf(android.text.InputFilter.LengthFilter(40))
    setTextColor(if (Ui.light) 0xFF1C1A17.toInt() else 0xFFF2ECE4.toInt()); setHintTextColor(Ui.DIM)
    background = ui.field(); setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10)); textSize = 16f
}

/** Cartel · Próximo show: escribirlo a mano o tomarlo de la agenda. */
internal fun MainActivity.posterPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Cartel · Próximo show"))
    card.addView(ui.note("La cuenta regresiva del widget Cartel.",
        "Escribe tu próximo concierto, viaje o fecha especial. Si activas la agenda, también usa eventos que digan " +
        "«concierto», «festival», «show», «toque» o «tour». Se muestra el más cercano."))
    val now = Poster.next(this)
    card.addView(ui.text(now?.let { "${it.title} · " + java.text.SimpleDateFormat("EEE d MMM", I18n.locale(this)).format(java.util.Date(it.at)) +
        " · " + Poster.countdown(this, Poster.daysTo(it.at)).lowercase(I18n.locale(this)) } ?: I18n.tr(this, "Sin show por ahora"),
        ui.condSemi, 16f, if (now != null) ui.accentText else Ui.DIM),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(8) })
    val title = field(Prefs.posterTitle(this), "Banda, festival o plan")
    val place = field(Prefs.posterPlace(this), "Lugar (opcional)")
    card.addView(title, LinearLayout.LayoutParams(-1, -2))
    card.addView(place, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    var at = Prefs.posterAt(this).takeIf { it > System.currentTimeMillis() - 86_400_000L } ?: 0L
    val dateBtn = ui.secondary(if (at > 0) java.text.SimpleDateFormat("EEE d MMM · h:mm a", I18n.locale(this)).format(java.util.Date(at)) else I18n.tr(this, "Elegir fecha y hora"))
    dateBtn.setOnClickListener {
        val cal = java.util.Calendar.getInstance().apply { if (at > 0) timeInMillis = at }
        android.app.DatePickerDialog(this, pickerTheme(), { _, y, m, d ->
            android.app.TimePickerDialog(this, pickerTheme(), { _, hh, mm ->
                cal.set(y, m, d, hh, mm, 0); at = cal.timeInMillis
                dateBtn.text = java.text.SimpleDateFormat("EEE d MMM · h:mm a", I18n.locale(this)).format(java.util.Date(at))
                if (title.text.isNotBlank()) {
                    Prefs.setPosterShow(this, title.text.toString(), place.text.toString(), at)
                    PosterWidget.updateAll(this); SmartWidget.updateAll(this); toast("Listo: está en el Cartel"); refreshCard(card)
                }
            }, cal.get(java.util.Calendar.HOUR_OF_DAY).takeIf { at > 0 } ?: 20, cal.get(java.util.Calendar.MINUTE).takeIf { at > 0 } ?: 0,
                android.text.format.DateFormat.is24HourFormat(this)).show()
        }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000
        }.show()
    }
    card.addView(dateBtn, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(8) })
    val save = ui.primary("Guardar en el Cartel")
    val watcher = object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(e: android.text.Editable?) {
            val dirty = title.text.toString().trim() != Prefs.posterTitle(this@posterPlate) || place.text.toString().trim() != Prefs.posterPlace(this@posterPlate)
            save.text = I18n.tr(this@posterPlate, if (dirty) "Guardar cambios" else "Guardar en el Cartel")
        }
    }
    title.addTextChangedListener(watcher); place.addTextChangedListener(watcher)
    save.setOnClickListener {
        if (title.text.isBlank() || at <= 0) { toast("Escribe el nombre y elige la fecha"); return@setOnClickListener }
        Prefs.setPosterShow(this, title.text.toString(), place.text.toString(), at)
        PosterWidget.updateAll(this); SmartWidget.updateAll(this); toast("Listo: está en el Cartel"); refreshCard(card)
    }
    card.addView(save, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(10) })
    if (Prefs.posterAt(this) > 0) card.addView(ui.textButton("Quitar el show escrito").apply {
        setOnClickListener { Prefs.setPosterShow(this@posterPlate, "", "", 0L); PosterWidget.updateAll(this@posterPlate); refreshCard(card) }
    }, LinearLayout.LayoutParams(-1, ui.dp(48)))
    card.addView(switchRow("Buscar también en mi agenda", Prefs.posterCalendar(this) && Extras.hasCalendar(this)) { on ->
        Prefs.setPosterCalendar(this, on)
        if (on && !Extras.hasCalendar(this)) askCalendar { ok -> if (!ok) Prefs.setPosterCalendar(this, false) }
        else { PosterWidget.updateAll(this); refreshCard(card) }
    })
    return card
}

/** Extras de los widgets nuevos: batería de audífonos y canciones guardadas con BOOST. */
internal fun MainActivity.newExtrasPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Audífonos y canciones guardadas"))
    card.addView(switchRow("Batería de tus audífonos", Prefs.btBattery(this) && BtBattery.hasPermission(this)) { on ->
        Prefs.setBtBattery(this, on)
        if (on && !BtBattery.hasPermission(this) && Build.VERSION.SDK_INT >= 31) btPerm.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
        else { HeadlineWidget.updateAll(this); refreshCard(card) }
    })
    val devs = if (Prefs.btBattery(this)) BtBattery.all(this) else emptyList()
    card.addView(ui.note(if (devs.isEmpty()) "Se ve en el Titular y en el panel cuando unos audífonos conectados informan su batería."
        else devs.joinToString("  ·  ") { "${it.first} ${it.second} %" }, sp = 14f))
    val liked = Prefs.liked(this)
    val row = ui.actionRow("Canciones guardadas (pedal BOOST)", R.drawable.ic_music,
        if (liked.isEmpty()) I18n.tr(this, "Pisa BOOST en la Pedalera para guardar la que suena") else I18n.tr(this, "{} canciones").replace("{}", liked.size.toString()))
    row.setOnClickListener {
        if (liked.isEmpty()) return@setOnClickListener
        val text = liked.joinToString("\n") { it.replace("|", " — ") }
        ui.sheet("Canciones guardadas", text, actions = listOf(
            "Compartir la lista" to {
                try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), I18n.tr(this, "Compartir"))) } catch (e: Exception) { }
            },
            "Borrar la lista" to { Prefs.setLiked(this, emptyList()); PedalWidget.updateAll(this); refreshCard(card) }), dismissLabel = "Listo")
    }
    card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    return card
}

/** Fondo Profundidad: la hora detrás del sujeto de una foto. */
internal fun MainActivity.depthPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Profundidad"))
    card.addView(ui.note("La hora detrás de la persona o el objeto de tu foto.",
        "Elige una foto con un sujeto claro (una persona, una montaña, una guitarra). Prisma lo recorta en tu teléfono, " +
        "sin subir nada, y pone la hora entre el fondo y el sujeto. Es un fondo de pantalla propio: se redibuja una vez " +
        "por minuto solo mientras lo ves. La primera vez, Google Play puede tardar un minuto en bajar el recorte."))
    if (DepthStore.ready(this)) {
        val img = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = I18n.tr(this@depthPlate, "Vista previa de Profundidad")
            background = ui.rect(Color.BLACK, 14f); clipToOutline = true
        }
        card.addView(img, LinearLayout.LayoutParams(ui.dp(190), ui.dp(410)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = ui.dp(10) })
        io.execute { val b = try { DepthArt.preview(this, 360, 780) } catch (e: Exception) { null }; onUi { b?.let { img.setImageBitmap(it) } } }
        if (!DepthStore.hasSubject(this)) card.addView(ui.note("No se pudo recortar el sujeto de esta foto: la hora va encima. Prueba otra foto o espera a que Google Play baje el recorte.",
            color = Ui.ALERT, sp = 14f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    }
    busyRow("depth") { depthPick.launch(androidx.activity.result.PickVisualMediaRequest(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }?.let { card.addView(it) }
    val pick = if (DepthStore.ready(this)) ui.secondary("Cambiar la foto") else ui.primary("Elegir una foto")
    pick.isEnabled = busy["depth"] == null
    pick.setOnClickListener { depthPick.launch(androidx.activity.result.PickVisualMediaRequest(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    card.addView(pick, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(12) })
    if (!DepthStore.ready(this)) return card
    val apply = ui.primary("Aplicar como fondo")
    apply.setOnClickListener { launchDepthWallpaper() }
    card.addView(apply, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(8) })
    card.addView(ui.actionRow(I18n.tr(this, "Letra: {}").replace("{}", I18n.tr(this, DepthArt.FONTS.firstOrNull { it.first == Prefs.depthFont(this) }?.second ?: "Anton")),
        R.drawable.ic_edit).apply {
        setOnClickListener { ui.sheet("Letra de la hora", items = DepthArt.FONTS.map { it.second }, onItem = { i ->
            Prefs.setDepthFont(this@depthPlate, DepthArt.FONTS[i].first); refreshCard(card) }) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(ui.segmented(DepthArt.COLORS, Prefs.depthColor(this)) { Prefs.setDepthColor(this, it); refreshCard(card) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(switchRow("Fecha encima de la hora", Prefs.depthDate(this)) { Prefs.setDepthDate(this, it); refreshCard(card) })
    card.addView(switchRow("Altura automática", Prefs.depthY(this) < 0) { on ->
        Prefs.setDepthY(this, if (on) -1 else DepthStore.autoY(this)); refreshCard(card)
    })
    if (Prefs.depthY(this) >= 0) card.addView(sliderRow("Altura de la hora", Prefs.depthY(this).coerceIn(0, 50), 50, "%") { v, done ->
        if (done) { Prefs.setDepthY(this, v); refreshCard(card) }
    })
    return card
}

internal fun MainActivity.launchDepthWallpaper() {
    val intent = Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, DepthWallpaper::class.java))
    try { startActivity(intent) } catch (e: Exception) {
        try { startActivity(Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } catch (e2: Exception) { toast("Tu teléfono no permite fondos animados") }
    }
}

/** Íconos de todo el teléfono como tema de Xiaomi (.mtz): guía en 3 pasos con su estado. */
internal fun MainActivity.phoneIconsPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Íconos del teléfono", I18n.tr(this, "Experimental")))
    card.addView(ui.note("Un tema de íconos de Xiaomi con el estilo de arriba. Puede no funcionar en todas las versiones de HyperOS."))
    val last = MtzExport.lastFile(this)
    fun step(n: Int, title: String, sub: String?, done: Boolean) = card.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, ui.dp(10), 0, ui.dp(4))
        addView(ui.text(if (done) "✓" else "$n", ui.condSemi, 15f, if (done) Ui.OK else ui.accentText).apply {
            gravity = Gravity.CENTER; background = ui.oval(Color.TRANSPARENT, if (done) Ui.OK else ui.accentLine, 1f)
        }, LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)))
        addView(LinearLayout(this@phoneIconsPlate).apply {
            orientation = LinearLayout.VERTICAL; setPadding(ui.dp(12), 0, 0, 0)
            addView(ui.text(title, ui.condSemi, 17f, Ui.HEAD))
            if (sub != null) addView(ui.text(sub, ui.cond, 15f, Ui.MUTED))
        }, LinearLayout.LayoutParams(0, -2, 1f))
    })
    step(1, I18n.tr(this, "Crear con el estilo {}").replace("{}", I18n.tr(this, IconStyles.name(Prefs.iconMode(this)))), null, last != null)
    val makeIt = {
        busy["mtz"] = I18n.tr(this, "Dibujando los íconos…"); failed.remove("mtz"); refreshCard(card)
        io.execute {
            val f = try { MtzExport.build(this) } catch (e: Exception) { ErrorLog.soft(this, e, "mtz"); null }
            val saved = f?.let { MtzExport.toDownloads(this, it) }
            onUi {
                busy.remove("mtz")
                if (f == null) failed["mtz"] = I18n.tr(this, "No se pudo crear el tema.")
                else { MtzExport.remember(this, f, saved); MtzExport.tryApply(this, saved) }
                refreshCard(card)
            }
        }
    }
    busyRow("mtz") { makeIt() }?.let { card.addView(it) }
    card.addView((if (last == null) ui.primary("Crear tema de íconos") else ui.secondary("Crearlo de nuevo")).apply {
        isEnabled = busy["mtz"] == null; setOnClickListener { makeIt() }
    }, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(8) })
    step(2, "Guardado en tu teléfono", last?.let { I18n.tr(this, "Descargas › Prisma › {}").replace("{}", it.second) } ?: "Descargas › Prisma", last != null)
    if (last != null) card.addView(ui.textButton("Copiar la ruta").apply {
        setOnClickListener {
            (getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                ?.setPrimaryClip(android.content.ClipData.newPlainText("mtz", last.first))
            toast("Ruta copiada")
        }
    }, LinearLayout.LayoutParams(-2, ui.dp(48)))
    step(3, "Aplicar", "Con la app Temas de Xiaomi", false)
    if (last != null) {
        card.addView(ui.primary("Abrir Temas").apply { setOnClickListener { MtzExport.tryApply(this@phoneIconsPlate, last.first) } },
            LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(8) })
        card.addView(ui.textButton("Si no se aplica: cómo importarlo").apply { setOnClickListener {
            ui.sheet("Importar el tema",
                "1. Abre Temas › Mi cuenta (abajo a la derecha) › Temas.\n" +
                "2. Baja hasta el final: si aparece «Importar», elige el archivo de Descargas › Prisma y aplícalo.\n" +
                "3. En la versión global de HyperOS suele no estar: usa una app de temas MTZ de la Play Store (por ejemplo, un «Theme Editor» para HyperOS).\n\n" +
                "Si nada funciona, los estilos de íconos se siguen viendo en tus widgets de Prisma.",
                actions = listOf("Compartir el archivo" to { MtzExport.share(this@phoneIconsPlate) }), dismissLabel = "Listo")
        } }, LinearLayout.LayoutParams(-2, ui.dp(48)))
    }
    return card
}

/** Dibujo pequeño de cómo se ve el panel, antes de encenderlo. */
internal fun MainActivity.panelMock(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = ui.rect(Color.parseColor("#0A0908"), 16f, Ui.veil(0x1A), 1f)
    setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    addView(ui.text("9:41  ·  mié 3 dic", ui.condSemi, 20f, Color.parseColor("#F5F2EC")))
    addView(LinearLayout(this@panelMock).apply {
        orientation = LinearLayout.HORIZONTAL; setPadding(0, ui.dp(8), 0, ui.dp(8))
        listOf("◠", "⇅", "ᛒ", "✦").forEach { g -> addView(ui.text(g, ui.cond, 16f, Color.parseColor("#F5F2EC")).apply {
            gravity = Gravity.CENTER; background = ui.oval(Color.parseColor("#33FFFFFF")) }, LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)).apply { marginEnd = ui.dp(8) }) }
    })
    addView(ui.text("♪  Sonnet · The Verve", ui.cond, 15f, Color.parseColor("#B9B2A7")))
    addView(ui.text("WhatsApp · 3   ·   Mensajes · 2", ui.cond, 15f, Color.parseColor("#B9B2A7")))
}

/** Botones de Prisma para el centro de control. */
internal fun MainActivity.tilesPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Botones del centro de control"))
    card.addView(ui.note("Prisma en tu panel de accesos rápidos.",
        "Desliza el centro de control, toca el lápiz (Editar) y arrastra los botones de Prisma. En Android 13 o más nuevo, " +
        "también puedes agregarlos desde aquí."))
    Tiles.ALL.forEach { (cls, name, icon) ->
        val row = ui.actionRow(name, icon, if (Build.VERSION.SDK_INT >= 33) I18n.tr(this, "Toca para agregarlo") else null)
        row.setOnClickListener { if (Build.VERSION.SDK_INT >= 33) Tiles.requestAdd(this, cls, name, icon) else ui.sheet(name,
            "Desliza el centro de control, toca Editar y busca «$name» de Prisma.", dismissLabel = "Listo") }
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    }
    return card
}

/** Panel propio (experimental): cortina de Prisma con música, controles y notificaciones. */
internal fun MainActivity.panelPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Panel de Prisma"))
    card.addView(ui.note("Una manija en el borde abre tu panel: hora, música, linterna, volumen y notificaciones. Necesita «Mostrar sobre otras apps».",
        "Una manija fina en el borde de la pantalla abre un panel con la hora, la música, la linterna, el volumen, accesos " +
        "a Wi-Fi, datos y Bluetooth, y tus notificaciones. No reemplaza el de Xiaomi (eso pide root): va aparte. Android no " +
        "deja que otras apps enciendan el Wi-Fi o los datos con un toque, así que esos botones abren su ajuste. Necesita el " +
        "permiso «Mostrar sobre otras apps» y, para las notificaciones, el acceso que ya usa el reproductor."))
    val can = PanelService.canDraw(this)
    card.addView(panelMock(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(6) })
    if (Prefs.panelOn(this) && !can) {
        card.addView(ui.note("Falta un permiso: «Mostrar sobre otras apps».", color = Ui.MUTED))
        card.addView(ui.primary("Dar permiso").apply { setOnClickListener {
            try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) } catch (e: Exception) { }
        } }, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(8) })
    }
    card.addView(switchRow("Panel de Prisma", Prefs.panelOn(this) && can) { on ->
        Prefs.setPanelOn(this, on)
        if (on && !PanelService.canDraw(this)) {
            toast("Activa «Mostrar sobre otras apps» para Prisma")
            try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) } catch (e: Exception) { }
        } else PanelService.sync(this)
        refreshCard(card)
    })
    if (Prefs.panelOn(this) && can) {
        card.addView(ui.text("Manija", ui.cond, 16f, Ui.HEAD), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(8); bottomMargin = ui.dp(6) })
        card.addView(ui.segmented(listOf("izq" to "Borde izquierdo", "der" to "Borde derecho"), Prefs.panelSide(this)) {
            Prefs.setPanelSide(this, it); PanelService.sync(this); refreshCard(card)
        })
        card.addView(sliderRow("Altura de la manija", Prefs.panelPos(this), 100, "%") { v, done ->
            if (done) { Prefs.setPanelPos(this, v); PanelService.sync(this) }
        })
        card.addView(ui.secondary("Abrir el panel ahora").apply { setOnClickListener { PanelService.open(this@panelPlate) } },
            LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(6) })
    }
    return card
}
