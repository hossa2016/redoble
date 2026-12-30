package com.hossa.redoble

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils

/**
 * Aspecto de la app (no de los widgets): Negro, Oscuro, Colorido o Claro. Cada uno trae sus colores y
 * su fondo; `AppLookTest` comprueba que el texto se lea sobre las tarjetas y sobre el fondo.
 */
enum class AppLook(
    val id: String, val label: String, val light: Boolean,
    ink: String, top: String, bottom: String, pressed: String, well: String, groove: String,
    head: String, muted: String, dim: String,
    /** Opacidad de las tarjetas: en Colorido dejan pasar un poco del fondo. */
    val plateAlpha: Int,
    /** Cuánto se notan las estrías de vidrio del fondo (0 a 255). */
    private val flutes: Int,
    /** Luces del fondo: x, y y radio (parte de la pantalla) y color. */
    private val glows: List<Glow>,
) {
    NEGRO("negro", "Negro", false, "#000000", "#15161B", "#101116", "#20222A", "#07080A", "#2C2F39",
        "#F4F6FB", "#A8AFC0", "#99A0B3", 255, 0, emptyList()),
    OSCURO("oscuro", "Oscuro", false, "#090B12", "#171B27", "#11141E", "#21273A", "#0B0E17", "#2C3346",
        "#F4F6FB", "#A9B0C2", "#99A1B6", 255, 10, listOf(Glow(0.88f, 0.06f, 0.42f, "#2A3658"), Glow(0.05f, 0.62f, 0.38f, "#17233C"))),
    // Sin violetas ni lilas (no van con la estética de Prisma): coral, ámbar, turquesa y azul
    COLORIDO("colorido", "Colorido", false, "#0A2233", "#10283A", "#0C2030", "#1B3D54", "#081A28", "#2A4C62",
        "#FFFFFF", "#D3DCE8", "#B3C2D2", 0xE0, 14, listOf(Glow(0.08f, 0.04f, 0.40f, "#93304C"), Glow(0.98f, 0.16f, 0.36f, "#80501A"),
            Glow(0.02f, 0.52f, 0.40f, "#17508F"), Glow(1.0f, 0.66f, 0.42f, "#0E6A7C"), Glow(0.25f, 1.0f, 0.36f, "#7C2C48"))),
    CLARO("claro", "Claro", true, "#E6EBF5", "#FFFFFF", "#F8FAFE", "#DDE4F1", "#EDF1F9", "#C6CFE0",
        "#12162A", "#4D556C", "#59617A", 255, 0, listOf(Glow(0.08f, 0.04f, 0.42f, "#FFD3DF"), Glow(0.96f, 0.18f, 0.38f, "#FFE8C6"), Glow(0.1f, 0.6f, 0.42f, "#C6EAF7")));

    class Glow(val x: Float, val y: Float, val r: Float, color: String) { val color = Color.parseColor(color) }

    val ink = Color.parseColor(ink); val top = Color.parseColor(top); val bottom = Color.parseColor(bottom)
    val pressed = Color.parseColor(pressed); val well = Color.parseColor(well); val groove = Color.parseColor(groove)
    val head = Color.parseColor(head); val muted = Color.parseColor(muted); val dim = Color.parseColor(dim)

    /** El fondo de la app con este aspecto. */
    fun backdrop(): Drawable = object : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        private var layers = emptyList<Shader>()
        override fun onBoundsChange(b: Rect) {
            val w = b.width().toFloat(); val h = b.height().toFloat()
            layers = if (w <= 0f || h <= 0f) emptyList() else glows.map { g ->
                RadialGradient(b.left + g.x * w, b.top + g.y * h, g.r * h, g.color, ColorUtils.setAlphaComponent(g.color, 0), Shader.TileMode.CLAMP)
            } + if (flutes == 0) emptyList() else listOf(LinearGradient(0f, 0f, h / 26f, 0f,
                intArrayOf(Color.argb(flutes, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(flutes * 2, 0, 0, 0)), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.REPEAT))
        }
        override fun draw(c: Canvas) {
            c.save(); c.clipRect(bounds); c.drawColor(ink)
            layers.forEach { p.shader = it; c.drawRect(bounds, p) }
            c.restore()
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(f: ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
    }

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: OSCURO

        /** El que toca ahora: el elegido o, si sigue al teléfono, Claro de día y el oscuro preferido de noche. */
        fun current(ctx: Context): AppLook {
            if (!Prefs.appLookAuto(ctx)) return of(Prefs.appLook(ctx))
            val night = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            return if (night) of(Prefs.appLookDark(ctx)) else CLARO
        }
    }
}

/** Los cuatro aspectos, de a dos por fila: cada muestra es la app en pequeño. Al tocar uno, la app cambia ya. */
internal fun MainActivity.lookGrid(tileH: Int): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val cur = AppLook.current(this@lookGrid)
    AppLook.entries.chunked(2).forEachIndexed { r, pair ->
        addView(LinearLayout(this@lookGrid).apply {
            orientation = LinearLayout.HORIZONTAL
            pair.forEachIndexed { n, l -> addView(lookTile(l, l == cur, tileH), LinearLayout.LayoutParams(0, -2, 1f).apply { if (n > 0) marginStart = ui.dp(12) }) }
        }, LinearLayout.LayoutParams(-1, -2).apply { if (r > 0) topMargin = ui.dp(12) })
    }
}

private fun MainActivity.lookTile(l: AppLook, on: Boolean, tileH: Int): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
    isClickable = true; isFocusable = true; isSelected = on
    contentDescription = I18n.tr(this@lookTile, "Aspecto {}").replace("{}", I18n.tr(this@lookTile, l.label))
    addView(FrameLayout(this@lookTile).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        background = l.backdrop(); clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, ui.dp(18).toFloat()) }
        }
        foreground = ui.rect(Color.TRANSPARENT, 18f, if (on) ui.accent else Ui.veil(0x2E), if (on) 2.5f else 1f)
        fun card(h: Int) = LinearLayout(this@lookTile).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            background = ui.rect(ColorUtils.setAlphaComponent(l.top, l.plateAlpha), 10f, if (l.light) Color.argb(0x1A, 20, 28, 60) else Color.argb(0x1F, 255, 255, 255), 1f)
            setPadding(ui.dp(10), 0, ui.dp(10), 0); minimumHeight = ui.dp(h)
            addView(View(this@lookTile).apply { background = ui.rect(l.head, 2f) }, LinearLayout.LayoutParams(ui.dp(46), ui.dp(4)))
            addView(View(this@lookTile).apply { background = ui.rect(ColorUtils.setAlphaComponent(l.muted, 0x99), 2f) },
                LinearLayout.LayoutParams(ui.dp(72), ui.dp(4)).apply { topMargin = ui.dp(6) })
        }
        addView(LinearLayout(this@lookTile).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12))
            addView(card(34), LinearLayout.LayoutParams(-1, -2))
            addView(card(34), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
            addView(View(this@lookTile).apply { background = ui.rect(ui.accent, 5f) }, LinearLayout.LayoutParams(-1, ui.dp(12)).apply { topMargin = ui.dp(10) })
        }, FrameLayout.LayoutParams(-1, -1))
    }, LinearLayout.LayoutParams(-1, ui.dp(tileH)))
    addView(ui.text(l.label, if (on) ui.condSemi else ui.cond, 16f, if (on) Ui.HEAD else Ui.MUTED).apply { gravity = Gravity.CENTER; setPadding(0, ui.dp(6), 0, ui.dp(4)) },
        LinearLayout.LayoutParams(-1, -2))
    setOnClickListener {
        if (on && !Prefs.appLookAuto(this@lookTile)) return@setOnClickListener
        tick(); Prefs.setAppLook(this@lookTile, l.id, l.light); build()
    }
}
