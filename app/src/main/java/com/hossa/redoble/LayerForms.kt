package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import com.hossa.redoble.designsystem.R as DsR
import java.util.Locale

/**
 * Las formas de una capa de «Mi widget»: el mismo dato (batería, hora, clima, fecha, avance de la canción) escrito o dibujado de
 * varias maneras. Al elegir otra forma, la capa sigue en su sitio y con su dato; solo cambia cómo se ve.
 */
object LayerForms {
    /** [size]: el tamaño con que llega al pasar de texto a dibujo (o al revés). */
    class Form(val name: String, val kind: String, val form: String = "", val size: Int = 0)

    private val BATTERY = listOf(Form("Número", "text", size = 18), Form("Anillo", "ring", "", 50), Form("Barra", "ring", "bar", 45), Form("Pila", "ring", "cell", 40),
        Form("Frasco", "ring", "vial", 70), Form("Corazón", "ring", "heart", 60), Form("Tu imagen", "ring", "photo", 70))
    private val TIME = listOf(Form("Números", "text", size = 34), Form("Puntos LED", "text", "dots", 34), Form("Agujas", "analog", "", 80), Form("Agujas finas", "analog", "thin", 80), Form("Agujas con números", "analog", "num", 80))
    private val WEATHER = listOf(Form("Texto", "text", size = 14), Form("Ícono y grados", "sky", "icon", 40), Form("Burbuja", "sky", "bubble", 60))
    private val DATE = listOf(Form("Texto", "text", size = 15), Form("Hoja de calendario", "cal", "", 60))
    private val PROGRESS = listOf(Form("Lisa", "progress"), Form("Onda de sonido", "progress", "wave"), Form("Anillo en la carátula", "progress", "ring"))
    private val FAMILY = mapOf("battery" to BATTERY, "time" to TIME, "weather" to WEATHER, "date" to DATE, "progress" to PROGRESS)

    /** Las formas válidas de cada tipo de capa (además de la de siempre, vacía). */
    val VALID: Map<String, Set<String>> = FAMILY.values.flatten().groupBy { it.kind }.mapValues { (_, l) -> l.map { it.form }.filter { it.isNotBlank() }.toSet() }

    /** El dato que muestra una capa, escrita o dibujada. */
    fun data(l: Layer): String = when (l.kind) { "text" -> l.data; "ring" -> "battery"; "analog" -> "time"; "sky" -> "weather"; "cal" -> "date"; "progress" -> "progress"; else -> "" }
    fun of(l: Layer): List<Form> = FAMILY[data(l)].orEmpty()
    fun current(l: Layer): Form? = of(l).let { fs -> fs.firstOrNull { it.kind == l.kind && it.form == l.form } ?: fs.firstOrNull { it.kind == l.kind } }

    /** La misma capa con otra forma. [photo]: la imagen elegida, para la batería con imagen. */
    fun change(l: Layer, f: Form, photo: String = ""): Layer {
        val text = if (f.form == "photo") photo else if (l.form == "photo") "" else l.text
        if (f.kind == l.kind) return l.copy(form = f.form, text = text)
        val draw = f.kind != "text"
        return l.copy(kind = f.kind, form = f.form, text = text, data = data(l), size = f.size, x = if (draw && !l.free) (if (f.kind == "analog") 0.5f else 0.8f) else l.x, y = if (draw && !l.free) 0.5f else l.y,
            color = when { f.kind == "ring" -> CHARGE; f.kind == "cal" -> "rojo"; l.color == CHARGE || l.kind == "cal" -> "white"; else -> l.color }, shape = "round")
    }

    // ---- Colores de la batería

    /** Color «Según la carga»: verde, ámbar o rojo. Solo para la batería dibujada. */
    const val CHARGE = "carga"
    private fun charge(lv: Int) = if (lv <= 20) 0xFFFF5A4E.toInt() else if (lv <= 50) 0xFFFFB84D.toInt() else 0xFF4FD98A.toInt()
    /** Con poca batería avisa en rojo, sea cual sea el color elegido. */
    fun batteryColor(l: Layer, lv: Int, cover: Int) = if (l.color == CHARGE) charge(lv) else if (lv in 0..15) 0xFFFF5A4E.toInt() else Layers.color(l.color, cover)

    private fun font(ctx: Context, size: Float, color: Int = Color.WHITE, shadow: Boolean = true) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Kit.font(ctx, DsR.font.inter_semibold); textSize = size; this.color = color; textAlign = Paint.Align.CENTER
        if (shadow) setShadowLayer(size * 0.2f, 0f, size * 0.05f, Color.argb(200, 0, 0, 20))
    }
    private fun fill(col: Int, top: Float, bottom: Float) = LinearGradient(0f, top, 0f, bottom, intArrayOf(ColorUtils.blendARGB(col, Color.WHITE, 0.5f), col, ColorUtils.blendARGB(col, Color.BLACK, 0.3f)),
        floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    private fun pct(lv: Int) = if (lv < 0) "—" else "$lv%"

    fun heart(r: RectF) = Path().apply {
        val d = r.height(); val cx = r.centerX(); val cy = r.centerY()
        moveTo(cx, r.bottom - d * 0.06f)
        cubicTo(cx - d * 0.95f, cy, cx - d * 0.42f, r.top - d * 0.14f, cx, r.top + d * 0.26f)
        cubicTo(cx + d * 0.42f, r.top - d * 0.14f, cx + d * 0.95f, cy, cx, r.bottom - d * 0.06f); close()
    }

    /** Cuánto mide cada dibujo respecto a su tamaño: ancho y alto. */
    fun shape(l: Layer): Pair<Float, Float> = when (l.kind + ":" + l.form) {
        "ring:bar" -> 2.6f to 0.5f; "ring:cell" -> 1.9f to 0.92f; "ring:vial" -> 0.56f to 1f; "ring:heart" -> 1.36f to 1f
        "sky:icon", "sky:" -> 2.1f to 0.95f; "cal:" -> 0.92f to 1f; else -> 1f to 1f
    }

    /** La batería en barra, pila, frasco, corazón o con una imagen que se va llenando (el anillo lo dibuja CustomWidget). */
    fun battery(ctx: Context, c: Canvas, l: Layer, r: RectF, cover: Int) {
        val lv = BatteryMonitor.level(ctx); val f = lv.coerceIn(0, 100) / 100f; val col = batteryColor(l, lv, cover)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val h = r.height(); val w = r.width()
        fun rim(path: Path, sw: Float) { p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = sw; p.color = Color.argb(190, 255, 255, 255); c.drawPath(path, p); p.style = Paint.Style.FILL }
        fun round(b: RectF, rad: Float) = Path().apply { addRoundRect(b, rad, rad, Path.Direction.CW) }
        when (l.form) {
            "bar" -> {
                val tp = font(ctx, h * 0.72f).apply { textAlign = Paint.Align.RIGHT }; val tw = tp.measureText("100%")
                c.drawText(pct(lv), r.right, r.centerY() + tp.textSize * 0.36f, tp)
                val t = RectF(r.left, r.centerY() - h * 0.3f, r.right - tw - h * 0.28f, r.centerY() + h * 0.3f); val rad = t.height() / 2
                p.color = Color.argb(48, 255, 255, 255); c.drawRoundRect(t, rad, rad, p)
                if (lv > 0) { c.save(); c.clipPath(round(t, rad)); p.color = Color.WHITE; p.shader = fill(col, t.top, t.bottom)
                    c.drawRoundRect(RectF(t.left, t.top, t.left + maxOf(t.height(), t.width() * f), t.bottom), rad, rad, p); c.restore() }
                rim(round(t, rad), maxOf(1f, h * 0.03f))
            }
            "cell" -> {
                val b = RectF(r.left, r.top, r.right - w * 0.07f, r.bottom); val sw = maxOf(1.5f, h * 0.055f); val rad = h * 0.26f
                p.color = Color.argb(60, 0, 4, 18); c.drawRoundRect(b, rad, rad, p)
                val inner = RectF(b).apply { inset(sw * 2.1f, sw * 2.1f) }; val ir = rad - sw * 1.6f
                if (lv > 0) { c.save(); c.clipPath(round(inner, ir)); p.color = Color.WHITE; p.shader = fill(col, inner.top, inner.bottom); c.drawRect(inner.left, inner.top, inner.left + inner.width() * f, inner.bottom, p); c.restore() }
                b.inset(sw / 2, sw / 2); rim(round(b, rad), sw)
                p.color = Color.argb(210, 255, 255, 255); c.drawRoundRect(RectF(r.right - w * 0.045f, r.centerY() - h * 0.17f, r.right, r.centerY() + h * 0.17f), w * 0.02f, w * 0.02f, p)
                font(ctx, h * 0.42f).let { c.drawText(pct(lv), b.centerX(), b.centerY() + it.textSize * 0.36f, it) }
            }
            "vial" -> {
                val path = round(r, w / 2); p.color = Color.argb(34, 255, 255, 255); c.drawPath(path, p)
                c.save(); c.clipPath(path)
                if (lv > 0) {
                    val top = r.bottom - h * f.coerceAtLeast(0.04f); val wave = if (lv >= 98) 0f else w * 0.07f
                    p.color = Color.WHITE; p.shader = fill(col, top, r.bottom)
                    c.drawPath(Path().apply { moveTo(r.left, top); quadTo(r.left + w * 0.25f, top - wave, r.centerX(), top); quadTo(r.left + w * 0.75f, top + wave, r.right, top); lineTo(r.right, r.bottom); lineTo(r.left, r.bottom); close() }, p)
                    p.shader = null
                    for ((bx, by, br) in listOf(Triple(0.3f, 0.3f, 0.05f), Triple(0.68f, 0.55f, 0.07f), Triple(0.42f, 0.8f, 0.045f))) { val y = top + (r.bottom - top) * by; if (r.bottom - top > w * 0.6f) LiquidGlass.drop(c, r.left + w * bx, y, w * br, 0.8f) }
                }
                p.color = Color.WHITE; p.shader = LinearGradient(0f, r.top, 0f, r.bottom, Color.argb(200, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(r.left + w * 0.13f, r.top + w * 0.3f, r.left + w * 0.22f, r.bottom - w * 0.4f), w, w, p); c.restore()
                rim(path, maxOf(1.5f, w * 0.035f))
                font(ctx, w * 0.34f).let { c.drawText(pct(lv), r.centerX(), r.centerY() + it.textSize * 0.36f, it) }
            }
            "heart" -> {
                val path = heart(r); p.color = Color.argb(46, 255, 255, 255); c.drawPath(path, p)
                val b = RectF().also { @Suppress("DEPRECATION") path.computeBounds(it, true) }
                if (lv > 0) { c.save(); c.clipPath(path); p.color = Color.WHITE; p.shader = fill(col, b.top, b.bottom); c.drawRect(b.left, b.bottom - b.height() * f, b.right, b.bottom, p); c.restore() }
                rim(path, maxOf(1.5f, h * 0.03f))
                font(ctx, h * 0.25f).let { c.drawText(pct(lv), r.centerX(), r.centerY() + it.textSize * 0.36f, it) }
            }
            "photo" -> {
                val tp = font(ctx, h * 0.17f); c.drawText(pct(lv), r.centerX(), r.bottom - h * 0.03f, tp)
                val b = RectF(r.centerX() - h * 0.39f, r.top, r.centerX() + h * 0.39f, r.top + h * 0.78f)
                val img = LayerImages.load(ctx, l.text)
                if (img == null) { battery(ctx, c, l.copy(form = "heart"), b, cover); return }
                val cut = !img.hasAlpha()   // una imagen con fondo transparente se ve entera, con su silueta
                val k = (if (cut) maxOf(b.width() / img.width, b.height() / img.height) else minOf(b.width() / img.width, b.height() / img.height))
                val to = RectF(b.centerX() - img.width * k / 2, b.centerY() - img.height * k / 2, b.centerX() + img.width * k / 2, b.centerY() + img.height * k / 2)
                val path = round(b, b.width() * (if (l.shape == "circle") 0.5f else 0.22f)); val ip = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                c.save(); if (cut) c.clipPath(path)
                ip.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }); ip.alpha = 105; c.drawBitmap(img, null, to, ip)
                val y0 = if (cut) b.top else to.top; val y1 = if (cut) b.bottom else to.bottom
                if (lv > 0) { c.clipRect(b.left, y1 - (y1 - y0) * f, b.right, y1); ip.colorFilter = null; ip.alpha = 255; c.drawBitmap(img, null, to, ip) }
                c.restore()
                if (cut) rim(path, maxOf(1.5f, h * 0.015f))
                // El nivel, marcado con su color
                if (cut && lv in 1..99) { p.color = col; p.strokeWidth = maxOf(2f, h * 0.018f); p.strokeCap = Paint.Cap.ROUND; val y = y1 - (y1 - y0) * f
                    c.save(); c.clipPath(path); c.drawLine(b.left, y, b.right, y, p); c.restore() }
            }
        }
    }

    /** El clima con su ícono y los grados, o dentro de una pompa. */
    fun sky(ctx: Context, c: Canvas, l: Layer, r: RectF, cover: Int, lv: LiquidGlass.Level) {
        val has = Prefs.weatherFresh(ctx); val code = if (has) Prefs.weatherCode(ctx) else -1; val t = if (has) "${Prefs.weatherTemp(ctx)}°" else "—"
        val h = r.height(); val col = Layers.color(l.color, cover)
        if (l.form == "bubble") {
            val rad = h * 0.48f; LiquidGlass.lens(c, r.centerX(), r.centerY(), rad, lv, fill = 26); LiquidGlass.iridescent(c, r.centerX(), r.centerY(), rad, lv)
            BubbleWeatherWidget.icon(c, code, r.centerX(), r.top + h * 0.37f, h * 0.22f); LiquidGlass.drop(c, r.centerX() - rad * 0.48f, r.centerY() - rad * 0.54f, rad * 0.1f, 0.9f)
            font(ctx, h * 0.24f, col).let { c.drawText(t, r.centerX() + it.measureText("°") * (if (has) 0.3f else 0f), r.top + h * 0.82f, it) }
        } else {
            BubbleWeatherWidget.icon(c, code, r.left + h * 0.5f, r.centerY(), h * 0.46f)
            font(ctx, h * 0.62f, col).apply { textAlign = Paint.Align.LEFT }.let { Kit.fit(it, t, h * 0.62f, r.width() - h * 1.12f, h * 0.3f); c.drawText(t, r.left + h * 1.12f, r.centerY() + it.textSize * 0.36f, it) }
        }
    }

    /** La fecha como una hoja de calendario. */
    fun calendar(ctx: Context, c: Canvas, l: Layer, r: RectF, cover: Int) {
        val loc = Locale.forLanguageTag(I18n.lang(ctx)); fun f(s: String) = java.text.SimpleDateFormat(s, loc).format(Now.date()).replace(".", "").uppercase(loc)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val h = r.height(); val rad = h * 0.17f; val head = h * 0.27f; val col = Layers.color(l.color, cover)
        val path = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
        c.save(); c.clipPath(path)
        p.color = Color.argb(238, 250, 251, 255); c.drawRect(r, p); p.color = ColorUtils.blendARGB(col, Color.BLACK, if (l.color == "white") 0.75f else 0.12f); c.drawRect(r.left, r.top, r.right, r.top + head, p)
        c.restore()
        font(ctx, head * 0.62f, if (ColorUtils.calculateLuminance(p.color) > 0.42) 0xFF14181F.toInt() else Color.WHITE, shadow = false).let { c.drawText(f("MMM"), r.centerX(), r.top + head * 0.72f, it) }
        font(ctx, h * 0.42f, 0xFF14181F.toInt(), shadow = false).let { c.drawText(f("d"), r.centerX(), r.top + h * 0.7f, it) }
        font(ctx, h * 0.135f, 0xFF5A6270.toInt(), shadow = false).let { c.drawText(f("EEE"), r.centerX(), r.top + h * 0.89f, it) }
    }

    /** La canción como onda de sonido: barras de alturas propias de cada canción; las ya sonadas, a color. */
    fun wave(c: Canvas, r: RectF, prog: Float, col: Int, song: String) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val step = r.height() * 0.24f; val n = (r.width() / step).toInt().coerceIn(8, 90); val s = r.width() / n; val rnd = java.util.Random(song.hashCode().toLong())
        for (i in 0 until n) {
            val a = 0.22f + 0.78f * (0.35f + 0.65f * rnd.nextFloat()) * (0.45f + 0.55f * kotlin.math.abs(Math.sin(i * 0.42 + song.length)).toFloat()); val bh = r.height() * a
            p.color = if ((i + 0.5f) / n <= prog) col else Color.argb(95, 255, 255, 255)
            c.drawRoundRect(RectF(r.left + i * s + s * 0.2f, r.centerY() - bh / 2, r.left + (i + 1) * s - s * 0.2f, r.centerY() + bh / 2), s, s, p)
        }
    }

    /** El avance de la canción alrededor de la carátula [r], desde arriba y en el sentido del reloj. */
    fun around(c: Canvas, r: RectF, corner: Float, prog: Float, col: Int) {
        val w = r.width() * 0.06f; val b = RectF(r).apply { inset(-w * 0.9f, -w * 0.9f) }; val q = minOf(corner + w * 0.9f, b.width() / 2)
        val path = Path().apply {
            moveTo(b.centerX(), b.top); lineTo(b.right - q, b.top); arcTo(RectF(b.right - 2 * q, b.top, b.right, b.top + 2 * q), -90f, 90f)
            lineTo(b.right, b.bottom - q); arcTo(RectF(b.right - 2 * q, b.bottom - 2 * q, b.right, b.bottom), 0f, 90f)
            lineTo(b.left + q, b.bottom); arcTo(RectF(b.left, b.bottom - 2 * q, b.left + 2 * q, b.bottom), 90f, 90f)
            lineTo(b.left, b.top + q); arcTo(RectF(b.left, b.top, b.left + 2 * q, b.top + 2 * q), 180f, 90f); lineTo(b.centerX(), b.top)
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND }
        p.color = Color.argb(70, 255, 255, 255); c.drawPath(path, p)
        if (prog > 0f) { val m = PathMeasure(path, false); val on = Path(); m.getSegment(0f, m.length * prog.coerceIn(0f, 1f), on, true); p.color = ColorUtils.blendARGB(col, Color.WHITE, 0.2f); c.drawPath(on, p) }
    }

    /** Un widget de muestra con solo esa forma, para elegir viendo. */
    fun sample(ctx: Context, l: Layer, f: Form): Bitmap {
        val one = change(l, f, l.text).copy(visible = true, x = 0.5f, y = 0.5f, align = "center")
        one.size = when { f.form == "bar" -> 38; f.form == "cell" || f.form == "icon" -> 50; f.kind == "text" -> when (data(l)) { "time" -> 46; "battery" -> 46; else -> 25 }; else -> 88 }
        val doc = if (f.kind != "progress") listOf(one) else listOf(Layer("c", "cover", shape = "circle", x = 0.5f, y = 0.5f).copy(visible = f.form == "ring"), one)
        return CustomWidget.draw(ctx, Kit.Size(132, 84, 396, 252), doc, Player.nowTrack(ctx), Player.playingNow(ctx), sample = true)
    }
}

/** Las formas de una capa, dibujadas con tus datos: se toca la que guste. */
internal fun MainActivity.formGallery(l: Layer, pick: (LayerForms.Form) -> Unit): View {
    val a = this; val cur = LayerForms.current(l); val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    LayerForms.of(l).forEach { f ->
        val on = f === cur; val img = ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        row.addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true; isFocusable = true; isSelected = on; contentDescription = I18n.tr(a, f.name)
            addView(FrameLayout(a).apply {
                rounded(14); background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF23324F.toInt(), 0xFF4A3A63.toInt(), 0xFF1C2A3C.toInt()))
                foreground = ui.rect(Color.TRANSPARENT, 14f, if (on) ui.accentText else Ui.veil(0x22), if (on) 2.5f else 1f)
                addView(img, FrameLayout.LayoutParams(-1, -1))
            }, LinearLayout.LayoutParams(ui.dp(116), ui.dp(74)))
            addView(ui.text(f.name, if (on) ui.condSemi else ui.cond, 14f, if (on) Ui.HEAD else Ui.DIM).apply { gravity = android.view.Gravity.CENTER; maxLines = 2; setPadding(0, ui.dp(6), 0, ui.dp(4)) }, LinearLayout.LayoutParams(ui.dp(116), -2))
            setOnClickListener { tick(); if (!on || f.form == "photo") pick(f) }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(10) })
        val copy = l.copy(); io.execute { val b = try { LayerForms.sample(a, copy, f) } catch (e: Throwable) { ErrorLog.quiet(e, "formGallery"); null }; onUi { b?.let { img.setImageBitmap(it) } } }
    }
    return android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
}
