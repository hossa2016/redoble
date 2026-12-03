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
import android.widget.ProgressBar

// Navegación nueva (auditoría, arquitectura «d»): barra inferior fija con Inicio · Widgets ·
// Estilo · Música y el engranaje para Ajustes. Cada destino tiene un mapa estable.

internal val NAV = listOf(
    Triple(0, "Inicio", R.drawable.ic_home), Triple(1, "Widgets", R.drawable.ic_grid),
    Triple(2, "Estilo", R.drawable.ic_palette), Triple(3, "Música", R.drawable.ic_music), Triple(4, "Ajustes", R.drawable.ic_gear))

/** Cambia de destino (y vuelve a la pantalla principal si había una ficha abierta). */
internal fun MainActivity.goTab(t: Int) {
    navStack.clear()
    if (t == 2 && Prefs.navTab(this) != 2) styleSnap = null   // al entrar a Estilo se toma la foto para «Deshacer»
    screen = "main"
    Prefs.setNavTab(this, t)
    openSections.clear(); Prefs.setOpenSections(this, openSections)
    build()
    scroll?.post { scroll?.scrollTo(0, 0) }
}

/** Abre una sección por su clave (desde un widget, un aviso o un enlace) en su destino nuevo. */
internal fun MainActivity.openSectionIn(sec0: String) {
    val sec = mapOf("panel" to "lab", "musica_extras" to "temporizador", "w_pack" to "").getOrElse(sec0) { sec0 }
    if (sec.isEmpty()) { goTab(1); return }
    val styleSub = mapOf("tema" to "estilo", "acento" to "acento", "fondo" to "fondo", "fondoWidget" to "fondo",
        "profundidad" to "fondo", "iconos_tel" to "iconos", "reglas" to "auto", "letra" to "letra")
    val ficha = mapOf("cartel" to "poster", "diseno" to "full", "cabecera" to "full", "w_clock" to "clock",
        "w_apps" to "apps", "w_new" to "headline", "w_player" to "player")
    when {
        sec in styleSub -> { styleTab = styleSub.getValue(sec); goTab(2) }
        sec in ficha -> openFicha(ficha.getValue(sec))
        else -> {
            val tab = MainActivity.TAB_OF[sec] ?: return
            screen = "main"; Prefs.setNavTab(this, tab)
            openSections.clear(); openSections.add(sec); Prefs.setOpenSections(this, openSections)
            build()
        }
    }
}

/** Barra de navegación inferior. */
internal fun MainActivity.bottomNav(): View {
    val cur = Prefs.navTab(this)
    val bar = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setBackgroundColor(Ui.PLATE_BOTTOM)
        elevation = ui.dp(8).toFloat()
        setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4))
    }
    NAV.forEach { (i, label, icon) ->
        val on = i == cur && screen != "ready"
        bar.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            minimumHeight = ui.dp(60); isClickable = true; background = ui.rowBg()
            contentDescription = I18n.tr(this@bottomNav, label) + if (on) ", " + I18n.tr(this@bottomNav, "seleccionado") else ""
            tabRole(this)
            addView(FrameLayout(this@bottomNav).apply {
                background = if (on) ui.rect(ui.accentSoft, 14f) else null
                addView(ImageView(this@bottomNav).apply {
                    setImageResource(icon); imageTintList = ColorStateList.valueOf(if (on) ui.accentText else Ui.MUTED)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER))
            }, LinearLayout.LayoutParams(ui.dp(52), ui.dp(30)))
            addView(ui.text(label, if (on) ui.condSemi else ui.cond, 14f, if (on) Ui.HEAD else Ui.MUTED).apply { gravity = Gravity.CENTER; maxLines = 1; ui.fitText(this, 14, 12) })
            setOnClickListener { tick(); if (i != cur || screen != "main") goTab(i) else scroll?.smoothScrollTo(0, 0) }
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }
    return bar
}

/** Encabezado de un destino: título grande y el engranaje de Ajustes. */
internal fun MainActivity.tabHeader(title: String, sub: String? = null): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    setPadding(ui.dp(20), ui.dp(14), ui.dp(8), ui.dp(12))
    addView(LinearLayout(this@tabHeader).apply {
        orientation = LinearLayout.VERTICAL
        addView(ui.text(title, ui.anton, 30f, Ui.HEAD, 0.02f).apply { if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true })
        if (sub != null) addView(ui.text(sub, ui.cond, 15f, Ui.MUTED))
    }, LinearLayout.LayoutParams(0, -2, 1f))
}

internal fun MainActivity.gearButton(): View = FrameLayout(this).apply {
    isClickable = true; background = ui.rowBg(); contentDescription = I18n.tr(this@gearButton, "Ajustes")
    addView(ImageView(this@gearButton).apply {
        setImageResource(R.drawable.ic_gear); imageTintList = ColorStateList.valueOf(Ui.MUTED)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }, FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER))
    layoutParams = LinearLayout.LayoutParams(ui.dp(48), ui.dp(48))
    setOnClickListener { goTab(4) }
}

/** Encabezado de una pantalla interna (ficha, Todo listo) con «Volver». */
internal fun MainActivity.backHeader(title: String, backLabel: String): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(ui.dp(8), ui.dp(8), ui.dp(16), ui.dp(8))
    addView(LinearLayout(this@backHeader).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        isClickable = true; background = ui.rowBg(); minimumHeight = ui.dp(48)
        setPadding(ui.dp(8), 0, ui.dp(12), 0)
        contentDescription = I18n.tr(this@backHeader, "Volver a {}").replace("{}", I18n.tr(this@backHeader, backLabel))
        addView(ImageView(this@backHeader).apply {
            setImageResource(R.drawable.ic_back); imageTintList = ColorStateList.valueOf(Ui.MUTED)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)))
        addView(ui.text(backLabel, ui.cond, 16f, Ui.MUTED).apply { setPadding(ui.dp(6), 0, 0, 0) })
        setOnClickListener { goBack() }
    }, LinearLayout.LayoutParams(-2, -2))
    addView(ui.text(title, ui.anton, 30f, Ui.HEAD, 0.02f).apply {
        setPadding(ui.dp(12), ui.dp(4), 0, ui.dp(4)); if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    })
}

/** Lugar actual (pantalla, destino, pestaña de Estilo y desplazamiento). */
internal class NavPlace(val screen: String, val tab: Int, val styleTab: String, val y: Int)

/** Guarda dónde estás antes de abrir una ficha o «Todo listo» (N-2). */
internal fun MainActivity.pushNav() {
    navStack.add(NavPlace(screen, Prefs.navTab(this), styleTab, scroll?.scrollY ?: 0))
    if (navStack.size > 12) navStack.removeAt(0)
}

/** Nombre del lugar al que lleva «Volver». */
internal fun MainActivity.backLabel(): String {
    val p = navStack.lastOrNull() ?: return "Inicio"
    return when {
        p.screen == "ready" -> "Todo listo"
        p.screen.startsWith("w:") -> WidgetCatalog.byId(p.screen.removePrefix("w:"))?.name ?: "Widgets"
        else -> NAV.firstOrNull { it.first == p.tab }?.second ?: "Inicio"
    }
}

/** «Volver» y «Atrás»: al lugar de donde viniste, con su desplazamiento. */
internal fun MainActivity.goBack() {
    val p = if (navStack.isEmpty()) null else navStack.removeAt(navStack.size - 1)
    if (p == null) { screen = "main"; build(); scroll?.post { scroll?.scrollTo(0, 0) }; return }
    screen = p.screen; styleTab = p.styleTab; Prefs.setNavTab(this, p.tab)
    build(); scroll?.post { scroll?.scrollTo(0, p.y) }
}

// ------------------------------------------------------------------ Inicio

internal fun MainActivity.homeView(col: LinearLayout) {
    col.addView(topBar())
    val hasWidget = WidgetCatalog.placedCount(this) > 0
    if (!hasWidget) col.addView(plate { widgetPlate() })
    placedCarousel()?.let { col.addView(it) }
    // Atajos
    col.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(14))
        listOf(Triple("Cambiar estilo", R.drawable.ic_palette) { goTab(2) },
            if (Widgets.has(this@homeView, Widgets.FULL)) Triple("Ver widgets", R.drawable.ic_grid) { goTab(1) }
            else Triple("Agregar el Completo", R.drawable.ic_add) { addWidget(RockWidget::class.java) },
            Triple("Escenarios", R.drawable.ic_image) { scroll?.let { sv -> col.findViewWithTag<View>("galeria")?.let { g -> sv.smoothScrollTo(0, g.top) } } })
            .forEachIndexed { n, (label, icon, act) ->
                addView(LinearLayout(this@homeView).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    background = ui.plate(); isClickable = true; minimumHeight = ui.dp(78)
                    setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(10))
                    contentDescription = I18n.tr(this@homeView, label)
                    addView(ImageView(this@homeView).apply { setImageResource(icon); imageTintList = ColorStateList.valueOf(ui.accentText)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
                    addView(ui.text(label, ui.condSemi, 15f, Ui.HEAD).apply { gravity = Gravity.CENTER; maxLines = 2; setPadding(0, ui.dp(6), 0, 0) })
                    setOnClickListener { act() }
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (n > 0) marginStart = ui.dp(8) })
            }
    })
    col.addView(galleryPlate().apply { tag = "galeria" })
}

// ------------------------------------------------------------------ Estilo (editor unificado)

internal val STYLE_TABS = listOf("estilo" to "Tema", "acento" to "Acento", "fondo" to "Fondo", "iconos" to "Íconos", "letra" to "Letra", "auto" to "Automático")

/** Parte fija de arriba en Estilo: vista previa, «Deshacer» y las pestañas cortas.
 *  La vista previa se deja puesta entre un toque y otro (sacarla reinicia el video). */
internal fun MainActivity.styleSticky(sb: android.widget.FrameLayout) {
    val pv = previewPlate(compact = true)
    var box = sb.getChildAt(0) as? LinearLayout
    var top = box?.getChildAt(0) as? LinearLayout
    if (box == null || top == null || top.getChildAt(0) !== pv) {
        sb.removeAllViews()
        (pv.parent as? android.view.ViewGroup)?.removeView(pv)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, ui.dp(6), 0, 0) }
        top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(pv, LinearLayout.LayoutParams(-2, -2))
        box.addView(top)
        sb.addView(box)
    }
    box.setBackgroundColor(Ui.INK)
    while (top.childCount > 1) top.removeViewAt(1)
    while (box.childCount > 1) box.removeViewAt(1)
    val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, ui.dp(16), 0) }
    side.addView(ui.text(Themes.saved(this).name, ui.anton, 26f, Ui.HEAD).apply { maxLines = 1 })
    side.addView(ui.text("Toca la vista previa para verla en grande", ui.cond, 14f, Ui.DIM))
    val snap = styleSnap
    if (snap != null && snap != Backup.shareCode(this)) side.addView(ui.secondary("Deshacer cambios").apply {
        setOnClickListener {
            Backup.restoreStyle(this@styleSticky, snap); Graphics.clearIcons()
            RockWidget.updateAll(this@styleSticky); Widgets.updateKind(this@styleSticky, Widgets.APPS); Kit.updateAll(this@styleSticky)
            Player.updateAll(this@styleSticky); Stage.changed(this@styleSticky)
            toast("Estilo como estaba"); build()
        }
    }, LinearLayout.LayoutParams(-2, ui.dp(48)).apply { topMargin = ui.dp(10) })
    top.addView(side, LinearLayout.LayoutParams(0, -2, 1f))
    // Las 6 pestañas en dos filas de 3 (todas a la vista, sin deslizar) y de 48 dp
    val chips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(14), ui.dp(4), ui.dp(14), ui.dp(8)) }
    STYLE_TABS.chunked(3).forEach { three ->
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        three.forEachIndexed { n, (id, label) ->
            r.addView(ui.option(label, id == styleTab).apply {
                textSize = 15f; setPadding(ui.dp(6), 0, ui.dp(6), 0); ui.fitText(this, 15, 12)
                contentDescription = I18n.tr(this@styleSticky, label) + if (id == styleTab) ", " + I18n.tr(this@styleSticky, "seleccionado") else ""
                tabRole(this)
                setOnClickListener { styleTab = id; build(); scroll?.post { scroll?.scrollTo(0, 0) } }
            }, LinearLayout.LayoutParams(0, ui.dp(48), 1f).apply { if (n > 0) marginStart = ui.dp(6) })
        }
        chips.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    }
    box.addView(chips)
    box.addView(View(this).apply { setBackgroundColor(Ui.veil(0x12)) }, LinearLayout.LayoutParams(-1, ui.dp(1)))
}

internal fun MainActivity.styleView(col: LinearLayout) {
    if (styleSnap == null) styleSnap = Backup.shareCode(this)
    col.setPadding(0, ui.dp(12), 0, ui.dp(24))
    when (styleTab) {
        "acento" -> col.addView(plate { accentPlate() })
        "fondo" -> { col.addView(plate { wallpaperPlate() }); col.addView(plate { widgetBgPlate() }) }
        "iconos" -> { col.addView(plate { iconStylePlate() }); if (Prefs.labOn(this)) col.addView(plate { phoneIconsPlate() }) }
        "letra" -> col.addView(plate { themePlate("letra") })
        "auto" -> col.addView(plate { rulesPlate() })
        else -> col.addView(plate { themePlate("tema") })
    }
}

/** Estilo de íconos: las 5 opciones con una muestra de verdad (PE-2: antes eran dos controles). */
internal fun MainActivity.iconStylePlate(): View {
    val card = ui.plateCard()
    val mode = Prefs.iconMode(this)
    card.addView(ui.sectionTitle("Íconos", I18n.tr(this, IconStyles.name(mode))))
    card.addView(ui.note("Para el Completo y los widgets de Apps (y el tema del teléfono, abajo)."))
    val sample = (0 until Prefs.SLOTS).map { Prefs.app(this, it) }.firstOrNull { it.isNotBlank() } ?: packageName
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    IconStyles.NAMES.forEachIndexed { m, name ->
        val on = m == mode
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true; background = ui.rowBg(on); setPadding(0, ui.dp(8), 0, ui.dp(6))
            contentDescription = I18n.tr(this@iconStylePlate, "Íconos {}").replace("{}", I18n.tr(this@iconStylePlate, name)) +
                if (on) ", " + I18n.tr(this@iconStylePlate, "elegido") else ""
            addView(FrameLayout(this@iconStylePlate).apply {
                background = ui.iconHolder()
                addView(ImageView(this@iconStylePlate).apply {
                    IconStyles.render(this@iconStylePlate, sample, m, ui.dp(22) * 2, ui.dp(40) * 2, Ui.HEAD)?.let { setImageBitmap(it) }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, FrameLayout.LayoutParams(ui.dp(if (m == 1 || m == 3) 40 else 24), ui.dp(if (m == 1 || m == 3) 40 else 24), Gravity.CENTER))
            }, LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)))
            addView(ui.text(if (m == 1) "Color" else name, if (on) ui.condSemi else ui.cond, 14f, if (on) Ui.HEAD else Ui.MUTED).apply {
                gravity = Gravity.CENTER; ui.fitText(this, 14, 12); setPadding(0, ui.dp(4), 0, 0) }, LinearLayout.LayoutParams(-1, -2))
            setOnClickListener {
                if (on) return@setOnClickListener
                Prefs.setIconMode(this@iconStylePlate, m); Graphics.clearIcons()
                RockWidget.updateAll(this@iconStylePlate); Widgets.updateKind(this@iconStylePlate, Widgets.APPS); refreshCard(card)
            }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (m > 0) marginStart = ui.dp(4) })
    }
    card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    return card
}

// ------------------------------------------------------------------ Música y Ajustes

internal fun MainActivity.musicView(col: LinearLayout) {
    col.addView(tabHeader("Música", if (Player.enabled(this)) I18n.tr(this, "Conectada") else I18n.tr(this, "Falta conectar")))
    col.addView(plate { fold(playerPlate(), "reproductor", if (Player.enabled(this)) Apps.label(this, Prefs.musicApp(this)).ifBlank { "Activo" } else "Conectar ›") })
    col.addView(plate { fold(sleepPlate(), "temporizador", if (SleepTimer.left(this) > 0) I18n.tr(this, "{} min").replace("{}", SleepTimer.left(this).toString()) else "Apagado") })
    col.addView(plate { fold(stagePlate(), "fondovivo", if (Prefs.liveStage(this)) "Encendido" else "Apagado") })
    col.addView(plate { fold(weekPlate(), "semana", if (Prefs.tourLog(this)) I18n.tr(this, "{} min esta semana").replace("{}", TourLog.week(this).minutes.toString()) else "Apagado") })
    col.addView(plate { fold(sharePlate(), "comparte", "Entrada, afiches y diseño") })
    col.addView(plate { fold(concertsPlate(), "conciertos", "Tus artistas en tu ciudad") })
}

internal fun MainActivity.settingsView(col: LinearLayout) {
    col.addView(tabHeader("Ajustes"))
    val pending = Ready.pending(this)
    col.addView(ui.plateCard().apply {
        addView(ui.actionRow("Todo listo", if (pending == 0) R.drawable.ic_check else R.drawable.ic_warn,
            if (pending == 0) I18n.tr(this@settingsView, "Permisos y diagnóstico al día")
            else I18n.tr(this@settingsView, "{} por revisar").replace("{}", pending.toString())).apply { setOnClickListener { openReady() } })
    })
    col.addView(plate { fold(appearancePlate(true), "apariencia", when (Prefs.uiMode(this)) { "system" -> "Sistema"; "light" -> "Claro"; else -> "Oscuro" }) })
    col.addView(plate { fold(performancePlate(), "rendimiento", if (Prefs.liveUpdates(this)) "Encendida" else "Normal") })
    col.addView(plate { fold(tilesPlate(), "botones", "Dormir, música, estilo y panel") })
    if (Intent(android.provider.Settings.ACTION_DREAM_SETTINGS).resolveActivity(packageManager) != null)
        col.addView(plate { fold(dreamPlate(), "dream", if (Prefs.dreamBg(this) == "black") "Fondo negro" else "Con tu fondo") })
    col.addView(plate { fold(helpPlate(), "ayuda", "Copias, guía y privacidad") })
    col.addView(plate { fold(labPlate(), "lab", "Panel de Prisma y tema de íconos") })
}

/** Laboratorio (EX-1, EX-2): lo experimental aparte, con aviso y forma de opinar. */
internal fun MainActivity.labPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Laboratorio"))
    card.addView(ui.note("Funciones en prueba: pueden fallar en algunos teléfonos. Puedes apagarlas cuando quieras."))
    card.addView(switchRow("Funciones experimentales", Prefs.labOn(this)) { on ->
        Prefs.setLabOn(this, on)
        if (!on) { Prefs.setPanelOn(this, false); PanelService.sync(this) }
        refreshCard(card)
    })
    if (!Prefs.labOn(this)) { card.addView(ui.note("Apagadas: el Panel y el tema de íconos del teléfono no se muestran.")); return card }
    card.addView(panelPlate().apply { (layoutParams as? LinearLayout.LayoutParams)?.setMargins(0, ui.dp(12), 0, 0); background = ui.rect(Ui.WELL, 14f) })
    card.addView(ui.actionRow("Tema de íconos para todo el teléfono", R.drawable.ic_image, I18n.tr(this, "En Estilo › Íconos")).apply {
        setOnClickListener { styleTab = "iconos"; goTab(2) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    card.addView(ui.actionRow("Contar cómo te fue", R.drawable.ic_share, "Por correo, WhatsApp o la app que quieras").apply {
        setOnClickListener { feedbackSheet() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    return card
}

// ------------------------------------------------------------------ estados de carga y «Deshacer»

/** Fila de progreso o de error dentro de una tarjeta (RP-2): no se pierde como un aviso de 2 s. */
internal fun MainActivity.busyRow(key: String, retry: (() -> Unit)? = null): View? {
    busy[key]?.let { msg ->
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = ui.rect(Ui.WELL, 12f); setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
            addView(ProgressBar(this@busyRow).apply { isIndeterminate = true; indeterminateTintList = ColorStateList.valueOf(ui.accent) },
                LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
            addView(ui.text(msg, ui.cond, 16f, Ui.HEAD).apply { setPadding(ui.dp(10), 0, 0, 0) })
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) }
        }
    }
    failed[key]?.let { msg ->
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ui.rect(Ui.WELL, 12f, Ui.ALERT, 1f); setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(6))
            addView(ui.text(msg, ui.cond, 16f, Ui.HEAD))
            if (retry != null) addView(ui.textButton("Reintentar").apply { setTextColor(ui.accentText); setOnClickListener { failed.remove(key); retry() } },
                LinearLayout.LayoutParams(-2, ui.dp(48)))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) }
        }
    }
    return null
}

/** Barra con «Deshacer» durante 8 s (escenarios, plantillas). */
internal fun MainActivity.undoBar(msg: String, undo: () -> Unit) = actionBar(msg, "Deshacer", 8000, undo)

/** Quita la barra de abajo (deshacer o espera). */
internal fun MainActivity.hideActionBar() {
    findViewById<android.view.ViewGroup>(android.R.id.content)?.let { h -> h.findViewWithTag<View>("undo")?.let { h.removeView(it) } }
}

/** Barra de abajo con un mensaje y un botón (Deshacer, Cancelar…), sobre la barra de navegación. */
internal fun MainActivity.actionBar(msg: String, label: String, ms: Long, act: () -> Unit) {
    val host = findViewById<android.view.ViewGroup>(android.R.id.content) ?: return
    host.findViewWithTag<View>("undo")?.let { host.removeView(it) }
    val bar = LinearLayout(this).apply {
        tag = "undo"; orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = ui.rect(Ui.PLATE_TOP, 16f, Ui.veil(0x24), 1f); elevation = ui.dp(10).toFloat()
        setPadding(ui.dp(18), ui.dp(4), ui.dp(6), ui.dp(4))
        addView(ui.text(msg, ui.condMedium, 16f, Ui.HEAD), LinearLayout.LayoutParams(0, -2, 1f))
    }
    bar.addView(ui.textButton(label).apply { setTextColor(ui.accentText)
        setOnClickListener { host.removeView(bar); act() } }, LinearLayout.LayoutParams(-2, ui.dp(48)))
    val bottom = (navBar?.height ?: 0) + ui.dp(12)
    host.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(ui.dp(16), 0, ui.dp(16), bottom) })
    I18n.translateTree(this, bar)
    bar.postDelayed({ host.removeView(bar) }, ms)
}

// ------------------------------------------------------------------ RP-1: rehacer solo la tarjeta tocada

/** Cómo volver a armar cada tarjeta de la pantalla (para rehacer solo esa). */
internal val cardMakers = java.util.WeakHashMap<View, () -> View>()

/** Arma una tarjeta y recuerda cómo rehacerla. */
internal fun MainActivity.plate(make: () -> View): View = make().also { cardMakers[it] = make }

/**
 * Rehace solo la tarjeta que contiene [v] y actualiza la vista previa; el resto de la
 * pantalla queda igual (sin parpadeo ni saltos). Si no se encuentra, se rehace todo.
 */
internal fun MainActivity.refreshCard(v: View) {
    var cur: View? = v
    while (cur != null && cardMakers[cur] == null) cur = cur.parent as? View
    val old = cur
    val make = old?.let { cardMakers[it] }
    val parent = old?.parent as? android.view.ViewGroup
    if (old == null || make == null || parent == null || !alive()) { build(); return }
    val fresh = try { make() } catch (e: Exception) { ErrorLog.soft(this, e, "tarjeta"); build(); return }
    cardMakers[fresh] = make
    I18n.translateTree(this, fresh)
    val idx = parent.indexOfChild(old)
    val lp = old.layoutParams
    parent.removeViewAt(idx)
    if (lp != null) parent.addView(fresh, idx, lp) else parent.addView(fresh, idx)
    // Lo que depende de todo: la vista previa y, en Estilo, la parte fija («Deshacer»)
    if (preview != null) updatePreview()
    if (screen == "main" && Prefs.navTab(this) == 2) stickyBox?.let { styleSticky(it); I18n.translateTree(this, it) }
}


/** TalkBack anuncia el botón como «pestaña» (AC-5). */
internal fun tabRole(v: View) {
    androidx.core.view.ViewCompat.setAccessibilityDelegate(v, object : androidx.core.view.AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.roleDescription = I18n.tr(host.context, "pestaña")
        }
    })
}


/** Comentarios: se escriben aquí y se mandan por la app que elijas (N-15). */
internal fun MainActivity.feedbackSheet() {
    val field = android.widget.EditText(this).apply {
        hint = I18n.tr(this@feedbackSheet, "Qué te gustó, qué falló o qué falta"); setHintTextColor(Ui.DIM); setTextColor(Ui.HEAD)
        typeface = ui.cond; textSize = 17f; background = ui.field(); minLines = 4; gravity = Gravity.TOP
        setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
    }
    ui.sheet("Contar cómo te fue", content = field, actions = listOf("Enviar" to {
        val t = field.text.toString().trim()
        if (t.isNotEmpty()) try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Prisma Widgets ${BuildConfig.VERSION_NAME}")
                putExtra(Intent.EXTRA_TEXT, t + "\n\n— Prisma ${BuildConfig.VERSION_NAME} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}")
            }, I18n.tr(this, "Enviar con")))
        } catch (e: Exception) { }
    }), dismissLabel = "Cancelar")
}
