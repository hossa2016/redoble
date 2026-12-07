package com.hossa.redoble

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * «Todo listo» (auditoría PC-1…5): los permisos y ajustes del sistema en un solo lugar,
 * con su estado, para qué sirven, qué widget los usa y un botón para arreglarlo.
 */
object Ready {
    /** estado: "ok", "falta" u "opcional" */
    class Check(val title: String, val why: String, val usedBy: String, val state: String, val fix: String?, val act: (MainActivity) -> Unit)

    fun checks(a: MainActivity): List<Check> {
        val out = ArrayList<Check>()
        val anyWidget = WidgetCatalog.placedCount(a) > 0
        out += Check("Un widget en tu pantalla", "Sin widget, Prisma no se ve en tu inicio.", "Todos",
            if (anyWidget) "ok" else "falta", "Ver los widgets") { it.goTabKeep(1) }
        if (AddFlow.isXiaomi()) {
            val ok = AddFlow.xiaomiShortcutAllowed(a)
            out += Check("Agregar widgets desde la app", "Permiso de Xiaomi «Accesos directos en la pantalla de inicio»." +
                (if (ok == null) " " + I18n.tr(a, "HyperOS no dice si está activo: revísalo una vez.") else ""),
                "Agregar desde la app", when (ok) { true -> "ok"; false -> "falta"; null -> "opcional" }, "Abrir permisos") { it.openMiuiPermissions() }
        }
        out += Check("Ver la música que suena", "Acceso a notificaciones: solo para la canción y sus botones. No lee tus mensajes.",
            "Completo, Reproductor, Píxel, Pedalera, Pila, Para dormir",
            // Con un widget de música puesto, sin este acceso el widget no puede mostrar la canción: falta de verdad
            when {
                Player.enabled(a) -> "ok"
                musicWidgetPlaced(a) -> "falta"
                else -> "opcional"
            }, "Dar acceso") { it.askNotificationAccess(it.ui) }
        out += Check("Tu ciudad", "Para el clima, el sol y la frase del Titular.", "Completo, Hora y clima, Titular, Hora dorada",
            if (Prefs.city(a).isNotBlank()) "ok" else "opcional", "Escribir ciudad") { it.citySheet() }
        // Nunca congelado (★1): bloqueos reales detectados y prueba de 15 min
        if (Prefs.themeFonts(a) && Prefs.themeClock(a) && Prefs.liveUpdates(a)) out += Check("Nunca congelado", when {
                Guard.week(a).first > 0 -> I18n.tr(a, "HyperOS frenó a Prisma {} veces esta semana.").replace("{}", Guard.week(a).first.toString())
                Guard.testState(a) == "ok" -> "La prueba de 15 min salió bien."
                else -> "Haz los pasos y la prueba de 15 min una vez." }, "Todos",
            Guard.state(a), "Ver") { it.showGuard() }
        // En Xiaomi, lo que congela es «Ahorro de batería» de la app (N5): no se puede leer, se revisa una vez
        if (AddFlow.isXiaomi()) out += Check("Batería sin restricciones", "Info de la app › Ahorro de batería › Sin restricciones.", "Todos",
            if (Guard.week(a).first > 0 || Reliable.stale(a)) "falta" else "opcional", "Abrir") {
            it.toast("Busca «Ahorro de batería» y elige «Sin restricciones»"); it.openAppInfo()
        }
        else out += Check("Batería sin restricciones", "Para que el sistema no congele el widget.", "Todos",
            if (Reliable.batteryFree(a)) "ok" else if (Guard.week(a).first > 0 || Reliable.stale(a)) "falta" else "opcional", "Quitar restricción") {
            try { it.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (e: Exception) { it.openAppInfo() }
        }
        if (AddFlow.isXiaomi()) out += Check("Inicio automático", "Xiaomi no deja saber si está activo: revísalo una vez.", "Todos",
            "opcional", "Revisar") { it.openAutostart() }
        out += Check("Tu agenda", "Para tus eventos y el Cartel. Solo se lee en el teléfono.", "Agenda, Pila, Cartel, Completo",
            if (Extras.hasCalendar(a)) "ok" else "opcional", "Dar permiso de la agenda") { it.askCalendar() }
        if (Build.VERSION.SDK_INT >= 33) {
            val needs = Prefs.liveUpdates(a) || Prefs.weeklyPoster(a)
            val ok = a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
            out += Check("Notificaciones", "Para la hora y batería en vivo y el aviso del domingo.", "Hora y batería en vivo",
                if (ok) "ok" else if (needs) "falta" else "opcional", "Permitir") { it.notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        }
        if (Prefs.btBattery(a)) out += Check("Dispositivos cercanos", "Para la batería de tus audífonos.", "Titular",
            if (BtBattery.hasPermission(a)) "ok" else "falta", "Permitir") {
            if (Build.VERSION.SDK_INT >= 31) it.btPerm.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Prefs.liveUpdates(a) && Prefs.livePaused(a) && !LiveService.running) out += Check("Hora y batería en vivo pausada",
            "Android no la dejó volver sola después de que el teléfono cerró Prisma. Con «Batería sin restricciones» no vuelve a pasar.",
            "Hora con la letra del tema", "falta", "Reanudar") { LiveService.start(it); it.toast("Reanudada") }
        if (anyWidget) out += Check("Widget al día", Reliable.label(a), "Todos",
            if (Reliable.stale(a)) "falta" else "ok", "Reparar") { it.showReliable() }
        return out
    }

    fun pending(a: MainActivity) = checks(a).count { it.state == "falta" }
}

internal fun MainActivity.readyView(col: LinearLayout) {
    col.addView(backHeader("Revisión", backLabel()))
    val list = Ready.checks(this)
    val pending = list.count { it.state == "falta" }
    col.addView(ui.plateCard().apply {
        addView(ui.text(if (pending == 0) "Todo en orden" else I18n.tr(this@readyView, if (pending == 1) "1 cosa por revisar" else "{} cosas por revisar")
            .replace("{}", pending.toString()), ui.anton, 30f, if (pending == 0) Ui.OK else Ui.HEAD))
        addView(ui.note("Permisos y ajustes del teléfono que usa Prisma. Se revisan aquí, en tu teléfono."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    })
    // Primero lo que falta, luego lo listo y al final lo opcional, cada grupo con su título
    val groups = listOf("falta" to "Por revisar", "ok" to "Funcionando", "opcional" to "Opcional · mejora Prisma")
    for ((state, head) in groups) {
        val items = list.filter { it.state == state }
        if (items.isEmpty()) continue
        col.addView(ui.text(head, ui.condSemi, 15f, Ui.DIM).apply {
            setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(6))
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        })
        col.addView(readyCard(items))
    }
    // Lo que gasta batería: a un toque de la página Batería
    val spend = batterySpenders()
    col.addView(ui.text("Batería", ui.condSemi, 15f, Ui.DIM).apply {
        setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(6))
        if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    })
    col.addView(ui.plateCard().apply {
        addView(ui.actionRow("Lo que gasta batería", R.drawable.ic_bolt,
            I18n.tr(this@readyView, batteryModeLabel(Prefs.batteryMode(this@readyView))) + " · " +
                (when (spend.size) { 0 -> I18n.tr(this@readyView, "lo normal"); 1 -> I18n.tr(this@readyView, "1 función activa")
                    else -> I18n.tr(this@readyView, "{} funciones activas").replace("{}", spend.size.toString()) }))
            .apply { setOnClickListener { openPage("rendimiento") } })
    })
}

private fun MainActivity.readyCard(list: List<Ready.Check>): View {
    val card = ui.plateCard()
    list.forEachIndexed { i, c ->
        if (i > 0) card.addView(View(this).apply { setBackgroundColor(Ui.veil(0x0F)) }, LinearLayout.LayoutParams(-1, ui.dp(1)))
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ui.dp(12), 0, ui.dp(12))
            addView(ImageView(this@readyCard).apply {
                setImageResource(when (c.state) { "ok" -> R.drawable.ic_check; "falta" -> R.drawable.ic_warn; else -> R.drawable.ic_circle_outline })
                imageTintList = android.content.res.ColorStateList.valueOf(when (c.state) { "ok" -> Ui.OK; "falta" -> ui.accentText; else -> Ui.DIM })
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)).apply { gravity = Gravity.TOP; topMargin = ui.dp(4) })
            addView(LinearLayout(this@readyCard).apply {
                orientation = LinearLayout.VERTICAL; setPadding(ui.dp(12), 0, ui.dp(8), 0)
                val quiet = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                addView(ui.text(c.title, ui.condSemi, 18f, Ui.HEAD).apply { importantForAccessibility = quiet })
                addView(ui.text(c.why, ui.cond, 15f, Ui.MUTED).apply { importantForAccessibility = quiet })
                addView(ui.text(I18n.tr(this@readyCard, "Lo usa: {}").replace("{}", I18n.tr(this@readyCard, c.usedBy)), ui.cond, 14f, Ui.DIM).apply { importantForAccessibility = quiet })
                if (c.state != "ok" && c.fix != null) addView(ui.secondary(c.fix).apply { setOnClickListener { c.act(this@readyCard) } },
                    LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(8) })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ui.text(when (c.state) { "ok" -> "Listo"; "falta" -> "Falta"; else -> "Opcional" }, ui.condSemi, 14f,
                when (c.state) { "ok" -> Ui.OK; "falta" -> ui.accentText; else -> Ui.DIM }).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
            // Un solo elemento para TalkBack (N10); el botón de arreglo sigue aparte
            if (android.os.Build.VERSION.SDK_INT >= 28) isScreenReaderFocusable = true
            contentDescription = I18n.tr(this@readyCard, c.title) + ": " + I18n.tr(this@readyCard, when (c.state) { "ok" -> "Listo"; "falta" -> "Falta"; else -> "Opcional" }) +
                ". " + I18n.tr(this@readyCard, c.why).trimEnd('.') + ". " + I18n.tr(this@readyCard, "Lo usa: {}").replace("{}", I18n.tr(this@readyCard, c.usedBy))
        })
    }
    return card
}

internal fun MainActivity.openReady() { if (screen != "ready") pushNav(); screen = "ready"; build(); scroll?.post { scroll?.scrollTo(0, 0) } }

/** ¿Hay puesto algún widget que muestra la canción? */
private fun musicWidgetPlaced(ctx: android.content.Context): Boolean = try {
    val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
    listOf(RockWidget::class.java, PlayerWidget::class.java, PixelWidget::class.java, PedalWidget::class.java, SmartWidget::class.java, SleepWidget::class.java)
        .any { mgr.getAppWidgetIds(android.content.ComponentName(ctx, it)).isNotEmpty() }
} catch (e: Exception) { false }
