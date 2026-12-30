package com.hossa.redoble

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Pantalla de rescate: si Glassbloom se cerró o se trabó la última vez, al abrir se muestra
 * esta pantalla sencilla (sin vista previa ni widgets) con el informe para compartirlo.
 */
object Rescue {
    /** Revisa por qué terminó la app las últimas veces; guarda cierres y bloqueos en el registro. */
    fun check(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val sp = ctx.getSharedPreferences("rescue", Context.MODE_PRIVATE)
        val seen = sp.getLong("seen", 0L)
        var found = false
        try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val list = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 5)
            var newest = seen
            for (r in list) {
                if (r.timestamp <= seen) continue
                newest = maxOf(newest, r.timestamp)
                val kind = when (r.reason) {
                    ApplicationExitInfo.REASON_ANR -> "bloqueo (no responde)"
                    ApplicationExitInfo.REASON_CRASH -> "cierre"
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "cierre nativo"
                    else -> null
                } ?: continue
                val recent = Now.ms() - r.timestamp < 15 * 60_000L
                if (recent) found = true
                val trace = if (r.reason == ApplicationExitInfo.REASON_ANR) try {
                    r.traceInputStream?.bufferedReader()?.use { rd ->
                        // Solo el hilo principal: es el que se trabó
                        val all = rd.readText()
                        val i = all.indexOf("\"main\"")
                        if (i >= 0) all.substring(i).substringBefore("\n\n").take(5000)
                        // Sin ese dato, lo útil es el resumen (memoria y procesador), no la lista de hilos
                        else "Android no incluyó el hilo principal.\n" + all.substringBefore("----- Waiting Channels").take(1500)
                    }
                } catch (e: Throwable) { null } else null
                appendNote(ctx, "=== ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(r.timestamp))}" +
                    " · $kind · Glassbloom ${BuildConfig.VERSION_NAME} · ${r.description ?: ""}\n" + (trace ?: "") + "\n")
            }
            sp.edit().putLong("seen", newest).apply()
        } catch (e: Throwable) { }
        return found
    }

    @Synchronized internal fun appendNote(ctx: Context, s: String) {
        val f = ErrorLog.file(ctx)
        val old = if (f.exists()) f.readText() else ""
        f.writeText((old + s).takeLast(40_000))
    }

    /** La pantalla, hecha con vistas simples para que no falle aunque falle lo demás. */
    fun show(a: MainActivity, onOpen: (safe: Boolean) -> Unit) {
        val d = a.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        // Los colores y letras de la marca, respetando el modo claro
        try { a.applyUiMode() } catch (e: Throwable) { }
        val bg = Ui.INK; val head = Ui.HEAD; val muted = Ui.MUTED
        val accent = try { Prefs.accent(a) } catch (e: Throwable) { Color.parseColor("#E58272") }
        val ui = try { Ui(a, accent) } catch (e: Throwable) { null }
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(72), dp(24), dp(48))
            setBackgroundColor(bg)
        }
        fun text(s: String, size: Float, c: Int, face: android.graphics.Typeface? = ui?.cond) = TextView(a).apply {
            text = s; textSize = size; setTextColor(c); setPadding(0, 0, 0, dp(14)); face?.let { typeface = it } }
        col.addView(text(I18n.tr(a, "Glassbloom se cerró la última vez"), 30f, head, ui?.anton))
        col.addView(text(I18n.tr(a, "Perdón. Comparte el informe para que lo podamos corregir: no tiene datos personales, solo dónde falló. «Volver a empezar» abre Glassbloom en Inicio."), 17f, muted))
        fun button(label: String, primary: Boolean, click: () -> Unit) = Button(a).apply {
            text = I18n.tr(a, label); isAllCaps = false; textSize = 17f
            ui?.condSemi?.let { typeface = it }
            setTextColor(if (primary) Kit.onAccent(accent) else head)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(14).toFloat(); setColor(if (primary) accent else Ui.PLATE_TOP)
            }
            setOnClickListener { click() }
        }.also { col.addView(it, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(10) }) }
        button("Compartir el informe", true) { try { ErrorLog.share(a) } catch (e: Throwable) { } }
        button("Volver a empezar", false) { onOpen(true) }
        button("Seguir donde estaba", false) { onOpen(false) }
        // El rastro técnico queda tras «Ver detalles» (N-12)
        val log = if (ErrorLog.has(a)) ErrorLog.file(a).readText().takeLast(3000) else ""
        if (log.isNotBlank()) {
            val details = TextView(a).apply {
                text = log; textSize = 13f; setTextColor(muted); typeface = android.graphics.Typeface.MONOSPACE
                setPadding(0, dp(12), 0, 0); setTextIsSelectable(true); visibility = View.GONE
            }
            button("Ver detalles", false) { details.visibility = if (details.visibility == View.GONE) View.VISIBLE else View.GONE }
            col.addView(details)
        }
        a.setContentView(ScrollView(a).apply { setBackgroundColor(bg); addView(col) })
        col.gravity = Gravity.TOP
        col.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    }
}
