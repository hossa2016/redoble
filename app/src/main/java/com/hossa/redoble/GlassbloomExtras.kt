package com.hossa.redoble

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.hossa.redoble.designsystem.R as DsR
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Calendar

// ---------------------------------------------------------------------------- Reloj de tarjetas

/** La hora en dos tarjetas partidas, como los relojes de aeropuerto. Los números los lleva el reloj del sistema. */
class FlipClockWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 140); val l = places(sz); val look = look(ctx); val ink = if (look == "blanco") 0xFF17181C.toInt() else Color.WHITE
        val v = RemoteViews(ctx.packageName, R.layout.widget_flip); v.removeAllViews(R.id.clock_layer); v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, look)); v.setImageViewBitmap(R.id.arm_img, hinge(sz, look))
        val k = ctx.resources.displayMetrics.density * sz.wDp / sz.w
        // Cada número, con su centro exacto en la bisagra
        fun digits(r: RectF, size: Float, f12: String, f24: String, lay: Int, color: Int, font: Int) {
            val p = Paint().apply { typeface = Kit.font(ctx, font); textSize = size }; val b = android.graphics.Rect(); p.getTextBounds("0", 0, 1, b); val top = r.centerY() + b.height() / 2f + p.fontMetrics.ascent
            v.addView(R.id.clock_layer, RemoteViews(ctx.packageName, lay).apply {
                setViewPadding(R.id.clock_box, (r.left * k).toInt(), (top * k).toInt().coerceAtLeast(0), ((sz.w - r.right) * k).toInt().coerceAtLeast(0), 0)
                setTextViewTextSize(R.id.clock_text, TypedValue.COMPLEX_UNIT_PX, size * k); setTextColor(R.id.clock_text, color)
                setCharSequence(R.id.clock_text, "setFormat12Hour", f12); setCharSequence(R.id.clock_text, "setFormat24Hour", f24)
            })
        }
        digits(l.hour, l.size, "hh", "HH", R.layout.flip_digits, ink, DsR.font.anton_regular); digits(l.min, l.size, "mm", "mm", R.layout.flip_digits, ink, DsR.font.anton_regular)
        val ds = l.date.height() * 0.62f; val dp1 = pen(ctx, ds); Kit.fit(dp1, "mié 30 sept · a. m.", ds, l.date.width(), ds * 0.5f)
        if (!l.date.isEmpty) digits(l.date, dp1.textSize, "EEE d MMM · a", "EEE d MMM", R.layout.custom_clock_bc, Color.argb(235, 255, 255, 255), DsR.font.inter_semibold)
        v.setContentDescription(R.id.canvas_root, Kit.hm(ctx)); v.setOnClickPendingIntent(R.id.canvas_root, Kit.alarms(ctx, 793)); Kit.push(mgr, id, v)
    }

    class Place(val hour: RectF, val min: RectF, val date: RectF, val size: Float)
    companion object {
        val LOOKS = listOf("negro" to "Negro", "blanco" to "Blanco", "acento" to "Mi color")
        fun look(ctx: Context) = Prefs.p(ctx).getString("flipLook", "negro").takeIf { x -> LOOKS.any { it.first == x } } ?: "negro"
        fun setLook(ctx: Context, l: String) = Prefs.p(ctx).edit().putString("flipLook", l).commit()

        /** Lado a lado o, si es angosto y alto, una sobre otra. */
        fun places(sz: Kit.Size): Place {
            val dp = sz.w.toFloat() / sz.wDp; val rect = LiquidGlass.cardRect(sz.w.toFloat(), sz.h.toFloat(), dp); val pad = minOf(rect.width(), rect.height()) * 0.09f; val gap = pad * 0.75f
            val dh = if (rect.height() > 96 * dp) minOf(rect.height() * 0.15f, 26 * dp) else 0f; val a = RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad - if (dh > 0) dh + pad * 0.35f else 0f)
            val tall = a.height() > a.width() * 1.2f; val w = if (tall) minOf(a.width(), (a.height() - gap) / 2 * 1.35f) else minOf((a.width() - gap) / 2, a.height() * 1.25f); val h = if (tall) minOf((a.height() - gap) / 2, w * 1.1f) else minOf(a.height(), w * 1.15f)
            val cx = a.centerX(); val cy = a.centerY(); val size = minOf(h * 0.78f, w * 0.86f)
            val (h1, m1) = if (tall) RectF(cx - w / 2, cy - gap / 2 - h, cx + w / 2, cy - gap / 2) to RectF(cx - w / 2, cy + gap / 2, cx + w / 2, cy + gap / 2 + h)
                else RectF(cx - gap / 2 - w, cy - h / 2, cx - gap / 2, cy + h / 2) to RectF(cx + gap / 2, cy - h / 2, cx + gap / 2 + w, cy + h / 2)
            return Place(h1, m1, if (dh > 0) RectF(rect.left + pad, rect.bottom - pad * 0.8f - dh, rect.right - pad, rect.bottom - pad * 0.8f) else RectF(), size)
        }

        fun draw(ctx: Context, sz: Kit.Size, look: String): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, _) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0x90); val l = places(sz); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val acc = Themes.current(ctx).accent(ctx)
            val (top, bot) = when (look) { "blanco" -> 0xFFFBFBFD.toInt() to 0xFFE2E4EA.toInt(); "acento" -> ColorUtils.blendARGB(acc, Color.BLACK, 0.52f) to ColorUtils.blendARGB(acc, Color.BLACK, 0.66f); else -> 0xFF2B2D33.toInt() to 0xFF17181C.toInt() }
            for (r in listOf(l.hour, l.min)) {
                val rad = minOf(r.width(), r.height()) * 0.13f
                p.setShadowLayer(r.height() * 0.06f, 0f, r.height() * 0.025f, Color.argb(150, 0, 0, 10)); p.color = bot; c.drawRoundRect(r, rad, rad, p); p.clearShadowLayer()
                // La mitad de arriba recibe la luz; la de abajo arranca en sombra, pegada a la bisagra
                val clip = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }; c.save(); c.clipPath(clip)
                p.shader = LinearGradient(0f, r.top, 0f, r.centerY(), top, ColorUtils.blendARGB(top, bot, 0.55f), Shader.TileMode.CLAMP); c.drawRect(r.left, r.top, r.right, r.centerY(), p)
                p.shader = LinearGradient(0f, r.centerY(), 0f, r.bottom, ColorUtils.blendARGB(bot, Color.BLACK, if (look == "blanco") 0.06f else 0.3f), bot, Shader.TileMode.CLAMP); c.drawRect(r.left, r.centerY(), r.right, r.bottom, p); p.shader = null; c.restore()
                p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, 0.8f * dp); p.color = Color.argb(if (look == "blanco") 150 else 46, 255, 255, 255); c.drawPath(clip, p); p.style = Paint.Style.FILL
            }
            return out
        }
        /** La bisagra, encima de los números: los parte por la mitad. */
        private fun hinge(sz: Kit.Size, look: String): Bitmap {
            val out = Bitmap.createBitmap(sz.w, sz.h, Bitmap.Config.ARGB_8888); val c = Canvas(out); val p = Paint(Paint.ANTI_ALIAS_FLAG); val l = places(sz)
            for (r in listOf(l.hour, l.min)) {
                val t = maxOf(1.5f, r.height() * 0.016f); val y = r.centerY()
                p.shader = LinearGradient(0f, y, 0f, y + r.height() * 0.2f, Color.argb(if (look == "blanco") 34 else 70, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP); c.drawRect(r.left, y, r.right, y + r.height() * 0.2f, p); p.shader = null
                p.color = Color.argb(if (look == "blanco") 150 else 235, 8, 8, 12); c.drawRect(r.left, y - t / 2, r.right, y + t / 2, p); p.color = Color.argb(if (look == "blanco") 200 else 40, 255, 255, 255); c.drawRect(r.left, y + t / 2, r.right, y + t, p)
                val pw = r.width() * 0.028f; val ph = r.height() * 0.11f; p.color = if (look == "blanco") 0xFF9EA3AE.toInt() else 0xFF050608.toInt()
                for (x in listOf(r.left + pw * 0.2f, r.right - pw * 1.2f)) c.drawRoundRect(RectF(x, y - ph / 2, x + pw, y + ph / 2), pw * 0.4f, pw * 0.4f, p)
            }
            return out
        }
    }
}

internal fun MainActivity.flipPlate(): View = ui.plateCard().apply {
    val a = this@flipPlate; addView(ui.sectionTitle("Color de las tarjetas"))
    addView(ui.segmented(FlipClockWidget.LOOKS, FlipClockWidget.look(a)) { FlipClockWidget.setLook(a, it); after(FlipClockWidget::class.java, "flip") }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    addView(ui.note("La hora avanza sola, sin gastar batería. Los números cambian de una vez: Android no deja animar su caída."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
}

// ---------------------------------------------------------------------------- Foto

/** Una foto con su marco, una frase y su fecha. */
data class Framed(val id: Int, val text: String, val photo: String, val frame: String, val day: Long)

object Frames {
    const val MAX = 20
    const val TEXT_MAX = 32
    val KINDS = listOf("papel" to "Instantánea", "camara" to "Cámara retro")
    private fun sp(ctx: Context) = ctx.getSharedPreferences("marcos", Context.MODE_PRIVATE)
    private val IMG = Regex("img_[a-z0-9]{1,14}\\.jpg")

    private fun json(f: Framed) = JSONObject().put("id", f.id).put("text", f.text).put("photo", f.photo).put("frame", f.frame).put("day", f.day)
    private fun parse(o: JSONObject): Framed? {
        val photo = o.optString("photo"); if (!IMG.matches(photo)) return null
        return Framed(o.optInt("id"), o.optString("text").trim().take(TEXT_MAX), photo, o.optString("frame").takeIf { x -> KINDS.any { it.first == x } } ?: "papel", o.optLong("day").takeIf { it in -40_000L..80_000L } ?: todayNum())
    }
    fun all(ctx: Context): List<Framed> = try { val a = JSONArray(sp(ctx).getString("list", "[]")); (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) } }
        catch (e: Exception) { ErrorLog.quiet(e, "Frames"); emptyList() }
    @Synchronized private fun write(ctx: Context, l: List<Framed>) { sp(ctx).edit().putString("list", JSONArray(l.map { json(it) }).toString()).commit() }
    @Synchronized fun create(ctx: Context, photo: String, text: String = "", frame: String = "papel", day: Long = todayNum()): Framed? {
        val l = all(ctx); if (l.size >= MAX || !IMG.matches(photo)) return null
        val f = Framed((l.maxOfOrNull { it.id } ?: 0) + 1, text.trim().take(TEXT_MAX), photo, frame, day); write(ctx, l + f); return f
    }
    @Synchronized fun change(ctx: Context, id: Int, f: (Framed) -> Framed) { val old = all(ctx).firstOrNull { it.id == id }?.photo.orEmpty(); write(ctx, all(ctx).map { if (it.id == id) f(it) else it }); drop(ctx, old) }
    @Synchronized fun delete(ctx: Context, id: Int) { val old = all(ctx).firstOrNull { it.id == id }?.photo.orEmpty(); write(ctx, all(ctx).filter { it.id != id }); drop(ctx, old) }
    fun photos(ctx: Context) = all(ctx).map { it.photo }
    private fun drop(ctx: Context, photo: String) { if (photo.isNotBlank() && !Layers.inUse(ctx, photo)) LayerImages.delete(ctx, photo) }
    /** Su nombre en las listas: la frase o «Foto 2». */
    fun name(ctx: Context, f: Framed) = f.text.ifBlank { I18n.tr(ctx, "Foto {}").replace("{}", f.id.toString()) }
    fun export(ctx: Context) = JSONArray(all(ctx).map { json(it) })
    fun import(ctx: Context, a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) }.forEach { f -> if (all(ctx).none { it.photo == f.photo && it.text == f.text }) create(ctx, f.photo, f.text, f.frame, f.day) }
}

class PhotoFrameWidget : CanvasWidget() {
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { Picks.forget(ctx, "photo", it) } }
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) { super.onRestored(ctx, oldIds, newIds); Picks.restored(ctx, "photo", oldIds, newIds) }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 170, 180); val list = Frames.all(ctx); val f = Picks.resolve(ctx, "photo", id, list.map { it.id }, Kit.ids(ctx, PhotoFrameWidget::class.java))?.let { n -> list.first { it.id == n } }
        val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer); v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, f))
        v.setContentDescription(R.id.canvas_root, f?.let { I18n.tr(ctx, "Foto") + ", " + Frames.name(ctx, it) } ?: I18n.tr(ctx, "Elige una foto"))
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 8800 + id % 500) { putExtra("ficha", "photo").putExtra("lookCopy", id) }); Kit.push(mgr, id, v)
    }

    companion object {
        fun draw(ctx: Context, sz: Kit.Size, f: Framed?): Bitmap {
            val out = Bitmap.createBitmap(sz.w, sz.h, Bitmap.Config.ARGB_8888); val c = Canvas(out); val dp = sz.w.toFloat() / sz.wDp; val art = f?.let { LayerImages.load(ctx, it.photo) }
            val text = if (f == null) I18n.tr(ctx, "Elige una foto") else f.text; val day = LocalDate.ofEpochDay(f?.day ?: todayNum())
            if (f?.frame == "camara") camera(ctx, c, sz, dp, art, text, day) else paper(ctx, c, sz, art, text, day); return out
        }
        private fun picture(c: Canvas, r: RectF, art: Bitmap?) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); c.save(); c.clipRect(r)
            if (art != null) { val s = maxOf(r.width() / art.width, r.height() / art.height); val dw = art.width * s; val dh = art.height * s; c.drawBitmap(art, null, RectF(r.centerX() - dw / 2, r.centerY() - dh / 2, r.centerX() + dw / 2, r.centerY() + dh / 2), p) }
            else {   // Un atardecer dibujado, mientras no hay foto
                p.shader = LinearGradient(0f, r.top, 0f, r.bottom, intArrayOf(0xFF5B6FB8.toInt(), 0xFFE58F8A.toInt(), 0xFFFFC98A.toInt()), floatArrayOf(0f, 0.5f, 0.72f), Shader.TileMode.CLAMP); c.drawRect(r, p)
                val sx = r.left + r.width() * 0.66f; val sy = r.top + r.height() * 0.58f; val sr = r.width() * 0.08f; p.shader = RadialGradient(sx, sy, sr * 4, Color.argb(190, 255, 240, 200), Color.TRANSPARENT, Shader.TileMode.CLAMP); c.drawCircle(sx, sy, sr * 4, p); p.shader = null; p.color = 0xFFFFF4D8.toInt(); c.drawCircle(sx, sy, sr, p)
                for ((i, k) in listOf(0xFF8A5A86.toInt(), 0xFF4A3A6B.toInt(), 0xFF231F40.toInt()).withIndex()) { p.color = k; val y = r.top + r.height() * (0.62f + i * 0.12f); c.drawPath(Path().apply { moveTo(r.left, r.bottom); lineTo(r.left, y); cubicTo(r.left + r.width() * 0.3f, y - r.height() * (0.16f - i * 0.1f), r.left + r.width() * 0.6f, y + r.height() * (0.1f - i * 0.07f), r.right, y - r.height() * 0.05f * (1 - i)); lineTo(r.right, r.bottom); close() }, p) }
            }
            c.restore()
        }

        /** Foto instantánea: papel claro apenas ladeado, una chinche y la frase a mano. */
        private fun paper(ctx: Context, c: Canvas, sz: Kit.Size, art: Bitmap?, text: String, day: LocalDate) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val W = sz.w.toFloat(); val H = sz.h.toFloat(); val m = minOf(W, H) * 0.045f
            // Nunca tan ancha que la foto quede como una franja
            val ph = H - m * 2.2f; val pw = minOf(W - m * 2.2f, ph * 1.3f); val r = RectF(W / 2 - pw / 2, H / 2 - ph / 2, W / 2 + pw / 2, H / 2 + ph / 2); val k = minOf(pw, ph)
            c.save(); c.rotate(-2f, W / 2, H / 2)
            p.setShadowLayer(k * 0.04f, 0f, k * 0.018f, Color.argb(150, 0, 0, 10)); p.color = 0xFFF6F2E8.toInt(); c.drawRoundRect(r, k * 0.018f, k * 0.018f, p); p.clearShadowLayer()
            p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, Color.argb(90, 255, 255, 255), Color.argb(34, 120, 96, 60), Shader.TileMode.CLAMP); c.drawRoundRect(r, k * 0.018f, k * 0.018f, p); p.shader = null
            val e = k * 0.06f; val foot = k * 0.19f; val q = RectF(r.left + e, r.top + e, r.right - e, r.bottom - foot); picture(c, q, art)
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, k * 0.005f); p.color = Color.argb(70, 0, 0, 0); c.drawRect(q, p); p.style = Paint.Style.FILL
            val line = text.ifBlank { day.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", I18n.locale(ctx))).replace(".", "") }
            p.typeface = Typeface.create("cursive", Typeface.BOLD); p.color = 0xFF2C2A33.toInt(); p.textAlign = Paint.Align.CENTER; val fs = foot * 0.58f; Kit.fit(p, line, fs, q.width(), fs * 0.55f); c.drawText(Kit.ellipsize(p, line, q.width()), r.centerX(), r.bottom - foot / 2 + p.textSize * 0.34f, p)
            // La chinche
            val t = k * 0.032f; val y = r.top + t * 0.7f; p.setShadowLayer(t * 0.8f, t * 0.3f, t * 0.6f, Color.argb(150, 0, 0, 0)); p.shader = RadialGradient(r.centerX() - t * 0.35f, y - t * 0.4f, t * 1.6f, 0xFFFF8E86.toInt(), 0xFFB5231F.toInt(), Shader.TileMode.CLAMP); c.drawCircle(r.centerX(), y, t, p); p.shader = null; p.clearShadowLayer(); c.restore()
        }

        /** Cámara de los 2000: cuerpo oscuro, pantalla con esquinas, punto rojo y fecha. */
        private fun camera(ctx: Context, c: Canvas, sz: Kit.Size, dp: Float, art: Bitmap?, text: String, day: LocalDate) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val o = LiquidGlass.cardRect(sz.w.toFloat(), sz.h.toFloat(), dp); val k = minOf(o.width(), o.height()); val rad = k * 0.13f
            p.setShadowLayer(k * 0.03f, 0f, k * 0.012f, Color.argb(140, 0, 0, 10)); p.shader = LinearGradient(0f, o.top, 0f, o.bottom, 0xFF4A515E.toInt(), 0xFF23272F.toInt(), Shader.TileMode.CLAMP); c.drawRoundRect(o, rad, rad, p); p.shader = null; p.clearShadowLayer()
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, 0.9f * dp); p.color = Color.argb(80, 255, 255, 255); c.drawRoundRect(o, rad, rad, p); p.style = Paint.Style.FILL
            val s = RectF(o).apply { inset(k * 0.065f, k * 0.065f) }; p.color = 0xFF07080B.toInt(); c.drawRoundRect(s, rad * 0.62f, rad * 0.62f, p); val q = RectF(s).apply { inset(k * 0.022f, k * 0.022f) }; val clip = Path().apply { addRoundRect(q, rad * 0.45f, rad * 0.45f, Path.Direction.CW) }
            c.save(); c.clipPath(clip); picture(c, q, art); p.shader = LinearGradient(0f, q.top, 0f, q.bottom, intArrayOf(Color.argb(120, 0, 0, 0), Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(150, 0, 0, 0)), floatArrayOf(0f, 0.3f, 0.66f, 1f), Shader.TileMode.CLAMP); c.drawRect(q, p); p.shader = null; c.restore()
            val g = k * 0.05f; val b = RectF(q).apply { inset(g, g) }; val len = k * 0.11f; p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, k * 0.011f); p.strokeCap = Paint.Cap.ROUND; p.color = Color.argb(215, 255, 255, 255)
            for ((x, y, dx, dy) in listOf(listOf(b.left, b.top, 1f, 1f), listOf(b.right, b.top, -1f, 1f), listOf(b.left, b.bottom, 1f, -1f), listOf(b.right, b.bottom, -1f, -1f))) c.drawPath(Path().apply { moveTo(x + dx * len, y); lineTo(x, y); lineTo(x, y + dy * len) }, p)
            p.style = Paint.Style.FILL; val fs = minOf(k * 0.085f, 17 * dp); val x0 = b.left + g * 0.8f; val x1 = b.right - g * 0.8f; val ty = b.top + g * 0.7f + fs * 0.8f; p.color = 0xFFFF3B30.toInt(); c.drawCircle(x0 + fs * 0.32f, ty - fs * 0.34f, fs * 0.3f, p)
            fun mono(a: Paint.Align, col: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, DsR.font.doto_black); textSize = fs; color = col; textAlign = a; setShadowLayer(fs * 0.25f, 0f, 0f, Color.argb(220, 0, 0, 0)) }
            c.drawText("REC", x0 + fs * 0.85f, ty, pen(ctx, fs * 0.95f))
            // Una pila llena
            val bw = fs * 1.35f; val bh = fs * 0.68f; val br = RectF(x1 - bw, ty - bh, x1, ty); p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.2f, fs * 0.09f); p.color = Color.WHITE; c.drawRoundRect(br, bh * 0.2f, bh * 0.2f, p); p.style = Paint.Style.FILL; c.drawRect(RectF(br).apply { inset(bh * 0.24f, bh * 0.24f) }, p); c.drawRect(br.right + bh * 0.08f, br.centerY() - bh * 0.18f, br.right + bh * 0.24f, br.centerY() + bh * 0.18f, p)
            val by = b.bottom - g * 0.7f; val date = day.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")); val dp2 = mono(Paint.Align.RIGHT, 0xFFFFB14A.toInt()); val dw = dp2.measureText(date); c.drawText(date, x1, by, dp2)
            val room = x1 - x0 - dw - fs * 0.6f
            if (text.isNotBlank()) if (room > fs * 5) c.line(pen(ctx, fs * 0.95f), text, x0, by, fs * 0.95f, room) else c.line(pen(ctx, fs * 0.95f), text, x0, by - fs * 1.25f, fs * 0.95f, x1 - x0)
        }
    }
}

internal fun MainActivity.photoPlate(): View {
    val a = this; val card = ui.plateCard(); val list = Frames.all(this); val cls = PhotoFrameWidget::class.java
    card.addView(ui.sectionTitle("Tus fotos")); card.addView(ui.note(if (list.isEmpty()) "Elige una foto de tu teléfono, ponle un marco y escríbele algo. No sale de tu teléfono." else "Toca una foto para cambiar su frase, su marco o su fecha."))
    val f = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", I18n.locale(this))
    list.forEach { x ->
        card.addView(ui.actionRow(Frames.name(this, x), R.drawable.ic_image, I18n.tr(this, Frames.KINDS.first { it.first == x.frame }.second) + "  ·  " + LocalDate.ofEpochDay(x.day).format(f).replace(".", "")).apply { setOnClickListener {
            val items = listOf<Pair<String, () -> Unit>>(
                "Agregar a mi pantalla" to { Picks.expect(a, "photo", x.id); addWidget(cls); Unit },
                (if (x.text.isBlank()) "Escribir una frase" else "Cambiar la frase") to { askName("Tu frase", x.text, Frames.TEXT_MAX) { t -> Frames.change(a, x.id) { it.copy(text = t) }; after(cls, "photo") } },
                (if (x.frame == "papel") "Usar marco de cámara retro" else "Usar marco de instantánea") to { Frames.change(a, x.id) { it.copy(frame = if (it.frame == "papel") "camara" else "papel") }; after(cls, "photo") },
                "Cambiar la foto" to { pickLayerImage { p -> Frames.change(a, x.id) { it.copy(photo = p) }; after(cls, "photo") } },
                "Cambiar fecha" to { val d = LocalDate.ofEpochDay(x.day); pickDate(Now.cal().apply { set(d.year, d.monthValue - 1, d.dayOfMonth) }) { y, m, dd -> Frames.change(a, x.id) { it.copy(day = LocalDate.of(y, m + 1, dd).toEpochDay()) }; after(cls, "photo") } },
                "Borrar" to { Frames.delete(a, x.id); after(cls, "photo") })
            ui.sheet(Frames.name(a, x), items = items.map { it.first }, onItem = { items[it].second() })
        } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    }
    card.addView((if (list.isEmpty()) ui.primary("Elegir una foto") else ui.secondary("Elegir otra foto")).apply { setOnClickListener {
        ui.sheet("¿Con qué marco?", items = Frames.KINDS.map { it.second }, onItem = { n -> pickLayerImage { p -> if (Frames.create(a, p, frame = Frames.KINDS[n].first) == null) { LayerImages.delete(a, p); toast("Ya tienes 20 fotos. Borra alguna para poner otra.") } else after(cls, "photo") } })
    } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    copiesRows(card, "photo", cls, list.map { it.id to Frames.name(this, it) }); return card
}

// ---------------------------------------------------------------------------- Luna y sol

/** La fase de la luna, calculada en el teléfono (fórmula corta de Meeus; se equivoca en menos de un grado). */
object Moon {
    /** Ángulo entre la luna y el sol: 0 nueva, 90 creciente, 180 llena, 270 menguante. */
    fun angle(ms: Long): Double {
        val d = ms / 86_400_000.0 + 2440587.5 - 2451545.0; fun s(x: Double) = Math.sin(Math.toRadians(x))
        val e = 297.8502 + 12.19074912 * d; val m = 357.5291 + 0.98560028 * d; val n = 134.9634 + 13.06499295 * d
        return (e + 6.289 * s(n) - 2.1 * s(m) + 1.274 * s(2 * e - n) + 0.658 * s(2 * e) + 0.214 * s(2 * n) + 0.11 * s(e)).mod(360.0)
    }
    fun lit(angle: Double) = ((1 - Math.cos(Math.toRadians(angle))) / 2).toFloat()
    val NAMES = listOf("Luna nueva", "Luna creciente", "Cuarto creciente", "Gibosa creciente", "Luna llena", "Gibosa menguante", "Cuarto menguante", "Luna menguante")
    /** Las cuatro principales duran un día; el resto del ciclo es de las intermedias. */
    fun phase(a: Double): Int { for (i in 0..4) if (Math.abs(a - i * 90) < 6.1) return (i * 2) % 8; return (a / 90).toInt() * 2 + 1 }
    /** Días (redondeados) hasta la próxima luna llena. */
    fun toFull(ms: Long): Int { var h = 0; while (h < 24 * 31) { val a = angle(ms + h * 3_600_000L); val b = angle(ms + (h + 1) * 3_600_000L); if (a <= 180 && b > 180) break; h++ }; return Math.round(h / 24f) }
}

class MoonWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 150); val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer); val (b, text) = draw(ctx, sz, Now.ms(), Prefs.sunTimes(ctx), south(ctx))
        v.setImageViewBitmap(R.id.canvas_img, b); v.setContentDescription(R.id.canvas_root, text); v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 794) { putExtra("ficha", "moon") }); Kit.push(mgr, id, v)
    }

    companion object {
        /** Al sur del ecuador la luna se ve al revés. */
        private fun south(ctx: Context) = Prefs.lat(ctx).let { !it.isNaN() && it < 0 }
        private fun mins(t: String): Int? { val p = t.split(":"); val h = p.getOrNull(0)?.toIntOrNull() ?: return null; val m = p.getOrNull(1)?.take(2)?.toIntOrNull() ?: return null; return h * 60 + m }
        private fun clock(ctx: Context, m: Int) = Kit.hm(ctx, Now.cal().apply { set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60) }.timeInMillis)

        fun draw(ctx: Context, sz: Kit.Size, now: Long, sun: Pair<String, String>, south: Boolean): Pair<Bitmap, String> {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA6); val w = rect.width(); val h = rect.height(); val pad = minOf(w, h) * 0.1f; val wide = w > h * 1.5f
            val a = Moon.angle(now); val pct = Math.round(Moon.lit(a) * 100); val ph = Moon.phase(a); val name = I18n.tr(ctx, Moon.NAMES[ph]); val n = Moon.toFull(now)
            val next = if (ph == 4) I18n.tr(ctx, "se ve completa") else if (n <= 1) I18n.tr(ctx, "llena mañana") else I18n.tr(ctx, "llena en {} días").replace("{}", n.toString())
            val rise = mins(sun.first); val set = mins(sun.second); val hasSun = rise != null && set != null && set > rise && h > (if (wide) 92 else 140) * dp
            // A lo ancho: la luna a la izquierda y lo demás a la derecha. Cuadrado: todo en columna
            val sunH = if (!hasSun) 0f else if (wide) h * 0.46f else minOf(h * 0.32f, w * 0.42f)
            val r = if (wide) minOf(h / 2 - pad, w * 0.2f) else if (h < 130 * dp) h * 0.27f else minOf(w * 0.24f, (h - sunH) * 0.27f); val fs = if (wide) minOf(h * 0.15f, 21 * dp) else minOf(w * 0.105f, h * 0.085f, 20 * dp).coerceAtLeast(11 * dp)
            val mx = if (wide) rect.left + pad + r else rect.centerX(); val my = if (wide) rect.centerY() else rect.top + pad * 0.8f + r
            sky(c, rect, mx, my, r, LiquidGlass.radius(w, h, dp)); c.drawBitmap(moon((r * 2).toInt().coerceAtLeast(16), a, south), null, RectF(mx - r, my - r, mx + r, my + r), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            val L = if (wide) mx + r + pad * 1.3f else rect.left + pad; val R = rect.right - pad; val al = if (wide) Paint.Align.LEFT else Paint.Align.CENTER; val tx = if (wide) L else rect.centerX()
            val ty = if (wide) (if (hasSun) rect.top + pad + fs * 0.85f else rect.centerY() - fs * 0.35f) else my + r + fs * 1.3f
            c.line(pen(ctx, fs, align = al), name, tx, ty, fs, R - L); if (ty + fs * 1.4f < rect.bottom - sunH - pad * 0.2f) c.line(pen(ctx, fs * 0.78f, Color.argb(225, 255, 255, 255), false, al), "$pct % · $next", tx, ty + fs * 1.15f, fs * 0.78f, R - L)
            var text = "$name, $pct %, $next"
            if (hasSun) { text += ". " + I18n.tr(ctx, "Amanece {}").replace("{}", clock(ctx, rise!!)) + ", " + I18n.tr(ctx, "Atardece {}").replace("{}", clock(ctx, set!!)); val cal = Now.cal().apply { timeInMillis = now }
                sunPath(ctx, c, RectF(L, rect.bottom - pad * 0.8f - sunH + fs * 0.4f, R, rect.bottom - pad * 0.8f), rise, set, cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE), fs * 0.78f, dp) }
            return out to text
        }

        /** Resplandor de la luna y unas estrellas, dentro de la tarjeta. */
        private fun sky(c: Canvas, rect: RectF, x: Float, y: Float, r: Float, rad: Float) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); c.save(); c.clipPath(Path().apply { addRoundRect(rect, rad, rad, Path.Direction.CW) })
            p.shader = RadialGradient(x, y, r * 2.4f, Color.argb(96, 190, 205, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP); c.drawRect(rect, p); p.shader = null
            val rs = java.util.Random(11); for (i in 0 until 34) { val sx = rect.left + rs.nextFloat() * rect.width(); val sy = rect.top + rs.nextFloat() * rect.height(); p.color = Color.argb(40 + rs.nextInt(90), 255, 255, 255); c.drawCircle(sx, sy, r * (0.008f + rs.nextFloat() * 0.014f), p) }; c.restore()
        }

        /** El camino del sol en el día: arriba de la línea hay luz; el punto es ahora. */
        private fun sunPath(ctx: Context, c: Canvas, b: RectF, rise: Int, set: Int, now: Int, fs: Float, dp: Float) {
            val base = b.bottom - fs * 1.35f; val top = b.top + fs * 0.5f; val noon = (rise + set) / 2f
            fun hgt(m: Float) = Math.cos(2 * Math.PI * (m - noon) / 1440.0).toFloat()
            val lo = hgt(rise.toFloat()); val amp = (base - top) / (1 - lo).coerceAtLeast(0.2f)
            fun x(m: Float) = b.left + b.width() * m / 1440f
            fun y(m: Float) = minOf(base - (hgt(m) - lo) * amp, base + fs * 0.45f)
            val gold = 0xFFFFC46B.toInt(); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = maxOf(2f, 2.2f * dp) }
            val day = Path().apply { moveTo(x(rise.toFloat()), base); var m = rise; while (m <= set) { lineTo(x(m.toFloat()), y(m.toFloat())); m += 12 }; lineTo(x(set.toFloat()), base) }
            val f = Paint(Paint.ANTI_ALIAS_FLAG); f.shader = LinearGradient(0f, top, 0f, base, ColorUtils.setAlphaComponent(gold, 110), ColorUtils.setAlphaComponent(gold, 0), Shader.TileMode.CLAMP); c.drawPath(day, f); f.shader = null; p.color = gold; c.drawPath(day, p)
            p.strokeWidth = maxOf(1f, 1f * dp); p.color = Color.argb(110, 255, 255, 255); c.drawLine(b.left, base, b.right, base, p)
            val sx = x(now.toFloat()); val up = now in rise..set; val sy = if (up) y(now.toFloat()) else base; val sr = minOf(fs * 0.42f, 7 * dp); f.shader = RadialGradient(sx, sy, sr * 3, ColorUtils.setAlphaComponent(if (up) gold else 0xFFC9D4FF.toInt(), 150), Color.TRANSPARENT, Shader.TileMode.CLAMP); c.drawCircle(sx, sy, sr * 3, f); f.shader = null; f.color = if (up) 0xFFFFE3AE.toInt() else 0xFFDDE4FF.toInt(); c.drawCircle(sx, sy, sr, f)
            val t1 = "↑ " + clock(ctx, rise); val t2 = clock(ctx, set) + " ↓"; c.line(pen(ctx, fs), t1, b.left, b.bottom, fs, b.width() * 0.48f); c.line(pen(ctx, fs, align = Paint.Align.RIGHT), t2, b.right, b.bottom, fs, b.width() * 0.48f)
        }

        /** La luna de ese ángulo: mares y cráteres dibujados, con la sombra en su sitio y el borde suave. */
        fun moon(px: Int, angle: Double, south: Boolean): Bitmap {
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b); val r = px / 2f; val p = Paint(Paint.ANTI_ALIAS_FLAG); val disc = Path().apply { addCircle(r, r, r * 0.985f, Path.Direction.CW) }
            fun face(c: Canvas) {
                c.save(); c.clipPath(disc); p.shader = RadialGradient(r * 0.85f, r * 0.8f, r * 1.35f, intArrayOf(0xFFFBF8EE.toInt(), 0xFFE3DFD3.toInt(), 0xFFA9A79F.toInt()), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, r * 2, r * 2, p); p.shader = null
                // Los mares, donde están de verdad (norte arriba)
                p.maskFilter = BlurMaskFilter(r * 0.07f, BlurMaskFilter.Blur.NORMAL)
                for (m in listOf(floatArrayOf(-.28f, -.46f, .30f, .26f), floatArrayOf(.24f, -.42f, .17f, .16f), floatArrayOf(.40f, -.14f, .21f, .16f), floatArrayOf(.73f, -.28f, .09f, .12f), floatArrayOf(.63f, .12f, .12f, .17f), floatArrayOf(.46f, .26f, .09f, .09f), floatArrayOf(-.62f, -.12f, .22f, .38f), floatArrayOf(-.55f, .40f, .11f, .11f), floatArrayOf(-.20f, .34f, .18f, .14f), floatArrayOf(-.18f, .02f, .16f, .10f), floatArrayOf(0f, -.78f, .34f, .05f)))
                    { p.color = Color.argb(104, 104, 106, 114); c.drawOval(r + (m[0] - m[2]) * r, r + (m[1] - m[3]) * r, r + (m[0] + m[2]) * r, r + (m[1] + m[3]) * r, p) }
                // Cráteres claros y sus rayos
                p.maskFilter = BlurMaskFilter(maxOf(1f, r * 0.018f), BlurMaskFilter.Blur.NORMAL); p.strokeCap = Paint.Cap.ROUND
                for ((x, y, s) in listOf(Triple(-.10f, .70f, .055f), Triple(-.34f, -.16f, .045f), Triple(-.62f, -.14f, .03f), Triple(-.72f, -.38f, .035f))) { p.color = Color.argb(200, 255, 253, 246); c.drawCircle(r + x * r, r + y * r, s * r, p); p.strokeWidth = r * 0.014f; p.color = Color.argb(70, 255, 253, 246); for (i in 0 until 9) { val an = i * 0.7 + x * 9; c.drawLine(r + x * r, r + y * r, r + x * r + (Math.cos(an) * s * r * 6).toFloat(), r + y * r + (Math.sin(an) * s * r * 6).toFloat(), p) } }
                val rs = java.util.Random(5); for (i in 0 until 46) { val x = r * 2 * rs.nextFloat(); val y = r * (0.9f + 1.05f * rs.nextFloat()); val s = r * (0.012f + 0.03f * rs.nextFloat()); p.color = Color.argb(46, 70, 70, 76); c.drawCircle(x, y, s, p); p.color = Color.argb(60, 255, 255, 250); c.drawCircle(x + s * 0.4f, y + s * 0.4f, s * 0.7f, p) }
                p.maskFilter = null; c.restore()
            }
            // La parte con sol: medio disco y media elipse que crece o mengua
            val full = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val fc = Canvas(full); face(fc); val right = angle < 180; val k = Math.cos(Math.toRadians(angle)).toFloat()
            val lit = Path().apply { val s = if (right) 1f else -1f; val big = r * 1.3f; moveTo(r, -big); for (i in 0..60) { val t = -Math.PI / 2 + Math.PI * i / 60; lineTo(r + s * k * (Math.cos(t) * r).toFloat(), r + (Math.sin(t) * r).toFloat()) }; lineTo(r, r * 2 + big); lineTo(r + s * big * 2, r * 2 + big); lineTo(r + s * big * 2, -big); close() }
            val mask = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); Canvas(mask).drawPath(lit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; maskFilter = BlurMaskFilter(maxOf(1f, r * 0.045f), BlurMaskFilter.Blur.NORMAL) })
            fc.drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
            // La parte oscura se adivina apenas
            p.color = Color.argb(150, 34, 38, 54); c.drawPath(disc, p); p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, r * 0.012f); p.color = Color.argb(60, 200, 210, 240); c.drawPath(disc, p); p.style = Paint.Style.FILL; c.drawBitmap(full, 0f, 0f, null)
            return if (south) Bitmap.createBitmap(b, 0, 0, px, px, Matrix().apply { postRotate(180f) }, true) else b
        }
    }
}
