package com.hossa.redoble

import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Toast

// Primer uso en 6 pasos (auditoría ON-1…6):
// 1) aspecto de la app → 2) tema → 3) ciudad → 4) agregar widget → 5) música (opcional) → 6) todo listo.

private const val LAST = 5

internal fun MainActivity.onboardingView(): View {
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(ui.dp(20), ui.dp(28), ui.dp(20), ui.dp(28))
    }
    val step = onbStep.coerceIn(0, LAST)

    col.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        for (i in 0..LAST) addView(View(this@onboardingView).apply {
            background = ui.rect(if (i <= step) ui.accent else Ui.GROOVE, 2f)
        }, LinearLayout.LayoutParams(0, ui.dp(4), 1f).apply { if (i > 0) marginStart = ui.dp(6) })
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(24) })

    val stepText = I18n.tr(this, "Paso {} de {}").replaceFirst("{}", (step + 1).toString()).replaceFirst("{}", (LAST + 1).toString())
    col.addView(ui.text(stepText, ui.cond, 15f, Ui.MUTED).apply {
        // TalkBack anuncia el paso al cambiar (N9): título de panel y foco en el paso
        col.accessibilityPaneTitle = stepText
        val me = this
        col.postDelayed({ me.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }, 300)
    })
    val (title, body) = when (step) {
        0 -> "¿Cómo te gusta más?" to "Elige los colores de Glassbloom. Puedes cambiarlos cuando quieras en Ajustes › Apariencia."
        1 -> "Elige cómo se ve tu pantalla" to I18n.tr(this, "Un tema pone estilo, fondo animado y diseño en un toque. O elige solo uno de los {} estilos.").replace("{}", Themes.ALL.size.toString())
        2 -> "¿Dónde estás?" to "Para el clima, el sol y la frase del día. Puedes saltarlo."
        3 -> "Agrega tu widget" to I18n.tr(this, "El Completo junta hora, clima, música y apps. Hay {} más para elegir después.").replace("{}", (WidgetCatalog.ALL.size - 1).toString())
        4 -> "Conecta tu música" to "Para ver la canción y sus botones en tus widgets. Glassbloom no lee ni guarda tus mensajes."
        else -> "Todo listo" to "Esto es lo que quedó. Lo demás se ajusta en la app cuando quieras."
    }
    col.addView(ui.text(title, ui.anton, 30f, Ui.HEAD, 0.02f).apply {
        setPadding(0, ui.dp(6), 0, ui.dp(10))
        isAccessibilityHeading = true
    })
    col.addView(ui.bodyText(body, Ui.MUTED, 16f))

    val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    when (step) {
        0 -> {
            content.addView(lookGrid(148), LinearLayout.LayoutParams(-1, -2))
            content.addView(ui.secondary("Ya tengo una copia de mis ajustes").apply { setOnClickListener { importDoc.launch(arrayOf("application/json", "text/plain", "*/*")) } },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(16) })
        }
        1 -> {
            // Primero los escenarios completos (el resultado «de foto»); al tocar uno se aplica entero
            content.addView(ui.label("TEMAS"), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = ui.dp(8) })
            val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            Gallery.ALL.forEach { l ->
                val picked = onbLook == l.id
                strip.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                    isClickable = true; isFocusable = true
                    contentDescription = I18n.tr(this@onboardingView, l.name) + ". " + I18n.tr(this@onboardingView, l.desc)
                    // TalkBack lo anuncia como estado («seleccionado»), no como parte del nombre
                    isSelected = picked
                    androidx.core.view.ViewCompat.setStateDescription(this, if (picked) I18n.tr(this@onboardingView, "Elegido") else null)
                    addView(android.widget.FrameLayout(this@onboardingView).apply {
                        clipToOutline = true
                        foreground = ui.rect(Color.TRANSPARENT, 14f, if (picked) (if (Ui.light) ui.accent else Color.WHITE) else Ui.veil(0x22), if (picked) 2.5f else 1f)
                        outlineProvider = object : android.view.ViewOutlineProvider() {
                            override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, ui.dp(14).toFloat()) }
                        }
                        VideoScenes.thumb(l.scene)?.let { addView(android.widget.ImageView(this@onboardingView).apply {
                            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                            setImageResource(it); scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }, android.widget.FrameLayout.LayoutParams(-1, -1)) }
                        // Tarjeta de widget de muestra encima de la escena: se ve el resultado, no solo el fondo
                        addView(miniCard(Themes.ALL[l.theme.coerceIn(0, Themes.ALL.size - 1)]),
                            android.widget.FrameLayout.LayoutParams(-1, ui.dp(46), Gravity.TOP).apply { setMargins(ui.dp(8), ui.dp(14), ui.dp(8), 0) })
                    }, LinearLayout.LayoutParams(ui.dp(96), ui.dp(150)))
                    addView(ui.text(l.name, ui.cond, 14f, Ui.HEAD).apply { gravity = Gravity.CENTER; maxLines = 1 },
                        LinearLayout.LayoutParams(ui.dp(96), -2).apply { topMargin = ui.dp(6) })
                    setOnClickListener {
                        Gallery.apply(this@onboardingView, l); onbLook = l.id
                        val app = applicationContext
                        Draw.post(app, "escenario") { WidgetUpdates.updateAll(app) }
                        build()
                    }
                }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(10) })
            }
            content.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) },
                LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(18) })
            // Los estilos sueltos van plegados: el paso queda corto y con una sola decisión a la vista
            if (!onbStyles) {
                content.addView(ui.secondary(I18n.tr(this, "Prefiero elegir solo el estilo ({})").replace("{}", Themes.ALL.size.toString())).apply {
                    setOnClickListener { onbStyles = true; build() }
                }, LinearLayout.LayoutParams(-1, -2))
            } else content.addView(ui.label("O SOLO EL ESTILO"), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = ui.dp(8) })
            // Cuadrícula de 2 columnas: se ven todos sin deslizar (ON-4)
            val cur = Themes.saved(this)
            if (onbStyles) Themes.ALL.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                pair.forEach { t -> row.addView(themeTile(t, t.id == cur.id, wide = true) {
                    Prefs.setTheme(this, t.id); onbLook = null
                    val app = applicationContext
                    Draw.post(app, "estilo") { WidgetUpdates.updateAll(app) }
                    build()
                }, LinearLayout.LayoutParams(0, -2, 1f)) }
                if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(10) })
            }
        }
        2 -> content.addView(weatherPlate().apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, 0, 0, 0) })
        3 -> {
            val has = WidgetUpdates.hasWidgets(this)
            val add = if (has) ui.secondary("Widget agregado ✓") else ui.primary("Agregar el Completo")
            add.setOnClickListener { if (!has) addWidget(RockWidget::class.java) }
            content.addView(add, LinearLayout.LayoutParams(-1, ui.dp(52)))
            if (AddFlow.xiaomiShortcutAllowed(this) == false) content.addView(ui.note(
                I18n.tr(this, "En {} primero se da un permiso: Glassbloom te lleva y lo agrega solo al volver.").replace("{}", AddFlow.brand())),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
            content.addView(ui.note("Después, estíralo a lo ancho y casi todo el alto. Tocar su hora abre sus ajustes."),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
            // En HyperOS, lo que congela la hora es el ahorro de batería: se pide ahora, no cuando ya falló
            if (has && AddFlow.isXiaomi()) {
                content.addView(ui.note("Para que la hora nunca se congele en HyperOS:",
                    "1) Ahorro de batería › Sin restricciones.  2) Inicio automático encendido. Son dos toques y se hacen una sola vez."),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(16) })
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                row.addView(ui.secondary("Batería").apply { setOnClickListener {
                    toast("Busca «Ahorro de batería» y elige «Sin restricciones»"); openAppInfo() } }, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(ui.secondary("Inicio automático").apply { setOnClickListener { openAutostart() } },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(8) })
                content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
            }
        }
        4 -> {
            val on = Player.enabled(this)
            val give = if (on) ui.secondary("Música conectada ✓") else ui.primary("Conectar música")
            give.setOnClickListener { if (!on) askNotificationAccess(ui) }
            content.addView(give, LinearLayout.LayoutParams(-1, ui.dp(52)))
            // Lo que hace a Glassbloom distinta, ofrecido aquí (antes venía apagado y escondido)
            content.addView(switchRow("Recordar lo que escucho", Prefs.tourLog(this)) { v -> Prefs.setTourLog(this, v) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
            content.addView(ui.note("Solo en tu teléfono. Para el widget Mi semana, tu banda del día y el afiche del domingo."),
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
            content.addView(switchRow("El fondo sigue la música", Prefs.liveStage(this)) { v -> Prefs.setLiveStage(this, v) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
            // Sin sus requisitos el interruptor no haría nada visible: se dice qué falta
            if (!on || !ourWallpaper()) {
                content.addView(ui.note(when {
                    !on && !ourWallpaper() -> "Necesita el fondo animado de Glassbloom y la música conectada."
                    !on -> "Falta conectar la música."
                    else -> "Falta poner el fondo animado de Glassbloom."
                }),
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
                if (!ourWallpaper()) content.addView(ui.secondary("Poner fondo animado").apply { setOnClickListener { launchLiveWallpaper() } },
                    LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
            }
            if (on && !permCelebrated) {
                permCelebrated = true
                if (Ui.motionOn(this)) {
                give.scaleX = 0.92f; give.scaleY = 0.92f
                give.animate().scaleX(1f).scaleY(1f).setDuration(Tokens.Motion.EMPHASIS)
                    .setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
                }
                give.tick()
            }
        }
        else -> {
            fun done(ok: Boolean, text: String) = content.addView(ui.text((if (ok) "✓  " else "·  ") + I18n.tr(this, text), ui.cond, 18f,
                if (ok) Ui.HEAD else Ui.MUTED), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(8) })
            val look = Gallery.ALL.firstOrNull { it.id == onbLook }
            if (look != null) {
                done(true, I18n.tr(this, "Tema: {}").replace("{}", I18n.tr(this, look.name)))
                if (!ourWallpaper()) done(false, "Fondo animado sin poner (Estilo › Fondos)")
            } else done(true, I18n.tr(this, "Estilo: {}").replace("{}", I18n.tr(this, Themes.saved(this).name)))
            done(Prefs.city(this).isNotBlank(), if (Prefs.city(this).isNotBlank()) I18n.tr(this, "Ciudad: {}").replace("{}", Prefs.city(this).substringBefore(",")) else "Sin ciudad (puedes ponerla en Widgets › Tus datos)")
            done(WidgetUpdates.hasWidgets(this), if (WidgetUpdates.hasWidgets(this)) "Widget en tu pantalla" else "Sin widget todavía")
            done(Player.enabled(this), if (Player.enabled(this)) "Música conectada" else "Música sin conectar (opcional)")
            content.addView(ui.secondary(I18n.tr(this, "Ver los {} widgets").replace("{}", WidgetCatalog.ALL.size.toString())).apply {
                setOnClickListener { Prefs.setNavTab(this@onboardingView, 1); finishOnboarding() }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
            // Lo más vistoso, que antes nadie encontraba: un toque y se abre ahí mismo
            content.addView(ui.label("PRUEBA TAMBIÉN"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(22); bottomMargin = ui.dp(6) })
            fun feature(title: String, sub: String, go: () -> Unit) = content.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; isClickable = true; isFocusable = true
                background = ui.rowBg(false); setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12)); minimumHeight = ui.dp(56)
                contentDescription = I18n.tr(this@onboardingView, title) + ". " + I18n.tr(this@onboardingView, sub)
                addView(ui.text(title, ui.condSemi, 17f, Ui.HEAD))
                addView(ui.text(sub, ui.cond, 14f, Ui.MUTED))
                setOnClickListener { go() }
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(8) })
            feature("Mi widget  ›", "Arma tu propio widget por capas: textos, carátula, una foto tuya.") {
                finishOnboarding(); openFicha("custom")
            }
            feature("Profundidad  ›", "La hora detrás de ti: tu foto con la hora entre el fondo y la persona.") {
                finishOnboarding(); openSectionIn("profundidad")
            }
        }
    }
    col.addView(content, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(24) })

    // Navegación: los pasos opcionales dicen «Ahora no» (ON-5); «Saltar» lleva a agregar el widget (ON-6)
    val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    nav.addView(ui.textButton(when (step) { 0 -> "Saltar"; else -> "Atrás" }).apply {
        setOnClickListener { onbStep = if (step == 0) 3 else step - 1; build() }
    }, LinearLayout.LayoutParams(0, -2, 1f))
    val nextLabel = when {
        step == LAST -> "Empezar"
        step == 2 && Prefs.city(this).isBlank() && cityField?.text.isNullOrBlank() -> "Ahora no"
        step == 4 && !Player.enabled(this) -> "Ahora no"
        else -> "Siguiente"
    }
    val nextBtn = ui.primary(nextLabel)
    if (step == 2) cityField?.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(t: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(e: android.text.Editable?) {
            nextBtn.text = I18n.tr(this@onboardingView, if (e.isNullOrBlank() && Prefs.city(this@onboardingView).isBlank()) "Ahora no" else "Siguiente")
        }
    })
    nav.addView(nextBtn.apply {
        setOnClickListener {
            // Paso de la ciudad: lo escrito se guarda aunque no se haya tocado «Guardar» (N-9)
            if (step == 2) cityField?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != Prefs.city(this@onboardingView) }?.let { citySave?.invoke() }
            if (step == 1 && onbLook != null && !ourWallpaper()) {
                // El escenario prometió un fondo animado: Android pide confirmarlo una vez.
                // La hoja sale sobre el paso del escenario; al cerrarla (con o sin fondo) se avanza.
                ui.sheet("Falta un toque: pon el fondo animado", I18n.tr(this@onboardingView, "Android te pedirá confirmarlo."),
                    actions = listOf("Poner fondo animado" to { launchLiveWallpaper() }), dismissLabel = "Ahora no")
                    .setOnDismissListener { if (onbStep == 1) { onbStep = 2; build() } }
            } else if (step == LAST) finishOnboarding() else { onbStep = step + 1; build() }
        }
    }, LinearLayout.LayoutParams(0, ui.dp(52), 1.4f).apply { marginStart = ui.dp(10) })
    col.addView(nav, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(36) })
    return col
}

/** Lista numerada de pasos cortos. */
internal fun MainActivity.howTo(items: List<String>): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = ui.rect(Ui.WELL, 12f, Ui.veil(0x12), 1f)
    setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8))
    items.forEachIndexed { n, t ->
        addView(LinearLayout(this@howTo).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, ui.dp(8), 0, ui.dp(8))
            addView(ui.text("${n + 1}", ui.condSemi, 14f, ui.accentText).apply {
                gravity = Gravity.CENTER
                background = ui.oval(Color.TRANSPARENT, ui.accentLine, 1f)
            }, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
            addView(ui.bodyText(t, Ui.HEAD, 15f), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(12) })
        })
    }
}

internal fun MainActivity.finishOnboarding() {
    Prefs.setOnboarded(this, true)
    onbStep = 0
    screen = "main"
    build()
}

/** Abre la guía de inicio otra vez (desde el pie de los ajustes). */
internal fun MainActivity.restartOnboarding() {
    Prefs.setOnboarded(this, false)
    onbStep = 0
    build()
}

/** Miniatura de un tema con su hora de muestra; la elegida lleva borde y chip "✓". */
internal fun MainActivity.themeTile(t: Theme, on: Boolean, wide: Boolean = false, onPick: () -> Unit): View {
    val tw = if (wide) (resources.displayMetrics.widthPixels - ui.dp(40 + 10)) / 2 - ui.dp(10) else ui.dp(84)
    val thH = if (wide) ui.dp(110) else ui.dp(130)
    val tile = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, 0, ui.dp(10), 0)
        contentDescription = I18n.tr(this@themeTile, "Tema {}").replace("{}", I18n.tr(this@themeTile, t.name)); isSelected = on
        setOnClickListener { if (!on) onPick() }
    }
    val img = android.widget.ImageView(this).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO;
        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        setImageBitmap(themeThumbs.getOrPut(t.id * 10 + (if (wide) 1 else 0)) { Themes.wallpaper(t, tw, thH) })
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, ui.dp(12).toFloat())
            }
        }
    }
    val frame = android.widget.FrameLayout(this).apply {
        // Borde claro y grueso en el elegido, igual en todos los temas
        foreground = ui.rect(Color.TRANSPARENT, 12f, if (on) (if (Ui.light) ui.accent else Color.WHITE) else Color.argb(0x24, 255, 255, 255), if (on) 2.5f else 1f)
    }
    frame.addView(img, android.widget.FrameLayout.LayoutParams(tw, thH))
    // La hora dentro de una tarjeta como la del widget: se elige viendo el resultado, no solo el fondo
    frame.addView(miniCard(t), android.widget.FrameLayout.LayoutParams(tw - ui.dp(24), ui.dp(54), Gravity.CENTER))
    frame.addView(View(this).apply { background = ui.rect(t.accent(this@themeTile), 3f) },
        android.widget.FrameLayout.LayoutParams(ui.dp(22), ui.dp(4)).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; bottomMargin = ui.dp(14)
        })
    if (on) frame.addView(ui.text("✓", ui.condSemi, 13f, if (Ui.light) ui.onAccent else Color.parseColor("#14110E")).apply {
        gravity = Gravity.CENTER
        background = ui.oval(if (Ui.light) ui.accent else Color.WHITE)
    }, android.widget.FrameLayout.LayoutParams(ui.dp(22), ui.dp(22)).apply {
        gravity = Gravity.TOP or Gravity.END; topMargin = ui.dp(6); marginEnd = ui.dp(6)
    })
    tile.addView(frame)
    tile.addView(ui.text(t.name, if (on) ui.condSemi else ui.cond, 14f, if (on) Ui.HEAD else Ui.MUTED).apply {
        gravity = Gravity.CENTER; maxLines = 1
    }, LinearLayout.LayoutParams(tw, -2).apply { topMargin = ui.dp(6) })
    return tile
}

/** Tarjeta de muestra con la hora, con el aspecto del widget de ese tema (vidrio en Líquido). */
internal fun MainActivity.miniCard(t: Theme): View = android.widget.FrameLayout(this).apply {
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    background = if (t.id == Themes.LIQUIDO) androidx.core.content.ContextCompat.getDrawable(this@miniCard, R.drawable.bg_liquid_card)
        else ui.rect(androidx.core.graphics.ColorUtils.setAlphaComponent(sampleBg(t), 0xD9), 12f, Color.argb(0x22, 255, 255, 255), 1f)
    addView(ui.text(Kit.hm(this@miniCard),
        ui.condLight, 24f, t.head).apply { gravity = Gravity.CENTER }, android.widget.FrameLayout.LayoutParams(-1, -1))
}

/** ¿El fondo de pantalla actual es el animado de Glassbloom? */
internal fun MainActivity.ourWallpaper(): Boolean = try {
    android.app.WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName
} catch (e: Exception) { true }
