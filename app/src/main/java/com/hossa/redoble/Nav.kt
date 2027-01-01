package com.hossa.redoble

import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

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
    val sec = mapOf("panel" to "lab", "musica_extras" to "temporizador", "w_pack" to "", "dream" to "reposo", "siempre" to "reposo").getOrElse(sec0) { sec0 }
    if (sec.isEmpty()) { goTab(1); return }
    val styleSub = mapOf("tema" to "estilo", "acento" to "acento", "fondo" to "fondo", "fondoWidget" to "fondo",
        "profundidad" to "fondo", "iconos_tel" to "iconos", "reglas" to "auto", "letra" to "letra")
    val ficha = mapOf("cartel" to "poster", "diseno" to "full", "cabecera" to "full", "w_clock" to "clock",
        "w_apps" to "apps", "w_new" to "headline", "w_player" to "player")
    when {
        PAGES.any { it.key == sec } -> { navStack.clear(); screen = "main"; Prefs.setNavTab(this, PAGES.first { it.key == sec }.tab); openPage(sec) }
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
            contentDescription = I18n.tr(this@bottomNav, label); isSelected = on   // TalkBack dice «seleccionado» solo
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
        addView(ui.text(title, ui.anton, 30f, Ui.HEAD, 0.02f).apply { isAccessibilityHeading = true })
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
        setPadding(ui.dp(12), ui.dp(4), 0, ui.dp(4)); isAccessibilityHeading = true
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
        p.screen == "ready" -> "Revisión"
        p.screen == "crear" -> "Crear un tema"
        p.screen == "nuevo" -> "Crear un widget"
        p.screen == "volver" -> "Tus widgets"
        p.screen.startsWith("d:") -> p.screen.removePrefix("d:").toIntOrNull()?.let { MyWidgets.get(this, it)?.name } ?: "Widgets"
        p.screen.startsWith("w:") -> WidgetCatalog.byId(p.screen.removePrefix("w:"))?.name ?: "Widgets"
        p.screen.startsWith("p:") -> PAGES.firstOrNull { it.key == p.screen.removePrefix("p:") }?.title ?: "Ajustes"
        else -> NAV.firstOrNull { it.first == p.tab }?.second ?: "Inicio"
    }
}

/** «Volver» y «Atrás»: al lugar de donde viniste, con su desplazamiento. */
/** Cambia de destino sin perder el camino de vuelta (para enlaces dentro de una pantalla). */
internal fun MainActivity.goTabKeep(t: Int) {
    pushNav(); val keep = ArrayList(navStack); goTab(t); navStack.addAll(keep)
}

internal fun MainActivity.goBack() {
    val p = if (navStack.isEmpty()) null else navStack.removeAt(navStack.size - 1)
    if (p == null) { screen = "main"; build(); scroll?.post { scroll?.scrollTo(0, 0) }; return }
    screen = p.screen; styleTab = p.styleTab; Prefs.setNavTab(this, p.tab)
    build(); scroll?.post { scroll?.scrollTo(0, p.y) }
}

// ------------------------------------------------------------------ Inicio

internal fun MainActivity.homeView(col: LinearLayout) {
    MyWidgets.purge(this)
    col.addView(topBar())
    val hasWidget = WidgetCatalog.placedCount(this) > 0
    if (!hasWidget) col.addView(plate { widgetPlate() })
    putBackCard()?.let { col.addView(it) }
    if (simpleHome(this)) {
        // Recién llegado: las tres cosas que más se buscan y cómo está tu pantalla
        col.addView(tileRow(listOf(Triple("Cambiar tema", R.drawable.ic_palette) { styleTab = "estilo"; goTab(2) }, Triple("Agregar widget", R.drawable.ic_add) { goTab(1) },
            Triple("Cambiar fondo", R.drawable.ic_image) { styleTab = "fondo"; goTab(2) })).apply { setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(14)) })
        val look = Gallery.current(this)
        if (look != null) col.addView(ui.plateCard().apply {
            addView(ui.sectionTitle("Tu pantalla", I18n.tr(this@homeView, look.name)))
            addView(smallStage(look, resources.displayMetrics.widthPixels - ui.dp(64), ui.dp(320)), LinearLayout.LayoutParams(-1, ui.dp(320)).apply { topMargin = ui.dp(8) })
            if (Prefs.wallStyle(this@homeView) == "anim" && !ourWallpaper()) addView(ui.primary("Poner fondo animado").apply { setOnClickListener { launchLiveWallpaper() } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
        }) else placedCarousel()?.let { col.addView(it) }
        col.addView(ui.textButton("Ver todo").apply { contentDescription = I18n.tr(this@homeView, "Ver todo lo de Inicio"); setOnClickListener { setFullHome(this@homeView, true); build() } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(16), 0, ui.dp(16), 0) })
        return
    }
    placedCarousel()?.let { col.addView(it) }
    // Atajos
    col.addView(tileRow(listOf(Triple("Temas", R.drawable.ic_palette) { styleTab = "estilo"; goTab(2) },
        if (Widgets.has(this, Widgets.FULL)) Triple("Ver widgets", R.drawable.ic_grid) { goTab(1) }
        else Triple("Agregar el Completo", R.drawable.ic_add) { addWidget(RockWidget::class.java) },
        Triple("Fondos", R.drawable.ic_image) { styleTab = "fondo"; goTab(2) })).apply { setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(14)) })
    col.addView(createRow())
    musicPulse()?.let { col.addView(it) }
    hyperOsCard()?.let { col.addView(it) }
    col.addView(galleryPlate().apply { tag = "galeria" })
}

/** Pulso musical en Inicio: minutos de la semana, lo más escuchado y el afiche a un toque. */
private fun MainActivity.musicPulse(): View? {
    if (!TourLog.enabled(this)) {
        // Sin historial no hay pulso: se invita una vez a activarlo (se puede descartar)
        if (Prefs.pulseDismissed(this)) return null
        val pulseCard = ui.plateCard()
        return pulseCard.apply {
            addView(ui.text("Tu semana en música", ui.condSemi, 19f, Ui.HEAD))
            addView(ui.text("Activa «Recordar lo que escucho» y el domingo tendrás tu afiche.", ui.cond, 15f, Ui.DIM)
                .apply { setPadding(0, ui.dp(4), 0, ui.dp(10)) })
            addView(LinearLayout(this@musicPulse).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                // Sin acceso a la música no se guarda nada: el botón lo pide primero
                val music = Player.enabled(this@musicPulse)
                addView(ui.primary(if (music) "Activar" else "Conectar música y activar").apply { setOnClickListener {
                    Prefs.setTourLog(this@musicPulse, true)
                    // El «Listo» solo cuando de verdad se guarda (con la música conectada)
                    if (music) toast("Listo: desde hoy se guarda lo que escuchas. Tu primer afiche, el domingo.")
                    else { toast("Da acceso a la música y empezamos a guardar lo que escuchas."); askNotificationAccess(ui) }
                    swapPulse(pulseCard)
                } })
                addView(ui.textButton("Ahora no").apply { setOnClickListener { Prefs.setPulseDismissed(this@musicPulse, true); swapPulse(pulseCard) } },
                    LinearLayout.LayoutParams(-2, -2).apply { marginStart = ui.dp(8) })
            })
        }
    }
    val w = try { TourLog.week(this) } catch (e: Exception) { return null }
    // Recién activado: la tarjeta queda a la vista hasta que haya minutos
    if (w.minutes <= 0) return ui.plateCard().apply {
        addView(ui.text("Tu semana en música", ui.condSemi, 19f, Ui.HEAD))
        addView(ui.text(if (Player.enabled(this@musicPulse)) "Se está guardando lo que escuchas. Pon música y vuelve más tarde."
            else "Falta conectar la música para guardar lo que escuchas.", ui.cond, 15f, Ui.DIM).apply { setPadding(0, ui.dp(4), 0, ui.dp(10)) })
        if (!Player.enabled(this@musicPulse)) addView(ui.primary("Conectar música").apply { setOnClickListener { askNotificationAccess(ui) } })
    }
    return ui.plateCard().apply {
        addView(ui.text("Tu semana en música", ui.condSemi, 19f, Ui.HEAD))
        val line = I18n.tr(this@musicPulse, "{} min escuchados").replace("{}", w.minutes.toString()) +
            if (w.topArtist.isNotBlank()) " · " + w.topArtist else ""
        addView(ui.text(line, ui.cond, 15f, Ui.DIM).apply { maxLines = 2; setPadding(0, ui.dp(4), 0, ui.dp(10)) })
        addView(ui.primary("Crear afiche").apply {
            setOnClickListener {
                val acc = ui.accent
                io.execute { val f = ShareArt.save(this@musicPulse, ShareArt.poster(this@musicPulse, "SEMANA ${TourLog.weekNumber()}", "SETLIST DE LA SEMANA",
                    TourLog.week(this@musicPulse), acc), "afiche"); onUi { ShareArt.share(this@musicPulse, f, "Afiche de la semana") } }
            }
        })
    }
}

/** En Xiaomi: «Completa tu HyperOS» lleva al escenario Líquido (vista previa, aplicar y deshacer). */
private fun MainActivity.hyperOsCard(): View? {
    if (!AddFlow.isXiaomi() || Prefs.theme(this) == Themes.LIQUIDO) return null
    val look = Gallery.ALL.firstOrNull { it.id == "liquido" } ?: return null
    return ui.plateCard().apply {
        isClickable = true
        addView(ui.text("Completa tu HyperOS", ui.condSemi, 19f, Ui.HEAD))
        addView(ui.text("Widgets, fondo y reloj en reposo con vidrio líquido, a juego con tu sistema.", ui.cond, 15f, Ui.DIM)
            .apply { setPadding(0, ui.dp(4), 0, ui.dp(10)) })
        addView(ui.primary("Ver cómo queda").apply { setOnClickListener { openLook(look) } })
    }
}

// ------------------------------------------------------------------ Estilo (editor unificado)

/** Pestañas de Estilo con su propia muestra grande. */
private val BIG_STAGE = setOf("estilo", "fondo")
internal val STYLE_TABS = listOf("estilo" to "Temas", "acento" to "Acento", "fondo" to "Fondos", "iconos" to "Íconos", "letra" to "Letra", "auto" to "Automático")

/** Parte fija de arriba en Estilo: vista previa, «Deshacer» y las pestañas cortas.
 *  La vista previa se deja puesta entre un toque y otro (sacarla reinicia el video). */
internal fun MainActivity.styleSticky(sb: android.widget.FrameLayout) {
    // «Temas» y «Fondos» traen su propia vista previa grande: aquí solo van las pestañas
    if (styleTab in BIG_STAGE) {
        sb.removeAllViews()
        sb.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, ui.dp(6), 0, 0)
            addView(styleChips())
            addView(View(this@styleSticky).apply { setBackgroundColor(Ui.veil(0x12)) }, LinearLayout.LayoutParams(-1, ui.dp(1)))
        })
        return
    }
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
    // Al bajar, la vista previa se pliega y deja más espacio a los controles; al volver arriba, reaparece.
    // Solo se pliega si sobra contenido, y se compensa el desplazamiento para que nada salte bajo el dedo (A2).
    val topRow = top
    val boxRef = box
    scroll?.setOnScrollChangeListener { v, _, y, _, _ ->
        if (screen != "main" || Prefs.navTab(this) != 2 || styleTab in BIG_STAGE) return@setOnScrollChangeListener
        val sv = v as android.widget.ScrollView
        val h = topRow.height
        val spare = (sv.getChildAt(0)?.height ?: 0) - sv.height
        if (topRow.visibility == View.VISIBLE && h > 0 && y > h + ui.dp(48) && spare > h + ui.dp(96)) {
            // Se compensa exacto (lo que se va menos la fila corta que aparece), en el mismo cuadro (N3)
            val fold = boxRef.findViewWithTag<View>("foldRow")
            fold?.measure(View.MeasureSpec.makeMeasureSpec(boxRef.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
            val delta = h - (fold?.measuredHeight ?: 0)
            topRow.visibility = View.GONE; fold?.visibility = View.VISIBLE
            sv.scrollBy(0, -delta)
        } else if (topRow.visibility != View.VISIBLE && y < ui.dp(2)) {
            topRow.visibility = View.VISIBLE
            boxRef.findViewWithTag<View>("foldRow")?.visibility = View.GONE
        }
    }
    if ((scroll?.scrollY ?: 0) < ui.dp(4)) top.visibility = View.VISIBLE
    while (top.childCount > 1) top.removeViewAt(1)
    while (box.childCount > 1) box.removeViewAt(1)
    val side = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, ui.dp(16), 0) }
    side.addView(ui.text(Themes.saved(this).name, ui.anton, 26f, Ui.HEAD).apply { maxLines = 1 })
    side.addView(ui.text("Toca la vista previa para verla en grande", ui.cond, 14f, Ui.DIM))
    // Si tienes varios widgets puestos: cuál se ve en la vista previa
    val placedKinds = WidgetCatalog.ALL.filter { it.placed(this) }
    if (placedKinds.size > 1) {
        val cur = WidgetCatalog.byId(previewChoice())
        side.addView(ui.textButton(I18n.tr(this, "Ver: {}").replace("{}", I18n.tr(this, cur?.name ?: "Completo")) + " ›").apply {
            setTextColor(ui.accentText)
            setOnClickListener {
                ui.sheet("¿Cuál widget ver?", items = placedKinds.map { I18n.tr(this@styleSticky, it.name) }, onItem = { i ->
                    previewPick = placedKinds[i].id; updatePreview(); styleSticky(sb); I18n.translateTree(this@styleSticky, sb)
                })
            }
        }, LinearLayout.LayoutParams(-2, -2))
    }
    val snap = styleSnap
    if (snap != null && snap != Backup.shareCode(this)) side.addView(ui.secondary("Deshacer cambios").apply {
        setOnClickListener {
            Backup.restoreStyle(this@styleSticky, snap); Graphics.clearIcons()
            WidgetUpdates.updateAll(this@styleSticky)
            Player.updateAll(this@styleSticky); Stage.changed(this@styleSticky)
            toast("Estilo como estaba"); build()
        }
    }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(10) })
    top.addView(side, LinearLayout.LayoutParams(0, -2, 1f))
    // Plegado: el nombre del estilo, «Ver arriba» y «Deshacer» siguen a mano (B6)
    box.addView(LinearLayout(this).apply {
        tag = "foldRow"; orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        visibility = if (topRow.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        setPadding(ui.dp(16), 0, ui.dp(8), 0)
        addView(ui.text(Themes.saved(this@styleSticky).name, ui.anton, 20f, Ui.HEAD).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(ui.textButton("Ver la vista previa").apply { setTextColor(ui.accentText)
            setOnClickListener { v -> scroll?.scrollTo(0, 0); topRow.visibility = View.VISIBLE; (v.parent as? View)?.visibility = View.GONE } },
            LinearLayout.LayoutParams(-2, -2))
        if (snap != null && snap != Backup.shareCode(this@styleSticky)) addView(ui.textButton("Deshacer").apply { setTextColor(ui.accentText)
            setOnClickListener {
                Backup.restoreStyle(this@styleSticky, snap); Graphics.clearIcons()
                WidgetUpdates.updateAll(this@styleSticky)
                Player.updateAll(this@styleSticky); Stage.changed(this@styleSticky)
                toast("Estilo como estaba"); build()
            } }, LinearLayout.LayoutParams(-2, -2))
    })
    box.addView(styleChips())
    box.addView(View(this).apply { setBackgroundColor(Ui.veil(0x12)) }, LinearLayout.LayoutParams(-1, ui.dp(1)))
}

internal fun MainActivity.styleView(col: LinearLayout) {
    if (styleSnap == null) styleSnap = Backup.shareCode(this)
    col.setPadding(0, ui.dp(12), 0, ui.dp(24))
    // El contenido de la pestaña va en su propia caja: al cambiar de pestaña se rehace solo ella
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    fillStyleTab(box)
    stateCards["styleTab"] = java.lang.ref.WeakReference(box)
    col.addView(box, LinearLayout.LayoutParams(-1, -2))
}

/** Las tarjetas de la pestaña de Estilo elegida. */
internal fun MainActivity.fillStyleTab(col: LinearLayout) {
    col.removeAllViews()
    col.tag = styleTab   // qué pestaña tiene dentro (para no rehacerla dos veces)
    when (styleTab) {
        "acento" -> col.addView(plate { accentPlate() })
        "fondo" -> wallsView(col)
        "iconos" -> { col.addView(plate { iconStylePlate() }); if (Prefs.labOn(this)) col.addView(plate { phoneIconsPlate() }) }
        "letra" -> col.addView(plate { themePlate("letra") })
        "auto" -> col.addView(plate { rulesPlate() })
        else -> themesView(col)
    }
    I18n.translateTree(this, col)
}

/** Las 6 pestañas de Estilo, en dos filas de 3 (todas a la vista, sin deslizar) y de 48 dp. */
internal fun MainActivity.styleChips(): View {
    val chips = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(14), ui.dp(4), ui.dp(14), ui.dp(8)) }
    STYLE_TABS.chunked(3).forEach { three ->
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        three.forEachIndexed { n, (id, label) ->
            r.addView(ui.option(label, id == styleTab).apply {
                textSize = 15f; setPadding(ui.dp(6), 0, ui.dp(6), 0); ui.fitText(this, 15, 12)
                contentDescription = I18n.tr(this@styleChips, label); isSelected = id == styleTab
                tabRole(this)
                setOnClickListener { styleTab = id }
            }, LinearLayout.LayoutParams(0, ui.dp(48), 1f).apply { if (n > 0) marginStart = ui.dp(6) })
        }
        chips.addView(r, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    }
    stateCards["styleChips"] = java.lang.ref.WeakReference(chips)
    return chips
}

/** Al cambiar de pestaña: su contenido y las pestañas marcadas, nada más (se llama una vez en onCreate). */
internal fun MainActivity.observeStyleState() {
    lifecycleScope.launch {
        repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            var prev = style.state.value
            style.state.collect { s ->
                if (s.tab == prev.tab) return@collect
                prev = s
                val box = stateCards["styleTab"]?.get() as? LinearLayout
                if (screen != "main" || Prefs.navTab(this@observeStyleState) != 2 || box?.isAttachedToWindow != true) return@collect
                if (box.tag == s.tab) return@collect   // ya la armó una construcción completa (p. ej. al llegar desde otra pantalla)
                fillStyleTab(box)
                // La parte fija cambia con la pestaña: «Temas» no lleva la vista previa pequeña
                stickyBox?.let { sb -> styleSticky(sb); I18n.translateTree(this@observeStyleState, sb) }
                scroll?.post { scroll?.scrollTo(0, 0) }
            }
        }
    }
}

/** Estilo de íconos: las 5 opciones con una muestra de verdad (PE-2: antes eran dos controles). */
internal fun MainActivity.iconStylePlate(): View {
    val card = ui.plateCard()
    val mode = Prefs.iconMode(this)
    card.addView(ui.sectionTitle("Íconos", I18n.tr(this, IconStyles.name(mode))))
    card.addView(ui.note(if (Prefs.labOn(this)) "Para el Completo y los widgets de Apps (y el tema del teléfono, abajo)." else "Para el Completo y los widgets de Apps."))
    val sample = (0 until Prefs.SLOTS).map { Prefs.app(this, it) }.firstOrNull { it.isNotBlank() } ?: packageName
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    IconStyles.NAMES.forEachIndexed { m, name ->
        val on = m == mode
        row.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true; background = ui.rowBg(on); setPadding(0, ui.dp(8), 0, ui.dp(6))
            contentDescription = I18n.tr(this@iconStylePlate, "Íconos {}").replace("{}", I18n.tr(this@iconStylePlate, name)); isSelected = on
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
                WidgetUpdates.updateAll(this@iconStylePlate); refreshCard(card)
            }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { if (m > 0) marginStart = ui.dp(4) })
    }
    card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    return card
}

// ------------------------------------------------------------------ Música y Ajustes

/** Una sección de Música o Ajustes que se abre como pantalla propia (en vez de plegables). */
internal class Page(val key: String, val tab: Int, val title: String, val icon: Int,
                    val sub: (MainActivity) -> String, val make: (MainActivity) -> View)

internal val PAGES: List<Page> = listOf(
    Page("reproductor", 3, "Conexión y aspecto", R.drawable.ic_music,
        { a -> if (Player.enabled(a)) Apps.label(a, Prefs.musicApp(a)).ifBlank { I18n.tr(a, "Activo") } else I18n.tr(a, "Conectar ›") }, { it.playerPlate() }),
    Page("temporizador", 3, "Temporizador", R.drawable.ic_moon,
        { a -> if (SleepTimer.left(a) > 0) I18n.tr(a, "{} min").replace("{}", SleepTimer.left(a).toString()) else I18n.tr(a, "Apagado") }, { it.sleepPlate() }),
    Page("fondovivo", 3, "Escena con música", R.drawable.ic_video,
        { a -> I18n.tr(a, if (Prefs.liveStage(a)) "Encendido" else "Apagado") }, { it.stagePlate() }),
    Page("semana", 3, "Tu semana", R.drawable.ic_stat,
        { a -> if (Prefs.tourLog(a)) I18n.tr(a, "{} min esta semana").replace("{}", TourLog.week(a).minutes.toString()) else I18n.tr(a, "Apagado") }, { it.weekPlate() }),
    Page("comparte", 3, "Comparte", R.drawable.ic_share, { a -> I18n.tr(a, "Entrada, afiches y diseño") }, { it.sharePlate() }),
    Page("conciertos", 3, "Conciertos", R.drawable.ic_ticket, { a -> I18n.tr(a, "Tus artistas en tu ciudad") }, { it.concertsPlate() }),
    Page("plus", 4, "Glassbloom Plus", R.drawable.ic_key, { a -> plusStatus(a) }, { it.plusPlate() }),
    Page("apariencia", 4, "Apariencia e idioma", R.drawable.ic_palette,
        { a -> I18n.tr(a, if (Prefs.appLookAuto(a)) "Automático" else AppLook.of(Prefs.appLook(a)).label) }, { it.appearancePlate(true) }),
    // Batería: el modo (Ahorro / Equilibrado / Todo), lo que gasta ahora y la hora en vivo
    Page("vidrio", 4, "Vidrio líquido", R.drawable.ic_tile_liquido,
        { a -> I18n.tr(a, glassLevelLabel(Prefs.glassLevel(a))) }, { it.glassPage() }),
    Page("rendimiento", 4, "Batería", R.drawable.ic_bolt,
        { a -> I18n.tr(a, batteryModeLabel(Prefs.batteryMode(a))) }, { it.batteryPlate() }),
    Page("carga", 4, "Animación de carga", R.drawable.ic_bolt, { a -> I18n.tr(a, Charge.style(a).name) }, { it.chargePlate() }),
    Page("botones", 4, "Botones del centro de control", R.drawable.ic_grid, { a -> I18n.tr(a, "Dormir, música, estilo, siempre activa y más") }, { it.tilesPlate() }),
    // Una sola página para la pantalla en reposo: siempre activa (sobre el bloqueo) y al cargar (protector)
    Page("reposo", 4, "Pantalla en reposo", R.drawable.ic_moon,
        { a -> I18n.tr(a, "Siempre activa y al cargar") }, { it.restPlate() }),
    Page("ayuda", 4, "Copias, ayuda y más", R.drawable.ic_help, { a -> I18n.tr(a, "Copias, guía y privacidad") }, { it.helpPlate() }),
    Page("lab", 4, "Laboratorio", R.drawable.ic_flask, { a -> I18n.tr(a, "Tema de íconos del teléfono") }, { it.labPlate() }))

/** Abre una sección como pantalla propia, recordando de dónde vienes. */
internal fun MainActivity.openPage(key: String) {
    val p = PAGES.firstOrNull { it.key == key } ?: return
    if (screen != "p:$key") pushNav()
    screen = "p:$key"; Prefs.setNavTab(this, p.tab)
    build(); scroll?.post { scroll?.scrollTo(0, 0) }
}

internal fun MainActivity.pageView(key: String, col: LinearLayout) {
    val p = PAGES.firstOrNull { it.key == key } ?: run { screen = "main"; col.post { build() }; return }
    col.addView(backHeader(p.title, backLabel()))
    col.addView(plate {
        p.make(this).also { v ->
            // El título ya está arriba: se oculta el de la tarjeta
            // (solo la fila del título: en páginas que reúnen varias tarjetas, la primera no debe desaparecer entera)
            (v.findViewWithTag<View>("titleCol")?.parent as? View)?.takeIf { it.parent === v }?.visibility = View.GONE
        }
    })
}

/** Lista de filas que abren cada sección (Música y Ajustes, IA-9). */
private fun MainActivity.pageList(col: LinearLayout, tab: Int) {
    val card = ui.plateCard()
    // El Laboratorio aparece si está encendido o tras una semana de uso (no distrae al empezar)
    PAGES.filter { it.tab == tab && (it.key != "lab" || labVisible()) }.forEachIndexed { n, p ->
        if (n > 0) card.addView(View(this).apply { setBackgroundColor(Ui.veil(0x0F)) }, LinearLayout.LayoutParams(-1, ui.dp(1)))
        card.addView(ui.actionRow(p.title, p.icon, p.sub(this)).apply { setOnClickListener { openPage(p.key) } })
    }
    col.addView(card)
}

private fun MainActivity.labVisible(): Boolean = Prefs.labOn(this) || try {
    Now.ms() - packageManager.getPackageInfo(packageName, 0).firstInstallTime > 7 * 24 * 3600_000L
} catch (e: Exception) { true }

internal fun MainActivity.musicView(col: LinearLayout) {
    col.addView(tabHeader("Música", if (Player.enabled(this)) I18n.tr(this, "Conectada") else I18n.tr(this, "Falta conectar")))
    pageList(col, 3)
}

internal fun MainActivity.settingsView(col: LinearLayout) {
    col.addView(tabHeader("Ajustes"))
    val pending = Ready.pending(this)
    col.addView(ui.plateCard().apply {
        addView(ui.actionRow("Revisión", if (pending == 0) R.drawable.ic_check else R.drawable.ic_warn,
            if (pending == 0) I18n.tr(this@settingsView, "Permisos y diagnóstico al día")
            else I18n.tr(this@settingsView, "{} por revisar").replace("{}", pending.toString())).apply { setOnClickListener { openReady() } })
    })
    pageList(col, 4)
}

/** Laboratorio (EX-1, EX-2): lo experimental aparte, con aviso y forma de opinar. */
internal fun MainActivity.labPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Laboratorio"))
    card.addView(ui.note("Funciones en prueba: pueden fallar en algunos teléfonos. Puedes apagarlas cuando quieras."))
    card.addView(switchRow("Funciones experimentales", Prefs.labOn(this)) { on ->
        Prefs.setLabOn(this, on)
        refreshCard(card)
    })
    if (!Prefs.labOn(this)) { card.addView(ui.note("Apagadas: el tema de íconos del teléfono no se muestra.")); return card }
    card.addView(ui.actionRow("Tema de íconos para todo el teléfono", R.drawable.ic_image, I18n.tr(this, "En Estilo › Íconos")).apply {
        setOnClickListener { styleTab = "iconos"; goTab(2) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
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
                LinearLayout.LayoutParams(-2, -2))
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
        setOnClickListener { host.removeView(bar); act() } }, LinearLayout.LayoutParams(-2, -2))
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
    val field = ui.edit().apply {
        hint = I18n.tr(this@feedbackSheet, "Qué te gustó, qué falló o qué falta"); minLines = 4; gravity = Gravity.TOP
    }
    ui.sheet("Contar cómo te fue", content = ui.boxed(field), actions = listOf("Enviar" to {
        val t = field.text.toString().trim()
        if (t.isNotEmpty()) try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Glassbloom ${BuildConfig.VERSION_NAME}")
                putExtra(Intent.EXTRA_TEXT, t + "\n\n— Glassbloom ${BuildConfig.VERSION_NAME} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}")
            }, I18n.tr(this, "Enviar con")))
        } catch (e: Exception) { ErrorLog.quiet(e, "Nav:613") }
    }), dismissLabel = "Cancelar")
}

/**
 * Redibuja solo las tarjetas que dependen de lo que cambió en [WidgetsModel]: la copia →
 * aspecto y capas; la capa abierta → capas; el filtro → la lista. Se llama una vez en onCreate.
 */
internal fun MainActivity.observeWidgetsState() {
    lifecycleScope.launch {
        repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            var prev = widgets.state.value
            widgets.state.collect { s ->
                val keys = buildList {
                    if (s.copy != prev.copy) { add("look"); add("layers"); add("apps") }
                    else if (s.layer != prev.layer) add("layers")
                    if (s.filter != prev.filter) add("list")
                }
                prev = s
                for (k in keys) {
                    val card = stateCards[k]?.get() ?: continue
                    // Solo si sigue en pantalla (si no, la próxima construcción ya la arma al día)
                    if (card.isAttachedToWindow && card.parent != null) refreshCard(card)
                }
            }
        }
    }
}

/** Anota la tarjeta [card] bajo [key] para que [observeWidgetsState] la rehaga sola. */
internal fun MainActivity.stateCard(key: String, card: View): View { stateCards[key] = java.lang.ref.WeakReference(card); return card }

/** Cambia la tarjeta del pulso musical en Inicio por la que toca ahora (o la quita), sin rehacer Inicio. */
private fun MainActivity.swapPulse(old: View) {
    val parent = old.parent as? android.view.ViewGroup ?: run { build(); return }
    val i = parent.indexOfChild(old)
    parent.removeViewAt(i)
    musicPulse()?.let { fresh -> I18n.translateTree(this, fresh); parent.addView(fresh, i) }
}
