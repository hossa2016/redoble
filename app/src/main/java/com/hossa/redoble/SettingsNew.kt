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
        ui.condSemi, 16f, if (now != null) ui.accent else Ui.DIM),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10); bottomMargin = ui.dp(8) })
    val title = field(Prefs.posterTitle(this), "Banda, festival o plan")
    val place = field(Prefs.posterPlace(this), "Lugar (opcional)")
    card.addView(title, LinearLayout.LayoutParams(-1, -2))
    card.addView(place, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    var at = Prefs.posterAt(this).takeIf { it > System.currentTimeMillis() - 86_400_000L } ?: 0L
    val dateBtn = ui.secondary(if (at > 0) java.text.SimpleDateFormat("EEE d MMM · h:mm a", I18n.locale(this)).format(java.util.Date(at)) else I18n.tr(this, "Elegir fecha y hora"))
    dateBtn.setOnClickListener {
        val cal = java.util.Calendar.getInstance().apply { if (at > 0) timeInMillis = at }
        android.app.DatePickerDialog(this, { _, y, m, d ->
            android.app.TimePickerDialog(this, { _, hh, mm ->
                cal.set(y, m, d, hh, mm, 0); at = cal.timeInMillis
                dateBtn.text = java.text.SimpleDateFormat("EEE d MMM · h:mm a", I18n.locale(this)).format(java.util.Date(at))
            }, cal.get(java.util.Calendar.HOUR_OF_DAY).takeIf { at > 0 } ?: 20, cal.get(java.util.Calendar.MINUTE).takeIf { at > 0 } ?: 0,
                android.text.format.DateFormat.is24HourFormat(this)).show()
        }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000
        }.show()
    }
    card.addView(dateBtn, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(8) })
    val save = ui.primary("Guardar en el Cartel")
    save.setOnClickListener {
        if (title.text.isBlank() || at <= 0) { toast("Escribe el nombre y elige la fecha"); return@setOnClickListener }
        Prefs.setPosterShow(this, title.text.toString(), place.text.toString(), at)
        PosterWidget.updateAll(this); SmartWidget.updateAll(this); toast("Listo: está en el Cartel"); build()
    }
    card.addView(save, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(10) })
    if (Prefs.posterAt(this) > 0) card.addView(ui.textButton("Quitar el show escrito").apply {
        setOnClickListener { Prefs.setPosterShow(this@posterPlate, "", "", 0L); PosterWidget.updateAll(this@posterPlate); build() }
    }, LinearLayout.LayoutParams(-1, ui.dp(44)))
    card.addView(switchRow("Buscar también en mi agenda", Prefs.posterCalendar(this) && Extras.hasCalendar(this)) { on ->
        Prefs.setPosterCalendar(this, on)
        if (on && !Extras.hasCalendar(this)) posterCalPerm.launch(android.Manifest.permission.READ_CALENDAR)
        else { PosterWidget.updateAll(this); build() }
    })
    return card
}

/** Extras de los widgets nuevos: batería de audífonos y canciones guardadas con BOOST. */
internal fun MainActivity.newExtrasPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Titular, Pedalera y más"))
    card.addView(switchRow("Batería de tus audífonos", Prefs.btBattery(this) && BtBattery.hasPermission(this)) { on ->
        Prefs.setBtBattery(this, on)
        if (on && !BtBattery.hasPermission(this) && Build.VERSION.SDK_INT >= 31) btPerm.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
        else { HeadlineWidget.updateAll(this); build() }
    })
    val devs = if (Prefs.btBattery(this)) BtBattery.all(this) else emptyList()
    card.addView(ui.note(if (devs.isEmpty()) "Se ve en el Titular y en el panel cuando unos audífonos conectados informan su batería."
        else devs.joinToString("  ·  ") { "${it.first} ${it.second} %" }, sp = 14f))
    val liked = Prefs.liked(this)
    val row = ui.actionRow("Canciones guardadas con BOOST", R.drawable.ic_music,
        if (liked.isEmpty()) I18n.tr(this, "Pisa BOOST en la Pedalera para guardar la que suena") else I18n.tr(this, "{} canciones").replace("{}", liked.size.toString()))
    row.setOnClickListener {
        if (liked.isEmpty()) return@setOnClickListener
        val text = liked.joinToString("\n") { it.replace("|", " — ") }
        ui.sheet("Canciones guardadas", text, actions = listOf(
            "Compartir la lista" to {
                try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), I18n.tr(this, "Compartir"))) } catch (e: Exception) { }
            },
            "Borrar la lista" to { Prefs.setLiked(this, emptyList()); PedalWidget.updateAll(this); build() }), dismissLabel = "Cerrar")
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
    val pick = if (DepthStore.ready(this)) ui.secondary("Cambiar la foto") else ui.primary("Elegir una foto")
    pick.setOnClickListener { depthPick.launch(androidx.activity.result.PickVisualMediaRequest(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    card.addView(pick, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(12) })
    if (!DepthStore.ready(this)) return card
    val apply = ui.primary("Poner como fondo de pantalla")
    apply.setOnClickListener { launchDepthWallpaper() }
    card.addView(apply, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(8) })
    card.addView(ui.actionRow(I18n.tr(this, "Letra: {}").replace("{}", I18n.tr(this, DepthArt.FONTS.firstOrNull { it.first == Prefs.depthFont(this) }?.second ?: "Anton")),
        R.drawable.ic_edit).apply {
        setOnClickListener { ui.sheet("Letra de la hora", items = DepthArt.FONTS.map { it.second }, onItem = { i ->
            Prefs.setDepthFont(this@depthPlate, DepthArt.FONTS[i].first); build() }) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(ui.segmented(DepthArt.COLORS, Prefs.depthColor(this)) { Prefs.setDepthColor(this, it); build() },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(switchRow("Fecha encima de la hora", Prefs.depthDate(this)) { Prefs.setDepthDate(this, it); build() })
    card.addView(switchRow("Altura automática", Prefs.depthY(this) < 0) { on ->
        Prefs.setDepthY(this, if (on) -1 else DepthStore.autoY(this)); build()
    })
    if (Prefs.depthY(this) >= 0) card.addView(SeekBar(this).apply {
        max = 50; progress = Prefs.depthY(this@depthPlate).coerceIn(0, 50)
        contentDescription = I18n.tr(this@depthPlate, "Altura de la hora")
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {}
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) { Prefs.setDepthY(this@depthPlate, s?.progress ?: 20); build() }
        })
    }, LinearLayout.LayoutParams(-1, ui.dp(44)))
    return card
}

internal fun MainActivity.launchDepthWallpaper() {
    val intent = Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, DepthWallpaper::class.java))
    try { startActivity(intent) } catch (e: Exception) {
        try { startActivity(Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } catch (e2: Exception) { toast("Tu teléfono no permite fondos animados") }
    }
}

/** Íconos de todo el teléfono como tema de Xiaomi (.mtz), con el estilo de íconos elegido. */
internal fun MainActivity.phoneIconsPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Íconos del teléfono"))
    card.addView(ui.note("Experimental: un tema de íconos de Xiaomi con tu estilo.",
        "Prisma dibuja el ícono de cada app con el estilo que elegiste en Apps (silueta, tinte, cristal o neón) y arma un " +
        "tema .mtz. Lo guarda en Descargas e intenta abrirlo con la app Temas de Xiaomi. Algunas versiones de HyperOS solo " +
        "aceptan temas de la tienda: si no lo aplica, ábrelo desde Temas › Mi cuenta › Importar, o con una app de temas MTZ."))
    card.addView(ui.text(I18n.tr(this, "Estilo actual: {}").replace("{}", I18n.tr(this, IconStyles.name(Prefs.iconMode(this)))),
        ui.cond, 16f, Ui.HEAD), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    val go = ui.primary("Crear tema de íconos")
    go.setOnClickListener {
        toast("Dibujando los íconos…")
        io.execute {
            val f = try { MtzExport.build(this) } catch (e: Exception) { ErrorLog.soft(this, e, "mtz"); null }
            onUi { if (f == null) toast("No se pudo crear el tema") else MtzExport.open(this, f) }
        }
    }
    card.addView(go, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(10) })
    return card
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
            "Desliza el centro de control, toca Editar y busca «$name» de Prisma.", dismissLabel = "Entendido") }
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    }
    return card
}

/** Panel propio (experimental): cortina de Prisma con música, controles y notificaciones. */
internal fun MainActivity.panelPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Panel de Prisma"))
    card.addView(ui.note("Experimental: tu propio panel, con tu estilo.",
        "Una manija fina en el borde de la pantalla abre un panel con la hora, la música, la linterna, el volumen, accesos " +
        "a Wi-Fi, datos y Bluetooth, y tus notificaciones. No reemplaza el de Xiaomi (eso pide root): va aparte. Android no " +
        "deja que otras apps enciendan el Wi-Fi o los datos con un toque, así que esos botones abren su ajuste. Necesita el " +
        "permiso «Mostrar sobre otras apps» y, para las notificaciones, el acceso que ya usa el reproductor."))
    val can = PanelService.canDraw(this)
    card.addView(switchRow("Panel de Prisma", Prefs.panelOn(this) && can) { on ->
        Prefs.setPanelOn(this, on)
        if (on && !PanelService.canDraw(this)) {
            toast("Activa «Mostrar sobre otras apps» para Prisma")
            try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) } catch (e: Exception) { }
        } else PanelService.sync(this)
        build()
    })
    if (Prefs.panelOn(this) && can) {
        card.addView(ui.text("Manija", ui.cond, 16f, Ui.HEAD), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(8); bottomMargin = ui.dp(6) })
        card.addView(ui.segmented(listOf("izq" to "Borde izquierdo", "der" to "Borde derecho"), Prefs.panelSide(this)) {
            Prefs.setPanelSide(this, it); PanelService.sync(this); build()
        })
        card.addView(SeekBar(this).apply {
            max = 100; progress = Prefs.panelPos(this@panelPlate); contentDescription = I18n.tr(this@panelPlate, "Altura de la manija")
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { Prefs.setPanelPos(this@panelPlate, s?.progress ?: 22); PanelService.sync(this@panelPlate) }
            })
        }, LinearLayout.LayoutParams(-1, ui.dp(44)).apply { topMargin = ui.dp(8) })
        card.addView(ui.secondary("Abrir el panel ahora").apply { setOnClickListener { PanelService.open(this@panelPlate) } },
            LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(6) })
    }
    return card
}
