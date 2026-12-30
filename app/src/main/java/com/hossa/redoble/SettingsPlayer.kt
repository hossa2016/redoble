package com.hossa.redoble

import android.animation.LayoutTransition
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast

// Ajustes · Reproductor, permisos y agregar el widget.
// Son extensiones de MainActivity para no tener un solo archivo de 1200 líneas.

internal fun MainActivity.playerPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Conexión y aspecto"))
    card.addView(ui.note("Muestra la canción que suena.", "Cuando suena música, el widget muestra la canción con los botones ⏮ ⏯ ⏭. Sin música se oculta."))

    val on = Player.enabled(this)
    card.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        // Verde si funciona, rojo de aviso si falta el permiso (con acento plata o verde el punto no avisaba)
        addView(ui.dot(if (on) Ui.OK else Ui.ALERT), LinearLayout.LayoutParams(ui.dp(7), ui.dp(7)))
        addView(ui.text(
            if (on) "Activo: puede ver qué suena."
            else "Para ver la canción y los botones en tus widgets. Glassbloom no lee tus mensajes.",
            ui.cond, 15f, Ui.MUTED
        ).apply { setPadding(ui.dp(8), 0, 0, 0) })
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })

    if (!on) card.addView(ui.textButton("Leer la política de privacidad").apply {
        setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/hossa2016/redoble/blob/main/PRIVACY.md"))) } catch (e: Exception) { ErrorLog.quiet(e, "SettingsPlayer:37") } }
    }, LinearLayout.LayoutParams(-2, -2))
    // El botón solo aparece cuando falta el permiso (con permiso basta el punto verde)
    if (!on) {
        val btn = ui.primary("Dar permiso")
        btn.setOnClickListener { askNotificationAccess(ui) }
        card.addView(btn, LinearLayout.LayoutParams(-1, ui.dp(48)).apply { topMargin = ui.dp(12) })
    }

    // Tu app de música preferida
    val fav = Prefs.musicApp(this)
    val favName = if (fav.isBlank()) "Ninguna elegida" else Apps.label(this, fav)
    card.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = ui.rowBg()
        minimumHeight = ui.dp(56)
        setPadding(ui.dp(6), 0, ui.dp(6), 0)
        addView(LinearLayout(this@playerPlate).apply {
            orientation = LinearLayout.VERTICAL
            addView(ui.text("Tu app de música", ui.cond, 15f, Ui.MUTED))
            addView(ui.ellipsize(ui.text(favName, ui.condMedium, 18f, Ui.HEAD)))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(ui.text("Cambiar", ui.cond, 15f, ui.accentText))
        addView(ui.text("›", ui.condLight, 22f, Ui.MUTED).apply { setPadding(ui.dp(8), 0, 0, ui.dp(2)) })
        contentDescription = "Tu app de música: $favName. Cambiar"
        setOnClickListener { v -> pickMusicApp(v) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })

    // Dónde va en el widget


    // Qué música mostrar (con su etiqueta, igual que Posición)
    card.addView(ui.text("Qué música muestra", ui.cond, 15f, Ui.MUTED), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(14); bottomMargin = ui.dp(6) })
    card.addView(ui.segmented(listOf(true to "Solo tu app", false to "Cualquier app"), Prefs.onlyMusicApp(this)) { m ->
        Prefs.setOnlyMusicApp(this, m); NowPlaying.refresh(this); Player.updateAll(this); refreshCard(card)
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(4) })

    // Color: el del tema o el de la carátula de cada canción
    // Un solo ajuste de color (antes eran dos que se pisaban)
    card.addView(ui.text("Color", ui.cond, 15f, Ui.MUTED), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(14); bottomMargin = ui.dp(6) })
    val colorMode = when { !Prefs.coverColor(this) -> 0; Prefs.coverAll(this) -> 2; else -> 1 }
    card.addView(miniChoice(listOf(0 to "Del tema", 1 to "Carátula", 2 to "Carátula en todo"), colorMode, { m -> playerMini("normal", m) }) { m ->
        Prefs.setCoverColor(this, m > 0); Prefs.setCoverAll(this, m == 2)
        Stage.changed(this); WidgetUpdates.updateAll(this); refreshCard(card)
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(4) })
    card.addView(ui.note("«Carátula en todo»: mientras suena, la hora y el clima también toman el color del disco.", sp = 14f))
    // Piel del reproductor
    card.addView(ui.text("Aspecto del reproductor", ui.cond, 15f, Ui.MUTED), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(14); bottomMargin = ui.dp(6) })
    card.addView(miniChoice(listOf("normal" to "Carátula", "vinilo" to "Vinilo", "casete" to "Casete"), Prefs.playerSkin(this), { k -> playerMini(k, colorMode) }) { s ->
        Prefs.setPlayerSkin(this, s); Player.updateAll(this); Widgets.updateKind(this, Widgets.PLAYER); refreshCard(card)
    })
    card.addView(ui.note("Vinilo y Casete muestran cuánto va de la canción (se actualiza cada minuto)."))
    // Descubrir bandas: junto a la música (antes estaba en Más)
    packageManager.getLaunchIntentForPackage(Player.DEFAULT_MUSIC_APP)?.let { rp ->
        card.addView(ui.actionRow("Descubrir bandas en RockPlay", R.drawable.ic_music, "Y el widget Banda del día").apply {
            setOnClickListener {
                val deep = Intent(Intent.ACTION_VIEW, Uri.parse("rockplay://descubrir")).setPackage(Player.DEFAULT_MUSIC_APP)
                try { startActivity(deep) } catch (e: Exception) { startActivity(rp) }
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    }
    return card
}

/** Lista de apps instaladas para elegir tu app de música. */
/** [anchor] = una vista de la tarjeta que muestra la app (se rehace solo ella). */
internal fun MainActivity.pickMusicApp(anchor: View? = null) {
    io.execute {
        val all = Apps.launchable(this)
        // Las que reproducen música primero (RockPlay arriba si está), después las demás
        val music = try {
            packageManager.queryIntentActivities(Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH), 0).map { it.activityInfo.packageName }.toSet() +
                packageManager.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0).map { it.serviceInfo.packageName }
        } catch (e: Exception) { emptySet() }
        val apps = all.sortedWith(compareBy({ it.pkg != Player.DEFAULT_MUSIC_APP }, { it.pkg !in music }, { it.label.lowercase() }))
        onUi {
            ui.sheet("Tu app de música", items = apps.map { (if (it.pkg in music || it.pkg == Player.DEFAULT_MUSIC_APP) "♪  " else "") + it.label }, onItem = { i ->
                Prefs.setMusicApp(this, apps[i].pkg); NowPlaying.refresh(this)
                Player.updateAll(this)
                if (anchor != null) refreshCard(anchor) else build()
            })
        }
    }
}

/** Tarjeta de Inicio cuando todavía no hay ningún widget puesto. */
internal fun MainActivity.widgetPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Agrega tu primer widget"))
    card.addView(ui.note(I18n.tr(this, "Hay {} para elegir. El Completo junta hora, clima, música y apps.").replace("{}", WidgetCatalog.ALL.size.toString())))
    if (AddFlow.xiaomiShortcutAllowed(this) == false) card.addView(ui.note(
        I18n.tr(this, "Para agregar desde aquí, {} pide un permiso: Glassbloom te lleva.").replace("{}", AddFlow.brand()), color = Ui.MUTED),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    row.addView(ui.primary("Agregar el Completo").apply { setOnClickListener { addWidget(RockWidget::class.java) } },
        LinearLayout.LayoutParams(0, -2, 1.3f))
    row.addView(ui.secondary(I18n.tr(this, "Ver los {}").replace("{}", WidgetCatalog.ALL.size.toString())).apply { setOnClickListener { goTab(1) } },
        LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(8) })
    card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    return card
}

internal fun MainActivity.showAddWidgetSteps(offerPin: Boolean = false) = showManualSteps(RockWidget::class.java, unsupported = false)
internal fun MainActivity.tryPin(): Boolean = addWidget(RockWidget::class.java)
internal fun MainActivity.pinWidget(cls: Class<*>): Boolean = addWidget(cls)

internal fun MainActivity.appearancePlate(hasWidget: Boolean): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Apariencia e idioma"))
    card.addView(ui.note("Cambia los colores de esta app. Tus widgets siguen igual."))
    card.addView(lookGrid(128), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    card.addView(switchRow("Claro de día, oscuro de noche", Prefs.appLookAuto(this)) { on -> Prefs.setAppLookAuto(this, on); build() },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    if (Prefs.appLookAuto(this)) card.addView(ui.note("Sigue el modo de tu teléfono. Si eliges un aspecto arriba, deja de cambiar solo."))

    // Idioma de la app y del widget
    card.addView(ui.text("Idioma", ui.cond, 15f, Ui.MUTED), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(16); bottomMargin = ui.dp(6) })
    card.addView(ui.segmented(listOf("auto" to "Automático", "es" to "Español", "en" to "English", "pt" to "Português"), Prefs.lang(this)) { l ->
        Prefs.setLang(this, l)
        WeatherWorker.runNow(this, force = true)
        WidgetUpdates.updateAll(this)
        recreate()
    })

    return card
}

/** Copias, ayuda y más (antes dentro de «Apariencia y ayuda»). */
internal fun MainActivity.helpPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Copias, ayuda y más"))
    fun link(label: String, icon: Int = R.drawable.ic_open, action: () -> Unit) = card.addView(ui.actionRow(label, icon).apply {
        setOnClickListener { action() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    // Comentarios a la vista de todos (no dentro del Laboratorio): clave para la prueba cerrada
    card.addView(ui.actionRow("Contar cómo te fue", R.drawable.ic_share, I18n.tr(this, "Por correo, WhatsApp o la app que quieras")).apply {
        setOnClickListener { feedbackSheet() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    link("Guardar copia de ajustes", R.drawable.ic_download) {
        exportDoc.launch("glassbloom-ajustes-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(Now.date()) + ".json")
    }
    link("Restaurar una copia", R.drawable.ic_upload) { importDoc.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    link("Usar un diseño compartido", R.drawable.ic_key) { askSetupCode() }
    if (ErrorLog.has(this)) link("Enviar informe de errores", R.drawable.ic_info) {
        ui.sheet("Informe de errores", "Glassbloom guardó en tu teléfono el detalle de algunos cierres. No incluye datos personales. ¿Quieres compartirlo?",
            actions = listOf("Compartir" to { ErrorLog.share(this) }, "Borrar el informe" to { ErrorLog.clear(this); refreshCard(card) }))
    }
    link("Atajos para Tasker y Automate", R.drawable.ic_bolt) {
        val on = Prefs.automation(this)
        ui.sheet("Atajos para Tasker y Automate",
            I18n.tr(this, if (on) "Los atajos están permitidos." else "Los atajos están apagados: otras apps no pueden cambiar tu widget.") + "\n\n" +
            I18n.tr(this, "Envía una intención de difusión (broadcast) con estas acciones:") + "\n\n" +
            I18n.tr(this, "Agrega siempre el extra «token» con tu clave:") + " " + Prefs.automationToken(this) + "\n\n" +
            "· com.hossa.glassbloom.SCENE  ‹scene› = fogata, cafe, escenario…\n" +
            "· com.hossa.glassbloom.THEME  ‹theme› = 0…" + (Themes.ALL.size - 1) + "\n" +
            "· com.hossa.glassbloom.TEMPLATE  ‹template› = completo, musica, minimal\n" +
            "· com.hossa.glassbloom.REFRESH\n\n" +
            I18n.tr(this, "Solo cambian el aspecto; no leen ni envían datos."),
            actions = listOf((if (on) "Apagar atajos" else "Permitir atajos") to {
                Prefs.setAutomation(this, !on)
                toast(I18n.tr(this, if (on) "Atajos apagados" else "Atajos permitidos"))
            }), dismissLabel = "Listo")
    }
    link("Ver la guía de inicio", R.drawable.ic_help) { restartOnboarding() }
    link("Política de privacidad") {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/hossa2016/redoble/blob/main/PRIVACY.md")))
        } catch (e: Exception) { ErrorLog.quiet(e, "SettingsPlayer:204") }
    }
    return card
}


/** Pegar el código de un setup compartido (sin datos personales). */
internal fun MainActivity.askSetupCode() {
    val field = ui.edit().apply {
        hint = I18n.tr(this@askSetupCode, "Código GLASSBLOOM:…")
        maxLines = 4
        // Si hay un código copiado, se pega solo
        val clip = (getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
            ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        clip?.let { c -> Backup.CODE.find(c)?.value?.let { setText(it) } }
    }
    ui.sheet("Usar un diseño compartido", "Cambia tema, fondo, colores y diseño. Tu ciudad y tus fotos no se tocan.", content = ui.boxed(field),
        actions = listOf("Aplicar" to {
            val n = try { Backup.applyCode(this, Backup.CODE.find(field.text.toString())?.value ?: field.text.toString()) }
                catch (e: Exception) { -1 }
            if (n < 0) toast("Ese código no es válido") else afterRestore(n)
        }, "Leer QR de una imagen" to {
            qrPick.launch(androidx.activity.result.PickVisualMediaRequest(
                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        }))
}


/** Fondo vivo: el fondo animado pasa a modo concierto mientras suena música. */
internal fun MainActivity.stagePlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Escena con música"))
    card.addView(switchRow("El fondo sigue la música", Prefs.liveStage(this)) { on ->
        Prefs.setLiveStage(this, on); Stage.changed(this)
        if (on && Prefs.wallStyle(this) != "anim") toast("Funciona con el fondo «Animado» (Estilo › Fondos)")
        refreshCard(card)
    })
    card.addView(ui.note("Con música, tu fondo animado pasa a una escena de concierto con el color de la carátula. Al pausar, vuelve."))
    if (Prefs.liveStage(this)) card.addView(ui.segmented(listOf("r_bateria" to "Batería", "r_vinilo" to "Vinilo", "r_guitarra" to "Guitarra"),
        Prefs.stageScene(this)) { s -> Prefs.setStageScene(this, s); Stage.changed(this); refreshCard(card) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    // Android 12+: los colores del sistema (Material You / HyperOS) toman el color de la carátula
    if (Prefs.liveStage(this) && android.os.Build.VERSION.SDK_INT >= 31) {
        card.addView(switchRow("Los colores del teléfono siguen la canción", Prefs.systemFollowsSong(this)) { on ->
            Prefs.setSystemFollowsSong(this, on); Stage.changed(this)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        card.addView(ui.note("Con tus colores dinámicos activos, el centro de control, el teclado y los íconos toman el color de la carátula de cada canción nueva. Al cambiar puede verse un parpadeo y gasta un poco más."))
    }
    return card
}

/** Temporizador: el único lugar para dormir con música (lo usan Para dormir, la Pedalera y el botón del centro de control). */
internal fun MainActivity.sleepPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Temporizador"))
    val left = SleepTimer.left(this)
    card.addView(ui.note(if (left > 0) I18n.tr(this, "La música se pausa en unos {} min.").replace("{}", left.toString())
        else "Pausa la música para dormir. También desde el widget Para dormir, el pedal REVERB o el botón «Dormir» del centro de control."))
    if (!Player.enabled(this)) {
        card.addView(ui.note("Necesita ver la música que suena.", color = Ui.MUTED), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        card.addView(ui.primary("Dar acceso a la música").apply { setOnClickListener { askNotificationAccess(ui) } },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        return card
    }
    card.addView(ui.segmented(listOf(15 to "15 min", 30 to "30 min", 45 to "45 min", 0 to "Apagado"), if (left > 0) Prefs.sleepTotal(this) else 0) { m ->
        if (m == 0) { SleepTimer.cancel(this); toast("Temporizador apagado") }
        else { Prefs.setSleepTotal(this, m); SleepTimer.start(this, m); toast(I18n.tr(this, "La música se pausa en {} min").replace("{}", m.toString())) }
        Kit.update(this, SleepWidget::class.java); Kit.update(this, PedalWidget::class.java)
        refreshCard(card)
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return card
}

/** Tu semana: historial de escucha, aviso del domingo y resumen. */
internal fun MainActivity.weekPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Tu semana"))
    card.addView(switchRow("Historial de escucha", Prefs.tourLog(this)) { on ->
        Prefs.setTourLog(this, on); if (on) TourLog.changed(this); refreshCard(card)
    })
    card.addView(ui.note("Guarda solo en tu teléfono qué escuchas, para el widget Mi semana, la Banda del día y tus afiches."))
    if (Prefs.tourLog(this)) {
        card.addView(switchRow("Aviso del afiche cada domingo", Prefs.weeklyPoster(this)) { on ->
            Prefs.setWeeklyPoster(this, on)
            if (on && android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        val wk = TourLog.week(this)
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.rect(Ui.veil(0x0A), 12f)
            setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10))
            if (wk.minutes > 0) {
                addView(ui.text(I18n.tr(this@weekPlate, "SEMANA {}").replace("{}", TourLog.weekNumber().toString()), ui.cond, 14f, Ui.DIM))
                addView(ui.text("${wk.minutes} min", ui.condSemi, 22f, Ui.HEAD))
                val top = wk.topArtist.ifBlank { wk.topTrack }.replace("\"", "").replace("“", "").replace("”", "").trim()
                if (top.isNotBlank()) addView(ui.text(I18n.tr(this@weekPlate, " · Más tocada: {}").replace("{}", top).removePrefix(" · "),
                    ui.cond, 15f, Ui.MUTED).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            } else addView(ui.text("Aún no hay escucha esta semana.", ui.cond, 15f, Ui.MUTED))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    }
    return card
}

/** Comparte y descubre: lo que no es un ajuste (entrada, afiches, RockPlay IA). */
internal fun MainActivity.sharePlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Comparte y descubre"))
    fun row(label: String, icon: Int, sub: String?, action: () -> Unit) =
        card.addView(ui.actionRow(label, icon, sub).apply { setOnClickListener { action() } },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    row("Entrada de concierto", R.drawable.ic_ticket, "Con la canción que suena") {
        val tr = Player.nowTrack(this)
        if (tr == null) toast("Pon a sonar una canción primero")
        else io.execute {
            val bmp = ShareArt.ticket(this, tr.first, tr.second, Player.nowArt(this), Stage.accent ?: ui.accent)
            val f = ShareArt.save(this, bmp, "entrada")
            onUi { ShareArt.share(this, f, "Compartir entrada") }
        }
    }
    if (Prefs.tourLog(this)) {
        row("Afiche de la semana", R.drawable.ic_image, "Lo que más escuchaste esta semana") {
            io.execute { val f = ShareArt.save(this, ShareArt.poster(this, "SEMANA ${TourLog.weekNumber()}", "SETLIST DE LA SEMANA",
                TourLog.week(this), ui.accent), "afiche"); onUi { ShareArt.share(this, f, "Afiche de la semana") } }
        }
        row(I18n.tr(this, "Afiche de la Gira {}").replace("{}", TourLog.yearNumber().toString()), R.drawable.ic_image, "Tu año en escena") {
            io.execute { val f = ShareArt.save(this, ShareArt.poster(this, "GIRA ${TourLog.yearNumber()}", "TU AÑO EN ESCENA",
                TourLog.year(this), ui.accent), "afiche"); onUi { ShareArt.share(this, f, "Afiche de la Gira") } }
        }
    }
    row("Compartir mi diseño", R.drawable.ic_share, "Código y QR con tu tema y colores") {
        val code = Backup.shareCode(this)
        val text = I18n.tr(this@sharePlate, "Mi escenario en Glassbloom. Para usarlo: Glassbloom › Ajustes › Copias, ayuda y más › Usar un diseño compartido, y pega este código:\n\n{}").replace("{}", code)
        io.execute {
            // Imagen con el QR (se escanea con la cámara y se pega el texto en Glassbloom)
            val f = Gallery.qr(code, 900)?.let { q ->
                val out = android.graphics.Bitmap.createBitmap(1000, 1180, android.graphics.Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(out); c.drawColor(android.graphics.Color.WHITE)
                c.drawBitmap(q, 50f, 50f, null)
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.BLACK; textSize = 56f; textAlign = android.graphics.Paint.Align.CENTER; typeface = ui.condSemi }
                c.drawText("GLASSBLOOM", 500f, 1050f, p)
                p.textSize = 34f; p.typeface = ui.cond
                c.drawText(I18n.tr(this@sharePlate, "Pégalo en Ajustes › Copias, ayuda y más › Usar un diseño compartido"), 500f, 1110f, p)
                ShareArt.save(this@sharePlate, out, "diseno_qr")
            }
            onUi {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    if (f != null) {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(this@sharePlate, "$packageName.files", f))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } else type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }, I18n.tr(this@sharePlate, "Compartir mi diseño")))
            }
        }
    }
    return card
}

/** Rendimiento: hora con la letra del tema y actualización en vivo. */
internal fun MainActivity.performancePlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Hora del widget"))
    val live = Prefs.liveUpdates(this)
    card.addView(switchRow("Hora y batería en vivo", live) { on ->
        Prefs.setLiveUpdates(this, on)
        // En Ligero no hay hora en vivo: encenderla pasa a Equilibrado (y se avisa)
        if (on && Prefs.batteryMode(this) == "ahorro") { Prefs.setBatteryMode(this, "equilibrado"); toast("Pasaste a Equilibrado para tener la hora en vivo."); build() }
        if (on) { askNotifications(); LiveService.start(this) } else LiveService.stop(this)
        WidgetUpdates.updateAll(this); refreshCard(card)
    })
    card.addView(ui.note("Queda trabajando en segundo plano: gasta un poco más de batería. Apágalo si te basta con la hora del sistema.",
        "Mantiene la batería al día y permite la hora con la letra del tema. Android exige mostrar una " +
        "notificación fija mientras está activa; al encenderla te pedirá el permiso de notificaciones. " +
        "Apagada, el widget usa el reloj del sistema, que avanza solo y no gasta."))
    card.addView(ui.actionRow("Modo confiable", R.drawable.ic_help, Reliable.label(this)).apply { setOnClickListener { showReliable() } },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return card
}



/** Opciones con una mini vista dibujada (MU-2): se ve el resultado antes de elegir. */
internal fun <T> MainActivity.miniChoice(options: List<Pair<T, String>>, selected: T, draw: (T) -> android.graphics.Bitmap,
                                        onPick: (T) -> Unit): View {
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    options.forEachIndexed { n, (value, label) ->
        val on = value == selected
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_HORIZONTAL
            isClickable = true; background = ui.rowBg(on); setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(6)); minimumHeight = ui.dp(48)
            contentDescription = I18n.tr(this@miniChoice, label); isSelected = on
            addView(android.widget.ImageView(this@miniChoice).apply {
                setImageBitmap(draw(value)); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(-1, ui.dp(58)))
            addView(ui.text(label, if (on) ui.condSemi else ui.cond, 14f, if (on) Ui.HEAD else Ui.MUTED).apply {
                gravity = android.view.Gravity.CENTER; maxLines = 2; ui.fitText(this, 14, 12); setPadding(0, ui.dp(4), 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
            setOnClickListener { if (!on) { performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); onPick(value) } }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (n > 0) marginStart = ui.dp(6) })
    }
    return row
}

/** Mini reproductor dibujado: [skin] normal, vinilo o casete; [color] 0 tema, 1 carátula, 2 carátula en todo. */
internal fun MainActivity.playerMini(skin: String, color: Int): android.graphics.Bitmap {
    val d = resources.displayMetrics.density
    val w = (104 * d).toInt(); val h = (58 * d).toInt()
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val theme = ui.accent
    val cover = android.graphics.Color.parseColor("#2FA8A0")   // color de una carátula de ejemplo
    val playerInk = if (color == 0) theme else cover
    val clockInk = if (color == 2) cover else android.graphics.Color.parseColor("#F2ECE4")
    p.color = android.graphics.Color.parseColor("#1A1715")
    c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 8 * d, 8 * d, p)
    // la hora arriba (muestra si «en todo» la tiñe)
    p.color = clockInk; p.textSize = 11 * d; p.typeface = ui.condSemi
    c.drawText("12:30", 6 * d, 13 * d, p)
    // la portada según el aspecto
    val cx = 18 * d; val cy = 36 * d; val r = 13 * d
    when (skin) {
        "vinilo" -> {
            p.color = android.graphics.Color.parseColor("#0B0A09"); c.drawCircle(cx, cy, r, p)
            p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 0.6f * d; p.color = android.graphics.Color.parseColor("#3A3532")
            c.drawCircle(cx, cy, r * 0.75f, p); c.drawCircle(cx, cy, r * 0.55f, p); p.style = android.graphics.Paint.Style.FILL
            p.color = cover; c.drawCircle(cx, cy, r * 0.35f, p)
        }
        "casete" -> {
            p.color = android.graphics.Color.parseColor("#2A2623"); c.drawRoundRect(cx - r, cy - r * 0.7f, cx + r, cy + r * 0.7f, 2 * d, 2 * d, p)
            p.color = cover; c.drawRect(cx - r * 0.8f, cy - r * 0.5f, cx + r * 0.8f, cy - r * 0.1f, p)
            p.color = android.graphics.Color.parseColor("#E8E0D6"); c.drawCircle(cx - r * 0.45f, cy + r * 0.25f, r * 0.18f, p); c.drawCircle(cx + r * 0.45f, cy + r * 0.25f, r * 0.18f, p)
        }
        else -> { p.color = cover; c.drawRoundRect(cx - r, cy - r, cx + r, cy + r, 3 * d, 3 * d, p) }
    }
    // título, artista y barra con el color del reproductor
    p.color = android.graphics.Color.parseColor("#F2ECE4"); c.drawRoundRect(36 * d, 27 * d, 84 * d, 30 * d, 2 * d, 2 * d, p)
    p.color = android.graphics.Color.parseColor("#8A837B"); c.drawRoundRect(36 * d, 33 * d, 70 * d, 36 * d, 2 * d, 2 * d, p)
    p.color = android.graphics.Color.parseColor("#3A3532"); c.drawRoundRect(36 * d, 43 * d, 98 * d, 45 * d, 1 * d, 1 * d, p)
    p.color = playerInk; c.drawRoundRect(36 * d, 43 * d, 66 * d, 45 * d, 1 * d, 1 * d, p)
    c.drawCircle(92 * d, 31 * d, 5 * d, p)
    return bmp
}


// «Ligero» y no «Ahorro»: no confundir con el ahorro de batería del sistema
internal fun batteryModeLabel(m: String) = when (m) { "ahorro" -> "Ligero"; "todo" -> "Máximo"; else -> "Equilibrado" }

/** Página Batería: un modo para todo, el detalle de lo que gasta y la hora en vivo. */
internal fun MainActivity.batteryPlate(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val card = ui.plateCard()
    val mode = Prefs.batteryMode(this@batteryPlate)
    card.addView(ui.segmented(listOf("ahorro" to "Ligero", "equilibrado" to "Equilibrado", "todo" to "Máximo"), mode) { m ->
        applyBatteryMode(m); build()
    })
    card.addView(ui.note(when (mode) {
        "ahorro" -> "Fondo quieto y hora del sistema. Los widgets y la música siguen igual."
        "todo" -> "Fondo animado que se mueve al inclinar el teléfono y la gota del Reloj lente en movimiento. El que más gasta."
        else -> "Fondo animado, sin usar el sensor de inclinación. Lo normal."
    }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    if (mode != "ahorro") card.addView(switchRow("El fondo se mueve al inclinar el teléfono", Prefs.tilt(this@batteryPlate)) { on ->
        Prefs.setTilt(this@batteryPlate, on); refreshCard(card)
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    // Lo que está encendido y gasta: la persona ve de dónde sale el consumo
    val spend = batterySpenders()
    card.addView(ui.text("Lo que gasta batería ahora", ui.cond, 16f, Ui.HEAD),
        LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(14); bottomMargin = ui.dp(4) })
    card.addView(ui.note((if (spend.isEmpty()) I18n.tr(this@batteryPlate, "Nada que gaste más de lo normal.")
        else spend.joinToString("\n") { "• " + I18n.tr(this@batteryPlate, it) }) + "\n\n" +
        I18n.tr(this@batteryPlate, "Con el ahorro de batería del teléfono o con menos del 15 %, el fondo se queda quieto solo.")))
    if (mode != "ahorro" && spend.isNotEmpty()) card.addView(ui.secondary("Pasar a Ligero").apply {
        setOnClickListener { applyBatteryMode("ahorro"); build() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    addView(card)
    addView(performancePlate(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
}

/** Lo que está encendido y gasta más que un widget normal (para Batería y la Revisión). */
internal fun MainActivity.batterySpenders(): List<String> {
    val out = mutableListOf<String>()
    val wall = ourWallpaper()
    if (Prefs.liveUpdates(this)) out += "Hora y batería en vivo (servicio activo)"
    // En Equilibrado el fondo animado es lo normal (no cuenta como gasto); en Ligero está quieto
    val mode = Prefs.batteryMode(this)
    if (wall && mode == "todo") out += "Fondo animado mientras ves el inicio"
    if (wall && Prefs.tilt(this)) out += "Movimiento al inclinar (sensor)"
    if (wall && mode != "ahorro" && Prefs.liveStage(this)) out += "El fondo sigue la música"
    if (wall && mode != "ahorro" && Prefs.liveStage(this) && Prefs.systemFollowsSong(this)) out += "Colores del teléfono que siguen la canción"
    return out
}

internal fun MainActivity.applyBatteryMode(m: String) {
    val was = Prefs.batteryMode(this)
    Prefs.setBatteryMode(this, m)
    if (m == "ahorro" && Prefs.liveUpdates(this)) {
        Prefs.setLiveBeforeLight(this, true)
        Prefs.setLiveUpdates(this, false); LiveService.stop(this); WidgetUpdates.updateAll(this)
    } else if (was == "ahorro" && m != "ahorro" && Prefs.liveBeforeLight(this)) {
        // Al salir de Ligero vuelve la hora en vivo si estaba encendida antes
        Prefs.setLiveBeforeLight(this, false)
        Prefs.setLiveUpdates(this, true); LiveService.start(this); WidgetUpdates.updateAll(this)
    }
    Stage.changed(this)   // el fondo vuelve a leer el modo
}


internal fun glassLevelLabel(l: Int) = when (l) { 0 -> "Sutil"; 2 -> "Extremo"; else -> "Marcado" }

/** Página Vidrio líquido: su aspecto y, aparte, cuánto se suaviza el fondo. */
internal fun MainActivity.glassPage(): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    addView(glassPlate()); addView(softenPlate())
}

/** Página Vidrio líquido: cuánto se nota el vidrio en los widgets de vidrio y en el estilo Líquido. */
internal fun MainActivity.glassPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Intensidad del vidrio"))
    card.addView(ui.segmented(listOf("0" to "Sutil", "1" to "Marcado", "2" to "Extremo"), Prefs.glassLevel(this).toString()) { v ->
        Prefs.setGlassLevel(this, v.toInt()); WidgetUpdates.updateAll(this); refreshCard(card)
    })
    card.addView(ui.note(when (Prefs.glassLevel(this)) {
        0 -> "Vidrio discreto: canto fino y un brillo suave."
        2 -> "Vidrio a fondo: canto grueso, reflejo rosa y cian bien marcado, brillo fuerte y gotas."
        else -> "Canto brillante, un toque suave de color en los bordes, brillo de luz y gotas."
    }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    card.addView(ui.sectionTitle("Color del vidrio"), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(18) })
    card.addView(ui.segmented(listOf(GlassTint.FONDO to "Del fondo", GlassTint.NEUTRO to "Neutro", GlassTint.AZUL to "Azulado"), Prefs.glassTint(this)) { v ->
        Prefs.setGlassTint(this, v); WidgetUpdates.updateAll(this); refreshCard(card)
    })
    card.addView(ui.note(when (Prefs.glassTint(this)) {
        GlassTint.NEUTRO -> "Vidrio oscuro sin color: combina con todo."
        GlassTint.AZUL -> "El tinte azul de siempre."
        else -> "Toma el tono de tu fondo de pantalla y cambia con él."
    }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    card.addView(ui.note("Se aplica a Reloj lente, Batería en frasco, Clima burbuja, Reproductor de cristal y Accesos en gotas, y a los widgets dibujados cuando el estilo es Líquido. Android no deja a un widget desenfocar lo que tiene detrás: el vidrio deja ver tu fondo nítido."),
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    card.addView(ui.secondary("Ver los widgets de vidrio").apply { setOnClickListener { pushNav(); screen = "w:lens"; Prefs.setNavTab(this@glassPlate, 1); build() } },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    return card
}
