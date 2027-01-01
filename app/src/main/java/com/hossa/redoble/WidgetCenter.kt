package com.hossa.redoble

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * Centro de widgets (auditoría IA-1…4, WG-2, WG-4, WG-7): las 20 piezas siempre
 * visibles con su vista previa y estado, y una ficha por widget con TODO lo suyo.
 */
object WidgetCatalog {
    class Kind(
        val id: String, val name: String, val desc: String, val size: String, val cats: Set<String>,
        val cls: Class<*>, val preview: Int, val uses: List<String> = emptyList(), val more: String = ""
    ) {
        fun placed(ctx: Context) = AddFlow.count(ctx, cls) > 0
    }

    val ALL: List<Kind> = listOf(
        Kind("full", "Completo", "Hora, clima, música y apps, todo junto.", "4×4", setOf("hora", "musica", "util"),
            RockWidget::class.java, R.layout.preview_full, listOf("ciudad", "musica"),
            "El widget grande: cabecera con fecha y hora, clima, la canción que suena y tus apps. Se arma con plantillas o pieza por pieza."),
        Kind("clock", "Hora y clima", "Día, fecha, hora, clima y batería.", "4×2", setOf("hora"),
            ClockWidget::class.java, R.layout.preview_clock, listOf("ciudad")),
        Kind("apps", "Apps", "Tus apps; se acomodan al tamaño.", "4×1 a 4×4", setOf("util"),
            AppsWidget::class.java, R.layout.preview_apps, emptyList(),
            "Puedes poner varias copias, cada una con su grupo de apps (por ejemplo «Trabajo» y «Música»)."),
        Kind("player", "Reproductor", "La canción que suena, con sus botones.", "4×1 a 4×2", setOf("musica"),
            PlayerWidget::class.java, R.layout.preview_player, listOf("musica")),
        Kind("mini", "Mini", "Día, fecha y batería en un cuadrito.", "1×1", setOf("hora"),
            MiniWidget::class.java, R.layout.preview_mini),
        Kind("week", "Mi semana", "Cuánto escuchaste y tu artista de la semana.", "4×2", setOf("musica"),
            WeekWidget::class.java, R.layout.preview_week, listOf("musica", "historial")),
        Kind("smart", "Pila inteligente", "Lo que importa ahora: música, tu evento, tu show, dormir o la hora.", "4×2", setOf("util", "musica"),
            SmartWidget::class.java, R.layout.preview_smart, listOf("musica", "agenda"),
            "Cambia sola: música mientras suena, el temporizador de dormir, tu próximo evento (3 h antes), el Cartel cuando faltan 3 días o menos, y si no, la hora."),
        Kind("agenda", "Agenda", "Tus eventos de hoy y mañana.", "4×2", setOf("util"),
            AgendaWidget::class.java, R.layout.preview_agenda, listOf("agenda")),
        Kind("pixel", "Píxel", "Reloj de puntos LED, batería y la canción.", "4×2", setOf("hora"),
            PixelWidget::class.java, R.layout.preview_pixel, listOf("musica")),
        Kind("headline", "Titular", "Hora con degradado y el clima en una frase.", "4×2", setOf("hora"),
            HeadlineWidget::class.java, R.layout.preview_headline, listOf("ciudad"),
            "El degradado de la hora sale con «Hora y batería en vivo» encendida (Ajustes › Hora y batería en vivo); sin ella, la hora va en el color de acento."),
        Kind("poster", "Cartel · Próximo show", "Cuenta regresiva para tu próximo concierto.", "4×2", setOf("util", "musica"),
            PosterWidget::class.java, R.layout.preview_poster, listOf("agenda")),
        Kind("pedal", "Pedalera", "Aleatorio, repetir, dormir y me gusta como pedales.", "4×2", setOf("musica"),
            PedalWidget::class.java, R.layout.preview_pedal, listOf("musica"),
            "DIST = aleatorio · DELAY = repetir (todo o una) · REVERB = dormir en 30 min · BOOST = guardar la canción (y «me gusta» si tu app lo permite)."),
        Kind("band", "Banda del día", "Una banda nueva de rock cada día.", "4×2", setOf("musica"),
            BandWidget::class.java, R.layout.preview_band, emptyList(),
            "Primero salen las parecidas a lo que más escuchas (si guardas tu historial). «Escuchar» la busca en tu app de música o en YouTube Music."),
        Kind("golden", "Hora dorada", "Cuánta luz queda y cuándo empieza la hora dorada.", "4×2", setOf("hora"),
            GoldenWidget::class.java, R.layout.preview_golden, listOf("ciudad")),
        Kind("sleep", "Para dormir", "Música hasta dormir: 15, 30 o 45 minutos.", "2×2", setOf("musica"),
            SleepWidget::class.java, R.layout.preview_sleep, listOf("musica")),
        // Vidrio líquido (19.11): siguen Ajustes › Vidrio líquido (Sutil, Marcado o Extremo)
        Kind("lens", "Reloj lente", "La hora con una gota de vidrio que se mueve.", "4×2", setOf("hora"),
            LensClockWidget::class.java, R.layout.preview_lens, listOf("ciudad"),
            "En modo Máximo (Ajustes › Batería), la gota de la derecha se mueve como líquido mientras ves la pantalla de inicio; en los demás modos queda quieta. La hora es el reloj del sistema: avanza sola y no gasta."),
        Kind("vial", "Batería en frasco", "La batería como líquido en un frasco de vidrio.", "2×2", setOf("util"),
            VialBatteryWidget::class.java, R.layout.preview_vial, emptyList(),
            "Verde con carga, ámbar en la mitad y rojo con poca. Al cargar aparecen el rayo y más burbujas."),
        Kind("bubble", "Clima burbuja", "El clima dentro de una pompa iridiscente.", "2×2", setOf("hora"),
            BubbleWeatherWidget::class.java, R.layout.preview_bubble, listOf("ciudad")),
        Kind("glassplayer", "Reproductor de cristal", "La carátula bajo un cristal y botones de vidrio.", "4×2", setOf("musica"),
            GlassPlayerWidget::class.java, R.layout.preview_glassplayer, listOf("musica")),
        Kind("custom", "Mi widget", "Tu propio widget, armado por capas.", "4×2", setOf("musica", "hora", "util"),
            CustomWidget::class.java, R.layout.preview_custom, listOf("musica"),
            "Elige qué capas lleva (carátula, canción, artista, hora, fecha, batería, clima o un texto tuyo), en qué orden y cómo se ven."),
        Kind("vinyl", "Vinilo", "Tu canción en un tocadiscos de cristal.", "4×2", setOf("musica"),
            VinylWidget::class.java, R.layout.preview_vinyl, listOf("musica"),
            "La carátula es la etiqueta del disco y el brazo avanza con la canción. Mientras suena, el disco gira; puedes dejarlo quieto si prefieres ahorrar batería."),
        Kind("habit", "Hábitos", "Tu racha y el mapa de tus días.", "4×2", setOf("util"),
            HabitWidget::class.java, R.layout.preview_habit, emptyList(),
            "Marca el día con un toque en el botón, sin abrir la app; otro toque lo quita. Puedes poner uno por cada hábito."),
        Kind("count", "Cuenta regresiva", "Los días que faltan, con tu foto de fondo.", "4×2", setOf("util"),
            CountWidget::class.java, R.layout.preview_count, emptyList(),
            "Cumpleaños, viajes, conciertos… Las que se repiten cada año vuelven a empezar solas. Puedes poner una por cada fecha."),
        Kind("month", "Calendario del mes", "El mes completo, con hoy resaltado.", "4×2", setOf("hora", "util"),
            MonthWidget::class.java, R.layout.preview_month, listOf("agenda"),
            "Las flechas muestran otros meses; al día siguiente vuelve solo al actual. Con permiso de tu agenda, un punto marca los días con eventos."),
        Kind("notes", "Notas y tareas", "Una nota o una lista que marcas ahí mismo.", "4×2", setOf("util"),
            NotesWidget::class.java, R.layout.preview_notes, emptyList(),
            "Toca una tarea para marcarla y «+» para agregar más. Estíralo para ver más tareas. Puedes poner uno por cada lista."),
        Kind("clocks", "Dos relojes", "La hora en dos ciudades y tu próxima alarma.", "4×2", setOf("hora"),
            ClocksWidget::class.java, R.layout.preview_clocks, emptyList(),
            "Cada ciudad con su cielo de día o de noche. La alarma sale si el widget tiene alto suficiente."),
        Kind("flip", "Reloj de tarjetas", "La hora en dos tarjetas partidas, estilo retro.", "4×2", setOf("hora"),
            FlipClockWidget::class.java, R.layout.preview_flip, emptyList(),
            "Como los relojes de un aeropuerto antiguo. Elige tarjetas negras, blancas o de tu color. Tócalo para abrir tus alarmas."),
        Kind("photo", "Foto", "Tu foto en un marco de instantánea o de cámara retro.", "2×2", setOf("util"),
            PhotoFrameWidget::class.java, R.layout.preview_photo, emptyList(),
            "Escríbele una frase y ponle la fecha. Puedes poner uno por cada foto."),
        Kind("moon", "Luna y sol", "La fase de la luna de hoy, el amanecer y el atardecer.", "4×2", setOf("hora"),
            MoonWidget::class.java, R.layout.preview_moon, listOf("ciudad"),
            "La luna se calcula en tu teléfono, sin internet. El amanecer y el atardecer salen de tu ciudad."),
        Kind("focus", "Enfoque", "Estudia o trabaja por tandas, con descansos.", "2×2", setOf("util"),
            FocusWidget::class.java, R.layout.preview_focus, emptyList(),
            "Empieza, pausa y reinicia desde el widget. Al terminar cada tanda te avisa y te propone descansar."),
        Kind("year", "Tu año", "Cuánto va del año, con un punto por día.", "4×2", setOf("hora", "util"),
            YearWidget::class.java, R.layout.preview_year, emptyList(),
            "El punto blanco es hoy. También puedes verlo como una barra."),
        Kind("phone", "Estado del teléfono", "Espacio, memoria y batería de un vistazo.", "4×2", setOf("util"),
            PhoneWidget::class.java, R.layout.preview_phone, emptyList(),
            "Se actualiza cada media hora para no gastar batería. Tócalo para ver qué ocupa espacio."),
        Kind("folders", "Carpetas de apps", "Cuatro apps en una carpeta de cristal; las demás, a un toque.", "2×2", setOf("util"),
            FoldersWidget::class.java, R.layout.preview_folders, emptyList(),
            "Se arman solas según el tipo de cada app, y las cambias cuando quieras. Estíralo para ver dos o cuatro carpetas juntas."),
        Kind("star", "Apps destacadas", "Unas apps grandes y otras pequeñas, en cristal.", "4×2", setOf("util"),
            StarAppsWidget::class.java, R.layout.preview_star, emptyList(),
            "Tres diseños: una protagonista, dos grandes o mosaico. Tú eliges qué app va en grande, o que crezcan solas las que más abres."),
        Kind("drops", "Accesos en gotas", "Tus apps, cada una en una gota de vidrio.", "4×1", setOf("util"),
            DropsDockWidget::class.java, R.layout.preview_drops, emptyList(),
            "Muestra tus apps, o las que elijas solo para él. Estíralo para que quepan más: hasta 6 por fila y 4 filas (20 apps); angosto, van 2 por fila. Toca una gota con «+» para elegir su app."))

    fun byId(id: String) = ALL.firstOrNull { it.id == id }
    fun placedCount(ctx: Context) = ALL.count { it.placed(ctx) }
}

/** Vista previa de un widget (el mismo diseño que muestra la lista de widgets del teléfono). */
/** Quita los toques de una vista y de todo lo que tiene adentro (vistas previas que son solo imagen). */
internal fun inert(v: View) {
    v.isClickable = false; v.isLongClickable = false; v.isFocusable = false
    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) inert(v.getChildAt(i))
}

internal fun MainActivity.widgetPreview(k: WidgetCatalog.Kind, hDp: Int): View {
    val frame = FrameLayout(this).apply {
        background = ui.rect(if (Ui.light) Color.parseColor("#232A3D") else Ui.WELL, 14f, Ui.veil(0x14), 1f)
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) { outline.setRoundRect(0, 0, view.width, view.height, ui.dp(14).toFloat()) }
        }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8))
    }
    // Mientras se dibuja el de verdad: el diseño de la lista del sistema, a escala fija (no crece con la letra grande).
    // Cada uno en su propio turno: 22 seguidos trababan la pestaña al abrirla
    frame.post {
        if (frame.childCount == 0 && alive()) try {
            val v = LayoutInflater.from(fixedFontContext()).inflate(k.preview, frame, false)
            val square = k.size == "1×1" || k.size == "2×2"
            frame.addView(v, FrameLayout.LayoutParams(if (square) ui.dp(hDp - 16) else -1, -1, Gravity.CENTER))
        } catch (e: Exception) { ErrorLog.quiet(e, "WidgetCenter:99") }
    }
    frame.layoutParams = LinearLayout.LayoutParams(-1, ui.dp(hDp))
    // El widget real, con tu estilo, tu acento y tus datos (WG: vistas previas que muestran tu personalización)
    val (wDp, hWDp) = previewSize(k, this)
    val app = applicationContext
    io.execute {
        val key = k.id + "|" + (Backup.shareCode(app) + Prefs.glassLevel(app) + LiquidGlass.ink(app)).hashCode() + "|" + (Now.ms() / (if (k.id in setOf("mini", "pixel", "headline", "golden", "clock")) 60_000 else 300_000))
        val rv = previewCache[k.id]?.takeIf { it.first == key }?.second
            ?: Kit.previewViews(app, k.id, wDp, hWDp)?.also { previewCache[k.id] = key to it }
        // Solo se guarda lo del estilo de ahora: lo viejo se suelta
        previewCache.entries.removeIf { !it.value.first.contains("|" + key.substringAfter("|")) }
        if (rv != null) onUi {
            try {
                val real = rv.apply(app, frame)
                // Es una imagen a escala del widget: TalkBack la lee como una sola cosa y sus botones en miniatura
                // no reaccionan (antes un toque en la vista previa de Gotas abría el selector de apps)
                real.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                inert(real)
                val d = resources.displayMetrics.density
                val wPx = (wDp * d).toInt(); val hPx = (hWDp * d).toInt()
                val holder = FrameLayout(this).apply { pivotX = 0f; pivotY = 0f; addView(real, FrameLayout.LayoutParams(wPx, hPx)) }
                frame.post {
                    val fw = (frame.width - frame.paddingLeft - frame.paddingRight).coerceAtLeast(1)
                    val fh = (frame.height - frame.paddingTop - frame.paddingBottom).coerceAtLeast(1)
                    val sc = minOf(fw.toFloat() / wPx, fh.toFloat() / hPx).takeIf { it.isFinite() && it > 0f } ?: 1f
                    holder.scaleX = sc; holder.scaleY = sc
                    holder.translationX = (fw - wPx * sc) / 2f; holder.translationY = (fh - hPx * sc) / 2f
                    frame.removeAllViews()
                    frame.addView(holder, FrameLayout.LayoutParams(wPx, hPx))
                    frame.addView(View(this).apply {
                        translationZ = 10f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                        fun target(): View? { var p = frame.parent as? View; while (p != null && !p.hasOnClickListeners()) p = p.parent as? View; return p }
                        setOnTouchListener { v, e ->
                            val t = target()
                            when (e.actionMasked) {
                                android.view.MotionEvent.ACTION_DOWN -> t?.isPressed = true
                                android.view.MotionEvent.ACTION_CANCEL -> t?.isPressed = false
                                android.view.MotionEvent.ACTION_UP -> { t?.isPressed = false; if (t != null) t.performClick() else v.performClick() }
                            }
                            true
                        }
                        // Sin tarjeta tocable (ficha): se abre en grande
                        setOnClickListener { previewPick = k.id; openFullPreview() }
                    }, FrameLayout.LayoutParams(-1, -1))
                }
            } catch (e: Throwable) { }
        }
    }
    return frame
}

private var fixedCtx: Pair<android.content.res.Configuration, Context>? = null
/** La pantalla con la letra a tamaño normal (las muestras no crecen con la letra grande). */
private fun MainActivity.fixedFontContext(): Context {
    val conf = android.content.res.Configuration(resources.configuration).apply { fontScale = 1f }
    fixedCtx?.takeIf { it.first == conf }?.let { return it.second }
    // Del contexto de la app, para no retener una pantalla cerrada
    return android.view.ContextThemeWrapper(applicationContext.createConfigurationContext(conf), R.style.Theme_Redoble).also { fixedCtx = conf to it }
}

/** Vistas previas reales ya dibujadas (se rehacen si cambia el estilo, o cada 1–5 minutos según el widget). */
internal val previewCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, android.widget.RemoteViews>>()

/** Tamaño en dp para la vista previa: el real de tu primera copia puesta (★3) o el típico de sus celdas. */
internal fun previewSize(k: WidgetCatalog.Kind, ctx: android.content.Context? = null): Pair<Int, Int> {
    if (ctx != null && k.id != "full") try {
        val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
        Kit.ids(ctx, k.cls).firstOrNull()?.let { id ->
            val (w, h) = Widgets.sizeDp(ctx, mgr, id)
            if (w > 40 && h > 40) return w to h
        }
    } catch (e: Exception) { ErrorLog.quiet(e, "WidgetCenter:157") }
    val m = Regex("(\\d)×(\\d)").find(k.size)
    val c = m?.groupValues?.get(1)?.toIntOrNull() ?: 4
    val r = m?.groupValues?.get(2)?.toIntOrNull() ?: 2
    return when {
        k.id == "full" -> 340 to 520
        c == 1 -> 90 to 90
        else -> (c * 85) to (r * 85)
    }
}

internal fun MainActivity.statusChip(on: Boolean): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
    addView(ui.dot(if (on) Ui.OK else Ui.GROOVE), LinearLayout.LayoutParams(ui.dp(8), ui.dp(8)))
    addView(ui.text(if (on) "En tu pantalla" else "No está puesto", ui.cond, 14f, if (on) Ui.OK else Ui.DIM).apply { setPadding(ui.dp(6), 0, 0, 0) })
}

// ------------------------------------------------------------------ pestaña Widgets

internal fun MainActivity.widgetCenter(col: LinearLayout) {
    col.addView(tabHeader("Widgets", I18n.tr(this, "{} de {} en tu pantalla").replaceFirst("{}", WidgetCatalog.placedCount(this).toString())
        .replaceFirst("{}", WidgetCatalog.ALL.size.toString())))
    // Aviso de HyperOS ANTES del primer intento (WG-1)
    if (AddFlow.isXiaomi() && AddFlow.xiaomiShortcutAllowed(this) != true) col.addView(ui.plateCard().apply {
        addView(LinearLayout(this@widgetCenter).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(this@widgetCenter).apply { setImageResource(R.drawable.ic_warn); imageTintList = android.content.res.ColorStateList.valueOf(ui.accentText) },
                LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)))
            addView(ui.text(I18n.tr(this@widgetCenter, "Para agregar desde aquí, Glassbloom necesita un permiso de {}").replace("{}", AddFlow.brand()),
                ui.condSemi, 17f, Ui.HEAD).apply { setPadding(ui.dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        })
        addView(ui.note("«Accesos directos en la pantalla de inicio», en Otros permisos."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
        addView(ui.primary("Dar el permiso").apply { setOnClickListener { openMiuiPermissions() } },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    })
    // Armar uno propio, o seguir con los guardados
    MyWidgets.purge(this)
    col.addView(ui.plateCard().apply {
        val n = MyWidgets.all(this@widgetCenter).size
        addView(ui.actionRow("Crear un widget", R.drawable.ic_add, if (n == 0) I18n.tr(this@widgetCenter, "Con plantillas, tus apps o desde cero")
            else I18n.tr(this@widgetCenter, "Mis widgets: {}").replace("{}", n.toString())).apply { setOnClickListener { openNewWidget() } })
    })
    // Filtros y lista: una sola tarjeta que se rehace sola al filtrar (N-6)
    col.addView(plate { stateCard("list", widgetList()) })

    // Datos que comparten varios widgets (IA-4)
    col.addView(ui.label("TUS DATOS"), LinearLayout.LayoutParams(-2, -2).apply { marginStart = ui.dp(22); topMargin = ui.dp(10); bottomMargin = ui.dp(8) })
    col.addView(plate { fold(weatherPlate(), "clima", Prefs.city(this).substringBefore(",").ifBlank { I18n.tr(this, "Escribir ciudad") + " ›" }) })
    col.addView(plate { fold(setlistPlate(), "apps") })
    col.addView(plate { fold(agendaDataPlate(), "agenda", if (Extras.hasCalendar(this)) "Permiso dado ✓" else "Sin permiso") })
    col.addView(ui.plateCard().apply {
        addView(ui.actionRow("Fechas especiales", R.drawable.ic_calendar, I18n.tr(this@widgetCenter, "Cumpleaños y aniversarios")).apply {
            setOnClickListener { ui.sheet(null, content = encorePlate(), dismissLabel = "Listo").setOnDismissListener { build() } }
        })
    })
}

/** Filtro y lista de widgets en dos columnas. */
private fun MainActivity.widgetList(): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val filters = listOf("todos" to "Todos", "puestos" to "En pantalla", "hora" to "Hora", "musica" to "Música", "util" to "Utilidad")
    box.addView(ui.segmented(filters, widgetFilter) { widgetFilter = it },
        LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(10)) })
    val shown = WidgetCatalog.ALL.filter { k ->
        when (widgetFilter) { "todos" -> true; "puestos" -> k.placed(this); else -> widgetFilter in k.cats }
    }
    if (shown.isEmpty()) box.addView(ui.plateCard().apply {
        addView(ui.text("Todavía no tienes widgets en tu pantalla.", ui.cond, 17f, Ui.HEAD))
        addView(ui.secondary("Ver todos").apply { setOnClickListener { widgetFilter = "todos" } },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    })
    shown.chunked(2).forEach { pair ->
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false; setPadding(ui.dp(12), 0, ui.dp(12), 0) }
        pair.forEachIndexed { n, k -> row.addView(widgetCard(k), LinearLayout.LayoutParams(0, -1, 1f).apply { if (n > 0) marginStart = ui.dp(8) }) }
        if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = ui.dp(8) })
        box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(8) })
    }
    return box
}

/** Tarjeta compacta de un widget (media columna). */
internal fun MainActivity.widgetCard(k: WidgetCatalog.Kind): View {
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = ui.plate(); setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10))
    }
    val on = k.placed(this)
    card.addView(widgetPreview(k, 84))
    card.addView(ui.text(k.name, ui.condSemi, 17f, Ui.HEAD).apply { maxLines = 1; ui.fitText(this, 17, 13) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    card.addView(ui.text(k.size, ui.cond, 14f, Ui.DIM))
    card.addView(statusChip(on), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(4) })
    card.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
    if (!on || k.id == "apps") card.addView(ui.primary(if (on) "Otra copia" else "Agregar").apply {
        contentDescription = I18n.tr(this@widgetCard, "Agregar") + " " + I18n.tr(this@widgetCard, k.name)
        setOnClickListener { MyWidgets.clearExpected(this@widgetCard); Picks.clearExpected(this@widgetCard, "folders"); PlacedWidgets.clearExpected(this@widgetCard); addWidget(k.cls) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    else card.addView(ui.secondary("Ajustar").apply {
        contentDescription = I18n.tr(this@widgetCard, "Ajustar") + " " + I18n.tr(this@widgetCard, k.name)
        setOnClickListener { openFicha(k.id) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    card.contentDescription = I18n.tr(this, k.name) + ", " + I18n.tr(this, if (on) "En tu pantalla" else "No está puesto") +
        ", " + k.size + ". " + I18n.tr(this, k.desc)
    card.isClickable = true
    card.setOnClickListener { openFicha(k.id) }
    return card
}

/** Agenda como dato compartido (Agenda, Pila, Cartel y Completo la usan). */
internal fun MainActivity.agendaDataPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Agenda"))
    card.addView(ui.note("La usan Agenda, Pila inteligente, Cartel y el Completo. Solo se lee en el teléfono."))
    if (!Extras.hasCalendar(this)) card.addView(ui.primary("Dar permiso de la agenda").apply {
        setOnClickListener { askCalendar() }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    else card.addView(ui.text("Permiso dado ✓", ui.cond, 16f, Ui.OK), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(10) })
    return card
}

// ------------------------------------------------------------------ ficha

internal fun MainActivity.openFicha(id: String) {
    if (screen != "w:$id") pushNav()
    screen = "w:$id"; Prefs.setNavTab(this, 1)
    build(); scroll?.post { scroll?.scrollTo(0, 0) }
}

/** Widgets que, al tocarlos en el inicio, abren su ficha (los demás son botones). */
internal val TAP_OPENS_FICHA = setOf("full", "clock", "mini", "week", "agenda", "pixel", "headline", "poster", "golden", "band", "habit", "count", "notes", "clocks", "photo", "moon", "focus", "year")

internal fun MainActivity.fichaView(id: String, col: LinearLayout) {
    val k = WidgetCatalog.byId(id) ?: run { screen = "main"; col.post { build() }; return }
    if (MyWidgets.isDesign(lookCopy)) lookCopy = -1
    val on = k.placed(this)
    col.addView(backHeader(k.name, backLabel()), 0)
    // Vista previa: el Completo en vivo (si ya estaba puesta, se queda donde está); los demás, su diseño
    if (k.id == "full") previewPlate().let { pv -> if (pv.parent !== col) { (pv.parent as? android.view.ViewGroup)?.removeView(pv); col.addView(pv) } }
    else col.addView(ui.plateCard().apply { addView(widgetPreview(k, 170)) })
    col.addView(ui.plateCard().apply {
        addView(LinearLayout(this@fichaView).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(statusChip(on), LinearLayout.LayoutParams(0, -2, 1f))
            addView(ui.text(k.size, ui.cond, 15f, Ui.DIM))
        })
        addView(ui.text(k.desc, ui.cond, 17f, Ui.HEAD), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        if (k.more.isNotBlank()) addView(ui.bodyText(k.more, Ui.MUTED, 14f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
        addView((if (on) ui.secondary("Agregar otra copia") else ui.primary("Agregar a mi pantalla")).apply {
            setOnClickListener { MyWidgets.clearExpected(this@fichaView); Picks.clearExpected(this@fichaView, "folders"); PlacedWidgets.clearExpected(this@fichaView); addWidget(k.cls) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
        if (on && k.id != "apps") addView(ui.note(if (k.id == "folders") "Para quitarlo: mantenlo presionado en tu inicio › Quitar. Tus apps no se tocan."
            else if (k.id in TAP_OPENS_FICHA) "Para quitarlo: mantenlo presionado en tu inicio › Quitar. Tocarlo abre esta ficha."
            else "Para quitarlo: mantenlo presionado en tu inicio › Quitar. Sus botones controlan la música o el temporizador."),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    })
    // Lo que necesita (IA-3, IA-8: se resuelve aquí mismo)
    if (k.uses.isNotEmpty()) col.addView(ui.plateCard().apply {
        addView(ui.sectionTitle("Lo que usa"))
        k.uses.forEach { u -> addView(needRow(u), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) }) }
    })
    // Los diseños guardados de este tipo, y si todo lo puesto sale de ellos, solo ellos
    if (k.id in MyWidgets.KINDS) designsPlate(k.id)?.let { col.addView(it) }
    val copies = Kit.ids(this, k.cls)
    val allDesigns = copies.isNotEmpty() && copies.all { MyWidgets.linkOf(this, it) != null }
    // Sus ajustes
    if (!allDesigns) when (k.id) {
        "full" -> { col.addView(plate { designPlate() }); col.addView(plate { headerExtrasPlate() }); col.addView(plate { setlistPlate() }) }
        "clock" -> col.addView(plate { clockWidgetPlate() })
        "apps" -> { if (on) col.addView(plate { appsWidgetsPlate() }); col.addView(plate { setlistPlate() }); col.addView(plate { iconStylePlate() }) }
        "player" -> { col.addView(plate { playerWidgetPlate() }); col.addView(plate { playerPlate() }) }
        "week" -> col.addView(plate { weekPlate() })
        "custom" -> col.addView(plate { stateCard("layers", layersPlate()) })
        "habit" -> col.addView(plate { habitPlate() })
        "count" -> col.addView(plate { countPlate() })
        "flip" -> col.addView(plate { flipPlate() })
        "photo" -> col.addView(plate { photoPlate() })
        "focus" -> col.addView(plate { focusPlate() })
        "year" -> col.addView(plate { yearPlate() })
        "month" -> col.addView(plate { monthPlate() })
        "notes" -> col.addView(plate { notesPlate() })
        "clocks" -> col.addView(plate { worldPlate() })
        "folders" -> col.addView(plate { foldersPlate() })
        "vinyl" -> col.addView(ui.plateCard().apply {
            addView(ui.sectionTitle("El disco"))
            addView(switchRow("Girar mientras suena la música", VinylWidget.spinOn(this@fichaView)) { VinylWidget.setSpin(this@fichaView, it); after(VinylWidget::class.java, "vinyl") })
            addView(ui.note("Gasta un poco más de batería mientras ves la pantalla de inicio. Con el ahorro de batería se queda quieto."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
        })
        "drops", "star" -> col.addView(plate { stateCard("apps", appSetPlate(k.id)) })
        else -> {}
    }
    // Su aspecto (opacidad y esquinas) para los widgets que lo admiten
    if (k.id in WidgetLook.KINDS) col.addView(plate { stateCard("look", lookPlate(k.id)) })
    when (k.id) {
        "mini", "smart", "agenda", "pixel", "golden" -> col.addView(ui.plateCard().apply {
            addView(ui.sectionTitle("Al tocarlo"))
            addView(ui.note(when (k.id) {
                "mini" -> "Abre esta ficha. Su color sale de tu estilo y tu acento."
                "smart" -> "Toca lo que muestre: la música abre tu app, el evento tu agenda y el Cartel su ficha."
                "agenda" -> "Toca un evento para abrirlo en tu agenda; la cabecera abre esta ficha."
                "pixel" -> "La hora abre tus alarmas; la batería y la canción, tu app de música; el resto, esta ficha."
                else -> "Abre esta ficha. Los horarios salen de tu ciudad."
            }))
            addView(ui.actionRow("Cambiar su estilo", R.drawable.ic_palette, I18n.tr(this@fichaView, "Tema, acento y letra")).apply {
                setOnClickListener { pushNav(); val keep = ArrayList(navStack); styleTab = "estilo"; goTab(2); navStack.addAll(keep) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        })
        "poster" -> col.addView(plate { posterPlate() })
        "headline", "pedal" -> col.addView(plate { newExtrasPlate() })
        "sleep" -> col.addView(plate { sleepPlate() })
        "band" -> packageManager.getLaunchIntentForPackage(Player.DEFAULT_MUSIC_APP)?.let { rp ->
            col.addView(ui.plateCard().apply { addView(ui.actionRow("Descubrir más bandas en RockPlay", R.drawable.ic_music).apply {
                setOnClickListener {
                    val deep = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("rockplay://descubrir")).setPackage(Player.DEFAULT_MUSIC_APP)
                    try { startActivity(deep) } catch (e: Exception) { startActivity(rp) }
                } }) })
        }
    }
    if (k.id in Badges.KINDS) col.addView(plate { badgesPlate() })
}

/** Fila de una dependencia: estado y botón para resolverla ahí mismo. */
private fun MainActivity.needRow(u: String): View {
    val (label, ok, fix) = when (u) {
        "ciudad" -> Triple(if (Prefs.city(this).isBlank()) "Tu ciudad (para el clima)" else I18n.tr(this, "Ciudad: {}").replace("{}", Prefs.city(this).substringBefore(",")),
            Prefs.city(this).isNotBlank()) { citySheet() }
        "musica" -> Triple("Ver la música que suena", Player.enabled(this)) { askNotificationAccess(ui) }
        "agenda" -> Triple("Leer tu agenda", Extras.hasCalendar(this)) { askCalendar() }
        else -> Triple("Historial de escucha", Prefs.tourLog(this)) { Prefs.setTourLog(this, true); TourLog.changed(this); build() }
    }
    return LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = ui.dp(52)
        addView(ImageView(this@needRow).apply {
            setImageResource(if (ok) R.drawable.ic_check else R.drawable.ic_warn)
            imageTintList = android.content.res.ColorStateList.valueOf(if (ok) Ui.OK else ui.accentText)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)))
        addView(ui.text(label, ui.cond, 17f, Ui.HEAD).apply { setPadding(ui.dp(10), 0, ui.dp(8), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!ok) addView(ui.textButton(if (u == "ciudad") "Escribir" else "Activar").apply {
            setTextColor(ui.accentText); setOnClickListener { fix() }
        }, LinearLayout.LayoutParams(-2, -2))
        contentDescription = I18n.tr(this@needRow, label) + ", " + I18n.tr(this@needRow, if (ok) "Listo" else "Falta")
    }
}

// ------------------------------------------------------------------ Inicio: tus widgets

internal fun MainActivity.placedCarousel(): View? {
    val placed = WidgetCatalog.ALL.filter { it.placed(this) }
    if (placed.isEmpty()) return null
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Tus widgets", I18n.tr(this, "{} en tu pantalla · toca uno para ajustarlo").replace("{}", placed.size.toString())))
    val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    placed.forEach { k ->
        strip.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isClickable = true; background = ui.rowBg()
            setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4))
            contentDescription = I18n.tr(this@placedCarousel, k.name) + ", " + I18n.tr(this@placedCarousel, "ajustar")
            addView(widgetPreview(k, 96).apply { layoutParams = LinearLayout.LayoutParams(ui.dp(150), ui.dp(96)) })
            addView(ui.text(k.name, ui.condSemi, 15f, Ui.HEAD).apply { maxLines = 1; setPadding(ui.dp(2), ui.dp(6), 0, 0) },
                LinearLayout.LayoutParams(ui.dp(150), -2))
            setOnClickListener { openFicha(k.id) }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(8) })
    }
    card.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) })
    return card
}


/** La ciudad se escribe en una hoja, sin salir de donde estás (IA-8). */
internal fun MainActivity.citySheet() {
    ui.sheet(null, content = weatherPlate(), dismissLabel = "Listo").setOnDismissListener { build() }
}
