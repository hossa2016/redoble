package com.hossa.redoble

import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Toast

// Primer uso en 3 pasos: 1) elegir una pantalla completa → 2) poner el fondo y el widget → 3) listo, con extras opcionales.
// Todo lo demás (colores de la app, estilos sueltos, permisos) se encuentra después, en la app.

private const val LAST = 2
/** Las que se ofrecen al empezar: pocas y de las más vistosas. */
internal val FIRST_LOOKS = listOf("cafe", "fortaleza", "tormenta", "japon", "lila", "liquido")

internal fun MainActivity.onboardingView(): View {
    val a = this; val step = onbStep.coerceIn(0, LAST); val looks = FIRST_LOOKS.mapNotNull { Gallery.find(it) }
    val look = Gallery.find(onbLook) ?: looks.first(); val scene = VideoScenes.find(look.scene)
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, ui.dp(24), 0, ui.dp(24)) }
    fun wide(v: View, top: Int = 0) = col.addView(v, LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(20), ui.dp(top), ui.dp(20), 0) })

    // Con algo puesto termina en la pantalla de inicio, que es donde se ve; si no, en la app
    val home = WidgetUpdates.hasWidgets(this) || ourWallpaper()
    // Al final, primero se ve el resultado
    if (step == LAST) wide(android.widget.FrameLayout(this).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; addView(smallStage(look, ui.dp(230), ui.dp(250)), android.widget.FrameLayout.LayoutParams(ui.dp(230), ui.dp(250), Gravity.CENTER)) })

    val stepText = I18n.tr(this, "Paso {} de {}").replaceFirst("{}", (step + 1).toString()).replaceFirst("{}", (LAST + 1).toString())
    wide(ui.text(stepText, ui.cond, 15f, Ui.MUTED).apply {
        // TalkBack anuncia el paso al cambiar (N9): título de panel y foco en el paso
        col.accessibilityPaneTitle = stepText
        val me = this
        col.postDelayed({ me.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) }, 300)
    }, if (step == LAST) 20 else 0)
    val (title, body) = when (step) {
        0 -> "Elige cómo quieres tu inicio" to "Desliza y mira. Se puede cambiar cuando quieras."
        1 -> "Ponlo en tu pantalla" to "Dos toques y queda como lo viste."
        else -> if (!home) "Casi listo" to "Falta ponerlo en tu pantalla: vuelve atrás, o hazlo después desde Inicio." else "¡Listo! Ya es tuyo" to "Si quieres, súmale algo. Nada es obligatorio."
    }
    wide(ui.text(title, ui.anton, 30f, Ui.HEAD, 0.01f).apply { isAccessibilityHeading = true }, 4)
    wide(ui.bodyText(body, Ui.MUTED, 16f), 6)

    /** Una fila con su botón, o su «✓» cuando ya está. */
    fun row(name: String, sub: String, button: String, done: Boolean, main: Boolean, top: Int, icon: View? = null, go: (android.widget.TextView) -> Unit) = wide(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = ui.rect(Ui.PLATE_TOP, 16f, Ui.veil(0x22), 1f); setPadding(ui.dp(14), ui.dp(12), ui.dp(12), ui.dp(12)); minimumHeight = ui.dp(72)
        if (icon != null) addView(icon, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)).apply { marginEnd = ui.dp(12) })
        addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(ui.text(name, ui.condSemi, 18f, Ui.HEAD)); addView(ui.text(sub, ui.cond, 15f, Ui.MUTED).apply { maxLines = 2 }) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = ui.dp(10) })
        val b = when { done -> ui.text("✓ Puesto", ui.condSemi, 16f, Ui.OK).apply { setPadding(ui.dp(12), 0, ui.dp(8), 0) }; main -> ui.primary(button); else -> ui.secondary(button) }
        if (!done) b.setOnClickListener { go(b as android.widget.TextView) }
        b.contentDescription = I18n.tr(a, name) + ", " + I18n.tr(a, if (done) "✓ Puesto" else button); addView(b, LinearLayout.LayoutParams(-2, -2))
    }, top)

    when (step) {
        0 -> {
            val h = (resources.displayMetrics.heightPixels - ui.dp(430)).coerceIn(ui.dp(260), ui.dp(520)); val w = (h * 0.58f).toInt(); val gap = ui.dp(16); val side = (resources.displayMetrics.widthPixels - w) / 2
            val name = ui.text(look.name, ui.condSemi, 22f, Ui.HEAD).apply { gravity = Gravity.CENTER }; val desc = ui.text(look.desc, ui.cond, 15f, Ui.MUTED).apply { gravity = Gravity.CENTER; minLines = 2; maxLines = 2 }
            val dots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
            val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(side - gap / 2, 0, side - gap / 2, 0) }
            val pager = SnapRow(this, w + gap)
            fun mark(i: Int) {
                onbLook = looks[i].id; name.text = I18n.tr(a, looks[i].name); desc.text = I18n.tr(a, looks[i].desc); dots.removeAllViews()
                looks.indices.forEach { n -> dots.addView(View(a).apply { background = ui.rect(if (n == i) Ui.HEAD else Ui.headA(0x40), 4f) }, LinearLayout.LayoutParams(ui.dp(if (n == i) 22 else 8), ui.dp(8)).apply { marginStart = ui.dp(4); marginEnd = ui.dp(4) })
                    strip.getChildAt(n)?.let { v -> v.alpha = if (n == i) 1f else 0.55f; v.isSelected = n == i } }
            }
            looks.forEachIndexed { i, l -> strip.addView(smallStage(l, w, h).apply {
                isClickable = true; isFocusable = true; contentDescription = I18n.tr(a, l.name) + ". " + I18n.tr(a, l.desc); setOnClickListener { pager.go(i) }
            }, LinearLayout.LayoutParams(w, h).apply { marginStart = gap / 2; marginEnd = gap / 2 }) }
            pager.addView(strip); pager.count = looks.size; pager.onPage = { mark(it) }
            col.addView(pager, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(18) })
            wide(name, 14); wide(desc, 2); wide(dots, 10)
            val at = looks.indexOfFirst { it.id == look.id }.coerceAtLeast(0); mark(at); pager.post { pager.jump(at) }
            wide(ui.primary("Quiero este").apply { setOnClickListener {
                val l = Gallery.find(onbLook) ?: looks.first(); Gallery.apply(a, l); val app = applicationContext
                Draw.post(app, "escenario") { WidgetUpdates.updateAll(app) }
                VideoScenes.find(l.scene).let { if (!VideoStore.ready(a, it)) VideoStore.fetch(a, it) }   // se va bajando mientras lee el paso siguiente
                onbStep = 1; build()
            } }, 18)
            wide(ui.textButton("Ya tengo una copia de mis ajustes").apply { setOnClickListener { importDoc.launch(arrayOf("application/json", "text/plain", "*/*")) } }, 4)
        }
        1 -> {
            val wall = ourWallpaper() && Prefs.wallStyle(this) == "anim"; val has = WidgetUpdates.hasWidgets(this)
            row("El fondo", I18n.tr(this, look.name) + ", " + I18n.tr(this, "animado"), "Poner", wall, true, 24, android.widget.ImageView(this).apply { rounded(12); scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO; VideoScenes.thumb(look.scene)?.let { setImageResource(it) } }) { b -> putFirstWall(scene, b) }
            row("El widget", "Hora, clima, música y tus apps", "Poner", has, true, 12, View(this).apply { background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF8A94AB.toInt(), 0xFF2A3146.toInt(), 0xFF5A6480.toInt())).apply { cornerRadius = ui.dp(12).toFloat(); setStroke(ui.dp(1), 0x99FFFFFF.toInt()) } }) { addWidget(RockWidget::class.java) }
            if (!has) wide(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = ui.rect(Ui.WELL, 16f, Ui.veil(0x12), 1f); setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14))
                addView(ui.text("¿Tu teléfono pregunta algo?", ui.condSemi, 17f, Ui.HEAD))
                addView(ui.bodyText("Toca «Agregar». El widget aparece en tu pantalla de inicio y puedes moverlo con el dedo.", Ui.MUTED, 15f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
                if (AddFlow.xiaomiShortcutAllowed(a) == false) addView(ui.bodyText(I18n.tr(a, "En {} primero se da un permiso: Glassbloom te lleva y lo agrega solo al volver.").replace("{}", AddFlow.brand()), Ui.MUTED, 15f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
            }, 20)
            wide(ui.primary("Siguiente").apply { setOnClickListener { onbStep = 2; build() } }, 32)
            wide(ui.textButton("Atrás").apply { setOnClickListener { onbStep = 0; build() } }, 4)
        }
        else -> {
            row("Tu música", "Canción, carátula y botones", "Conectar", Player.enabled(this), false, 16) { askNotificationAccess(ui) }
            row("El clima de tu ciudad", if (Prefs.city(this).isBlank()) "Escribe solo el nombre" else Prefs.city(this).substringBefore(","), "Poner", Prefs.city(this).isNotBlank(), false, 10) { citySheet() }
            row("Carpetas de apps", "Ya están armadas por tipo", "Ver", false, false, 10) { finishOnboarding(); openFicha("folders") }
            // En HyperOS, lo que congela la hora es el ahorro de batería: se pide ahora, no cuando ya falló
            if (AddFlow.isXiaomi() && WidgetUpdates.hasWidgets(this)) row("Que la hora no se congele", "Dos permisos de HyperOS, una sola vez", "Revisar", false, false, 10) {
                ui.sheet("Que la hora no se congele", "1) Ahorro de batería › Sin restricciones.  2) Inicio automático encendido. Son dos toques y se hacen una sola vez.",
                    actions = listOf("Batería" to { toast("Busca «Ahorro de batería» y elige «Sin restricciones»"); openAppInfo() }, "Inicio automático" to { openAutostart() }), dismissLabel = "Listo") }
            wide(ui.primary(if (home) "Ver mi pantalla" else "Empezar").apply { setOnClickListener {
                finishOnboarding()
                if (home) try { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { ErrorLog.quiet(e, "Onboarding.home") }
            } }, 24)
            wide(ui.textButton("Atrás").apply { setOnClickListener { onbStep = 1; build() } }, 4)
        }
    }
    return col
}

/** Pone el fondo elegido: si su video no ha bajado, espera y lo dice en el botón (así nunca aparece otro en su lugar). */
private fun MainActivity.putFirstWall(s: VideoScenes.Info, b: android.widget.TextView) {
    if (VideoStore.ready(this, s)) { launchLiveWallpaper(); return }
    b.isEnabled = false; b.text = I18n.tr(this, "Bajando…")
    VideoStore.fetch(this, s, progress = { p -> onUi { b.text = "$p %" } }, done = { ok -> onUi {
        b.isEnabled = true; b.text = I18n.tr(this, "Poner")
        if (ok) { if (onbStep == 1 || Prefs.onboarded(this)) launchLiveWallpaper() } else toast("Sin internet: el video se descarga cuando haya conexión")
    } })
}

/** La muestra de un tema dibujada a su tamaño normal y encogida, para que quepa sin cortar textos. */
internal fun MainActivity.smallStage(l: Gallery.Look, w: Int, h: Int): android.widget.FrameLayout = android.widget.FrameLayout(this).apply {
    val full = ui.dp(340); val k = minOf(1f, w.toFloat() / full); rounded(24); layoutParams = android.widget.FrameLayout.LayoutParams(w, h)
    addView(themeStage(l).apply { pivotX = 0f; pivotY = 0f; scaleX = k; scaleY = k }, android.widget.FrameLayout.LayoutParams((w / k).toInt(), (h / k).toInt()))
    foreground = ui.rect(Color.TRANSPARENT, 24f, Ui.headA(0x66), 1.5f)
}

/** Fila que se desliza de a una página y siempre queda centrada. */
@android.annotation.SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class SnapRow(ctx: android.content.Context, private val page: Int) : HorizontalScrollView(ctx) {
    var count = 0
    var onPage: (Int) -> Unit = {}
    private var at = 0
    private var flung = false
    init { isHorizontalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER }
    fun jump(i: Int) { at = i.coerceIn(0, count - 1); scrollTo(at * page, 0) }
    fun go(i: Int) { val n = i.coerceIn(0, count - 1); smoothScrollTo(n * page, 0); if (n != at) { at = n; onPage(n) } }
    override fun fling(velocityX: Int) { flung = true; go(at + if (velocityX > 0) 1 else -1) }
    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
        flung = false; val r = super.onTouchEvent(ev)
        if ((ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) && !flung) post { go((scrollX + page / 2) / page) }
        return r
    }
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

/** Cuándo terminó la entrada (0 = la app ya se usaba de antes). */
private fun firstDay(ctx: android.content.Context) = Prefs.p(ctx).getLong("primerDia", 0L)
/** Los primeros siete días Inicio muestra solo lo principal, hasta que se toque «Ver todo». */
internal fun simpleHome(ctx: android.content.Context) = firstDay(ctx).let { it > 0 && Now.ms() - it in 0..7 * 86_400_000L } && !Prefs.p(ctx).getBoolean("inicioCompleto", false)
internal fun setFullHome(ctx: android.content.Context, on: Boolean) = Prefs.p(ctx).edit().putBoolean("inicioCompleto", on).apply()

internal fun MainActivity.finishOnboarding() {
    Prefs.setOnboarded(this, true)
    if (firstDay(this) == 0L) Prefs.p(this).edit().putLong("primerDia", Now.ms()).apply()
    onbStep = 0
    screen = "main"
    build()
}

/** Abre la guía de inicio otra vez (desde el pie de los ajustes). */
internal fun MainActivity.restartOnboarding() {
    Prefs.setOnboarded(this, false); Prefs.p(this).edit().remove("primerDia").remove("inicioCompleto").apply()
    onbStep = 0; onbLook = Gallery.current(this)?.id?.takeIf { it in FIRST_LOOKS }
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
