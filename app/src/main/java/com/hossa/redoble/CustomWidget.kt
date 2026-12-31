package com.hossa.redoble

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.hossa.redoble.designsystem.R as DsR

/** «Mi widget»: dibuja las capas de [Layers] (en el orden de la lista; ocultas no se dibujan). */
class CustomWidget : CanvasWidget() {
    /** Al quitar una copia: se borran su aspecto y sus capas propias. */
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { Layers.forget(ctx, it) } }

    /** Teléfono nuevo: las capas propias de cada copia pasan a su número nuevo. */
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) {
        Layers.restored(ctx, oldIds, newIds); super.onRestored(ctx, oldIds, newIds)
    }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 280, 150)
        MyWidgets.claim(ctx, "custom", id)
        val doc = Layers.load(ctx, id)
        val track = NowPlaying.currentTrack(ctx)
        val playing = NowPlaying.currentPlaying(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_custom)
        val clocks = ArrayList<ClockSpot>(); val hands = ArrayList<Pair<RectF, Boolean>>(); val apps = ArrayList<AppSpot>()
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, doc, track, playing, clocks, hands, apps, myApps(ctx, id)))
        placeClocks(ctx, v, sz, clocks)
        placeHands(ctx, v, sz, hands)
        placeApps(ctx, v, sz, apps)
        val withButtons = doc.any { it.kind == "buttons" && it.visible }
        Kit.hot(v, Kit.musicApp(ctx, 760), if (withButtons) listOf(
            Kit.action(ctx, 761, Player.ACTION_PREV), Kit.action(ctx, 762, Player.ACTION_PLAY_PAUSE), Kit.action(ctx, 763, Player.ACTION_NEXT)) else emptyList())
        // TalkBack: lo que dicen los textos visibles, y los botones
        val said = doc.filter { it.visible && LayerForms.data(it).let { d -> d in Layers.DATA && d != "time" } }.joinToString(", ") { Layers.value(ctx, it.copy(data = LayerForms.data(it)), track) }
        v.setContentDescription(R.id.hot_top, said.ifBlank { I18n.tr(ctx, "Mi widget") })
        if (withButtons) {
            v.setContentDescription(R.id.hot0, I18n.tr(ctx, "Anterior"))
            v.setContentDescription(R.id.hot1, I18n.tr(ctx, if (playing) "Pausa" else "Reproducir"))
            v.setContentDescription(R.id.hot2, I18n.tr(ctx, "Siguiente"))
        }
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, CustomWidget::class.java)
        /** La hora más ancha posible: el tamaño se calcula una vez y sirve todo el día. */
        private const val WIDEST = "88:88"
        /** Cuántas veces más alta que la barra lisa es la onda de sonido. */
        private const val WAVE = 3.2f

        /** Dónde va una hora: ancla en x y línea base (en píxeles del dibujo), tamaño, alineación, color y peso. */
        class ClockSpot(val x: Float, val base: Float, val size: Float, val ascent: Float, val align: Paint.Align, val color: Int, val bold: Boolean, val dots: Boolean = false,
                        val zone: String? = null, val f12: String? = null, val f24: String? = null)

        /** La hora la lleva el reloj del sistema (TextClock): avanza sola aunque Glassbloom no redibuje. */
        internal fun placeClocks(ctx: Context, v: RemoteViews, sz: Kit.Size, clocks: List<ClockSpot>) {
            v.removeAllViews(R.id.clock_layer)
            // Del lienzo (que puede ir reducido por memoria) a píxeles de la pantalla
            val k = ctx.resources.displayMetrics.density * sz.wDp / sz.w
            val w = sz.w * k
            for (s in clocks) {
                val lay = if (s.dots) when (s.align) { Paint.Align.LEFT -> R.layout.custom_clock_dl; Paint.Align.RIGHT -> R.layout.custom_clock_dr; else -> R.layout.custom_clock_dc }
                else when (s.align) {
                    Paint.Align.LEFT -> if (s.bold) R.layout.custom_clock_bl else R.layout.custom_clock_ml
                    Paint.Align.RIGHT -> if (s.bold) R.layout.custom_clock_br else R.layout.custom_clock_mr
                    else -> if (s.bold) R.layout.custom_clock_bc else R.layout.custom_clock_mc
                }
                val c = RemoteViews(ctx.packageName, lay)
                val x = s.x * k
                // El ancla se logra con el margen: a la izquierda, a la derecha o centrando en su punto
                val left = when (s.align) { Paint.Align.LEFT -> x; Paint.Align.RIGHT -> 0f; else -> (2 * x - w).coerceAtLeast(0f) }
                val right = when (s.align) { Paint.Align.LEFT -> 0f; Paint.Align.RIGHT -> w - x; else -> (w - 2 * x).coerceAtLeast(0f) }
                c.setViewPadding(R.id.clock_box, left.toInt(), ((s.base + s.ascent) * k).toInt().coerceAtLeast(0), right.toInt(), 0)
                c.setTextViewTextSize(R.id.clock_text, TypedValue.COMPLEX_UNIT_PX, s.size * k)
                c.setTextColor(R.id.clock_text, s.color)
                // Otra ciudad u otro formato (Dos relojes)
                s.zone?.let { c.setString(R.id.clock_text, "setTimeZone", it) }
                s.f12?.let { c.setCharSequence(R.id.clock_text, "setFormat12Hour", it) }; s.f24?.let { c.setCharSequence(R.id.clock_text, "setFormat24Hour", it) }
                v.addView(R.id.clock_layer, c)
            }
            v.setViewVisibility(R.id.clock_layer, if (clocks.isEmpty()) View.GONE else View.VISIBLE)
        }

        /** Un cuadro del dibujo [r] como márgenes de una vista del tamaño del widget. */
        internal fun boxIn(ctx: Context, c: RemoteViews, id: Int, sz: Kit.Size, r: RectF) {
            val k = ctx.resources.displayMetrics.density * sz.wDp / sz.w
            c.setViewPadding(id, (r.left * k).toInt().coerceAtLeast(0), (r.top * k).toInt().coerceAtLeast(0),
                ((sz.w - r.right) * k).toInt().coerceAtLeast(0), ((sz.h - r.bottom) * k).toInt().coerceAtLeast(0))
        }

        /** Las agujas las mueve el reloj del sistema (AnalogClock): avanzan solas, sin que Glassbloom redibuje. */
        private fun placeHands(ctx: Context, v: RemoteViews, sz: Kit.Size, hands: List<Pair<RectF, Boolean>>) {
            for ((r, thin) in hands) v.addView(R.id.clock_layer, RemoteViews(ctx.packageName, if (thin) R.layout.custom_hands_thin else R.layout.custom_hands).apply { boxIn(ctx, this, R.id.hands_box, sz, r) })
            if (hands.isNotEmpty()) v.setViewVisibility(R.id.clock_layer, View.VISIBLE)
        }

        /** Una app con su ícono y el cuadro donde va. */
        class AppSpot(val slot: Int, val pkg: String, val rect: RectF)
        /** Las apps de la copia o diseño [id] (o las primeras de «Mis apps») que siguen instaladas. */
        fun myApps(ctx: Context, id: Int? = null, max: Int = 4): List<Pair<Int, String>> =
            (AppSets.own(ctx, "custom", id)?.apps?.mapIndexed { i, p -> i to p } ?: (0 until Prefs.usedSlots(ctx)).map { it to Prefs.app(ctx, it) })
                .filter { (_, pkg) -> AppSets.installed(ctx, pkg) }.take(max)

        private fun placeApps(ctx: Context, v: RemoteViews, sz: Kit.Size, apps: List<AppSpot>) {
            v.removeAllViews(R.id.app_layer)
            for (a in apps) {
                val go = ctx.packageManager.getLaunchIntentForPackage(a.pkg)?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) ?: continue
                v.addView(R.id.app_layer, RemoteViews(ctx.packageName, R.layout.custom_app).apply {
                    boxIn(ctx, this, R.id.app_box, sz, a.rect)
                    Graphics.appIcon(ctx, a.pkg, mono = Color.WHITE)?.let { setImageViewBitmap(R.id.app_icon, Badges.over(ctx, it, a.pkg)) }
                    setContentDescription(R.id.app_icon, Badges.name(ctx, a.pkg))
                    setOnClickPendingIntent(R.id.app_icon, android.app.PendingIntent.getActivity(ctx, 780 + a.slot, go,
                        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT))
                })
            }
            v.setViewVisibility(R.id.app_layer, if (apps.isEmpty()) View.GONE else View.VISIBLE)
        }

        /** Una forma de color: suave y con luz arriba, como vidrio teñido. */
        private fun shape(c: Canvas, l: Layer, r: RectF, acc: Int) {
            val col = Layers.color(l.color, acc); val a = listOf(80, 150, 235)[l.level.coerceIn(0, 2)]
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val d = r.height(); val cx = r.centerX(); val cy = r.centerY()
            p.shader = LinearGradient(0f, r.top, 0f, r.bottom, ColorUtils.setAlphaComponent(ColorUtils.blendARGB(col, Color.WHITE, 0.25f), a),
                ColorUtils.setAlphaComponent(ColorUtils.blendARGB(col, Color.BLACK, 0.25f), a), Shader.TileMode.CLAMP)
            when (l.shape) {
                "round" -> c.drawRoundRect(r, d * 0.26f, d * 0.26f, p)
                "pill" -> c.drawRoundRect(RectF(cx - d * 1.6f, r.top, cx + d * 1.6f, r.bottom), d / 2, d / 2, p)
                "halo" -> { p.style = Paint.Style.STROKE; p.strokeWidth = d * 0.13f; c.drawCircle(cx, cy, d / 2 - d * 0.065f, p) }
                "heart" -> c.drawPath(LayerForms.heart(r), p)
                "star" -> c.drawPath(Path().apply {
                    for (i in 0 until 10) { val rad = d / 2 * (if (i % 2 == 0) 1f else 0.46f); val an = Math.PI * i / 5 - Math.PI / 2
                        val x = cx + (rad * Math.cos(an)).toFloat(); val y = cy + (rad * Math.sin(an)).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }
                    close() }, p.apply { pathEffect = android.graphics.CornerPathEffect(d * 0.06f) })
                else -> c.drawCircle(cx, cy, d / 2, p)
            }
        }

        /** La esfera del reloj de agujas: aro, marcas y centro. Las agujas las pone el sistema (o [time], en las vistas previas). */
        private fun dial(ctx: Context, c: Canvas, r: RectF, col: Int, time: Boolean, form: String) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val d = r.width(); val cx = r.centerX(); val cy = r.centerY()
            val thin = form == "thin"
            if (!thin) { p.color = Color.argb(70, 0, 4, 18); c.drawCircle(cx, cy, d / 2, p) }
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND
            if (!thin) { p.strokeWidth = d * 0.014f; p.color = ColorUtils.setAlphaComponent(col, 150); c.drawCircle(cx, cy, d / 2 - d * 0.01f, p) }
            if (form == "num") font(ctx, true, d * 0.12f, Color.WHITE).apply { textAlign = Paint.Align.CENTER }.let { tp ->
                for (i in 1..12) { val an = Math.PI * i / 6; val big = i % 3 == 0; tp.textSize = d * (if (big) 0.125f else 0.085f); tp.color = if (big) Color.WHITE else ColorUtils.setAlphaComponent(col, 215)
                    c.drawText("$i", cx + (d * 0.4f * Math.sin(an)).toFloat(), cy - (d * 0.4f * Math.cos(an)).toFloat() + tp.textSize * 0.36f, tp) } }
            else for (i in 0 until 12) {
                if (thin && i % 3 != 0) continue
                val an = Math.PI * i / 6; val big = i % 3 == 0; val r0 = d * (if (big) 0.37f else 0.41f); val r1 = d * 0.44f
                p.strokeWidth = d * (if (thin) 0.012f else if (big) 0.024f else 0.012f); p.color = if (big) Color.WHITE else ColorUtils.setAlphaComponent(col, 200)
                c.drawLine(cx + (r0 * Math.sin(an)).toFloat(), cy - (r0 * Math.cos(an)).toFloat(), cx + (r1 * Math.sin(an)).toFloat(), cy - (r1 * Math.cos(an)).toFloat(), p)
            }
            if (time) {
                val m = Now.cal().get(java.util.Calendar.MINUTE); val h = Now.cal().get(java.util.Calendar.HOUR) + m / 60f
                fun hand(deg: Float, len: Float, w: Float) { val a = Math.toRadians(deg.toDouble()); p.strokeWidth = d * w; p.color = Color.WHITE
                    c.drawLine(cx, cy, cx + (d * len * Math.sin(a)).toFloat(), cy - (d * len * Math.cos(a)).toFloat(), p) }
                if (thin) { hand(h * 30f, 0.25f, 0.02f); hand(m * 6f, 0.4f, 0.013f) } else { hand(h * 30f, 0.23f, 0.04f); hand(m * 6f, 0.34f, 0.026f) }
            }
            p.style = Paint.Style.FILL; p.color = col; c.drawCircle(cx, cy, d * (if (thin) 0.022f else 0.034f), p)
        }

        private fun ring(ctx: Context, c: Canvas, r: RectF, l: Layer, acc: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val d = r.width(); val lv = BatteryMonitor.level(ctx); val w = d * 0.105f
            val o = RectF(r.left + w / 2, r.top + w / 2, r.right - w / 2, r.bottom - w / 2)
            p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND
            p.color = Color.argb(60, 255, 255, 255); c.drawOval(o, p)
            p.color = LayerForms.batteryColor(l, lv, acc)
            if (lv > 0) c.drawArc(o, -90f, 360f * lv / 100f, false, p)
            val tp = font(ctx, true, d * 0.27f, Color.WHITE).apply { textAlign = Paint.Align.CENTER }
            c.drawText(if (lv < 0) "—" else "$lv%", r.centerX(), r.centerY() + d * 0.095f, tp)
        }

        /** Al cambiar el día, si alguna copia muestra la fecha (la hora avanza sola). */
        fun minute(ctx: Context) {
            val ids = Kit.ids(ctx, CustomWidget::class.java); if (ids.isEmpty()) return
            // El próximo evento se mira cada cuarto de hora
            if (Now.cal().get(java.util.Calendar.MINUTE) % 15 == 0 && Layers.shows(ctx, "event", ids)) { updateAll(ctx); return }
            val midnight = Now.cal().let { it.get(java.util.Calendar.HOUR_OF_DAY) == 0 && it.get(java.util.Calendar.MINUTE) == 0 }
            // La hoja de calendario cuenta como fecha
            if (midnight && Layers.shows(ctx, "date", ids)) updateAll(ctx)
        }

        /** Al cambiar la batería, solo si alguna copia la muestra. */
        @Volatile private var lastBattery = -1
        fun battery(ctx: Context) {
            val ids = Kit.ids(ctx, CustomWidget::class.java); if (ids.isEmpty()) return
            val lv = BatteryMonitor.level(ctx); if (lv == lastBattery) return
            lastBattery = lv
            if (Layers.shows(ctx, "battery", ids)) updateAll(ctx)
        }

        private fun font(ctx: Context, bold: Boolean, size: Float, color: Int, dots: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Kit.font(ctx, if (dots) DsR.font.doto_black else if (bold) DsR.font.inter_semibold else DsR.font.inter_medium)
            textSize = size; this.color = color
            setShadowLayer(size * 0.2f, 0f, size * 0.05f, Color.argb(200, 0, 0, 20))
        }

        /** La barra de progreso dentro de [tube] (vacía, con el avance y el borde). */
        private fun tubeAt(c: Canvas, p: Paint, tube: RectF, th: Float, l: Layer, acc: Int, ctx: Context, sample: Boolean = false) {
            val prog = if (sample) 0.55f else NowPlaying.currentProgress(ctx)
            if (l.form == "wave") { LayerForms.wave(c, RectF(tube.left, tube.centerY() - th * WAVE / 2, tube.right, tube.centerY() + th * WAVE / 2), prog, if (l.color == "ice") 0xFFB9D4EC.toInt() else acc,
                NowPlaying.currentTrack(ctx)?.first.orEmpty()); return }
            p.color = Color.argb(40, 255, 255, 255); c.drawRoundRect(tube, th, th, p)
            if (prog > 0f) {
                val fc = if (l.color == "ice") 0xFFB9D4EC.toInt() else acc
                p.color = Color.WHITE
                p.shader = LinearGradient(0f, tube.top, 0f, tube.bottom, intArrayOf(ColorUtils.blendARGB(fc, Color.WHITE, 0.55f), fc,
                    ColorUtils.blendARGB(fc, Color.BLACK, 0.35f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(tube.left, tube.top, tube.left + maxOf(th, tube.width() * prog), tube.bottom), th, th, p); p.shader = null
            }
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, th * 0.1f); p.color = Color.argb(150, 255, 255, 255)
            c.drawRoundRect(tube, th, th, p); p.style = Paint.Style.FILL
        }

        /** [clocks], [hands] y [apps]: si se dan, eso no se dibuja; se anota su lugar para las vistas del sistema (hora, agujas e íconos que se tocan). */
        fun draw(ctx: Context, sz: Kit.Size, doc: List<Layer>, track: Pair<String, String>?, playing: Boolean,
                 clocks: MutableList<ClockSpot>? = null, hands: MutableList<Pair<RectF, Boolean>>? = null, apps: MutableList<AppSpot>? = null,
                 mine: List<Pair<Int, String>> = myApps(ctx), sample: Boolean = false): Bitmap {
            val glass = doc.firstOrNull { it.kind == "glass" && it.visible }
            val lv = LiquidGlass.LEVELS[(glass?.level ?: 1).coerceIn(0, 2)]
            val (out, c, rect) = if (glass != null) LiquidGlass.card(ctx, sz.w, sz.h, sz.w.toFloat() / sz.wDp, minInk = 0xA6, lvl = lv)
                else Bitmap.createBitmap(sz.w, sz.h, Bitmap.Config.ARGB_8888).let { b -> Triple(b, Canvas(b), RectF(0f, 0f, sz.w.toFloat(), sz.h.toFloat())) }
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val imgL = doc.firstOrNull { it.kind == "image" && it.visible }
            val photo = imgL?.let { LayerImages.load(ctx, it.text) }
            // Imagen propia de fondo: recortada a la tarjeta, oscurecida para que se lean los textos
            if (photo != null && imgL.shape == "back") {
                val rr = if (glass != null) LiquidGlass.radius(rect.width(), rect.height(), sz.w.toFloat() / sz.wDp) else 0f
                val clip = Path().apply { addRoundRect(rect, rr, rr, Path.Direction.CW) }
                c.save(); c.clipPath(clip)
                val kk = maxOf(rect.width() / photo.width, rect.height() / photo.height); val dw = photo.width * kk; val dh = photo.height * kk
                c.drawBitmap(photo, null, RectF(rect.centerX() - dw / 2, rect.centerY() - dh / 2, rect.centerX() + dw / 2, rect.centerY() + dh / 2),
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { alpha = if (glass != null) 225 else 255 })
                p.color = Color.argb(listOf(60, 110, 160)[imgL.level.coerceIn(0, 2)], 4, 6, 18); c.drawRect(rect, p)
                c.restore()
                if (glass != null) { p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, rect.height() * 0.012f)
                    p.color = Color.argb(minOf(255, lv.rim), 255, 255, 255); c.drawPath(clip, p); p.style = Paint.Style.FILL }
            }
            // Escala: los tamaños de las capas están pensados para un widget de 4×2 (alto de referencia 140,
            // así el título de 17 queda como el del Reproductor de cristal)
            // …y también el ancho: en un widget alto y angosto la letra no crece sin límite
            val compact = rect.width() < rect.height() * 1.7f
            val k = minOf(rect.height() / 140f, rect.width() / (if (compact) 170f else 290f))
            val pad = if (compact) minOf(rect.width(), rect.height()) * 0.08f else rect.height() * 0.1f
            // En lugar de la carátula: la foto propia ocupa su sitio siempre
            val art = if (photo != null && imgL.shape == "cover") photo
                else if (track != null) NowPlaying.currentArt(ctx)?.takeIf { !it.isRecycled } else null
            val acc = art?.let { Player.coverAccent(it, false) } ?: 0xFFB9D4EC.toInt()
            val buttons = doc.firstOrNull { it.kind == "buttons" && it.visible }
            val third = rect.width() / 3f
            val ph = if (compact) minOf(rect.height() * 0.19f, third * 0.78f) else minOf(rect.height() * 0.27f, third * 0.7f)
            val buttonsTop = if (buttons != null) (if (compact) rect.bottom - pad - ph else rect.top + rect.height() * 0.77f - ph / 2) else rect.bottom - pad

            // Formas de color: detrás de todo lo demás, recortadas a la tarjeta
            val short = minOf(rect.width(), rect.height())
            fun square(l: Layer, d: Float, inside: Boolean): RectF {
                var cx = rect.left + l.x * rect.width(); var cy = rect.top + l.y * rect.height()
                if (inside) { val m = d / 2 + short * 0.03f
                    if (rect.width() > m * 2) cx = cx.coerceIn(rect.left + m, rect.right - m); if (rect.height() > m * 2) cy = cy.coerceIn(rect.top + m, rect.bottom - m) }
                return RectF(cx - d / 2, cy - d / 2, cx + d / 2, cy + d / 2)
            }
            /** El cuadro de un dibujo que no es cuadrado: entero dentro del widget. */
            fun box(l: Layer): RectF {
                val (fw, fh) = LayerForms.shape(l); val d = short * l.size / 100f; val m = short * 0.04f
                val s = minOf(1f, (rect.width() - 2 * m) / (d * fw), (rect.height() - 2 * m) / (d * fh)); val w = d * fw * s; val h = d * fh * s
                val cx = (rect.left + l.x * rect.width()).coerceIn(rect.left + m + w / 2, maxOf(rect.left + m + w / 2, rect.right - m - w / 2)); val cy = (rect.top + l.y * rect.height()).coerceIn(rect.top + m + h / 2, maxOf(rect.top + m + h / 2, rect.bottom - m - h / 2))
                return RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
            }
            doc.filter { it.kind == "shape" && it.visible && it.free }.takeIf { it.isNotEmpty() }?.let { shapes ->
                val rr = if (glass != null) LiquidGlass.radius(rect.width(), rect.height(), sz.w.toFloat() / sz.wDp) else 0f
                c.save(); c.clipPath(Path().apply { addRoundRect(rect, rr, rr, Path.Direction.CW) })
                shapes.forEach { shape(c, it, square(it, short * it.size / 100f, inside = false), acc) }
                c.restore()
            }

            // Anillo de la canción: rodea la carátula, así que no ocupa lugar en la columna
            val songRing = doc.firstOrNull { it.kind == "progress" && it.visible && it.form == "ring" }?.takeIf { doc.any { d -> d.kind == "cover" && d.visible } }
            // Carátula
            val coverL = doc.firstOrNull { it.kind == "cover" && it.visible }
            var cover: RectF? = null
            if (coverL != null) {
                val cs = if (compact) minOf(rect.height() * 0.36f, rect.width() - pad * 2) else rect.height() * 0.46f
                val r = if (coverL.free) {
                    // Libre: centrada en su punto, sin salirse de la tarjeta
                    val cx = (rect.left + coverL.x * rect.width()).coerceIn(rect.left + cs / 2, rect.right - cs / 2)
                    val cy = (rect.top + coverL.y * rect.height()).coerceIn(rect.top + cs / 2, rect.bottom - cs / 2)
                    RectF(cx - cs / 2, cy - cs / 2, cx + cs / 2, cy + cs / 2)
                } else {
                    val cl = if (compact) rect.centerX() - cs / 2 else rect.left + pad
                    RectF(cl, rect.top + pad, cl + cs, rect.top + pad + cs).also { cover = it }
                }
                val cr = if (coverL.shape == "circle") cs / 2 else cs * 0.28f
                val path = Path().apply { addRoundRect(r, cr, cr, Path.Direction.CW) }
                c.save(); c.clipPath(path)
                if (art != null) {
                    val kk = maxOf(cs / art.width, cs / art.height); val dw = art.width * kk; val dh = art.height * kk
                    c.drawBitmap(art, null, RectF(r.centerX() - dw / 2, r.centerY() - dh / 2, r.centerX() + dw / 2, r.centerY() + dh / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                } else {
                    p.shader = RadialGradient(r.left + cs * 0.7f, r.top + cs * 0.3f, cs, intArrayOf(0xFFFFB86B.toInt(), 0xFFE0455F.toInt(), 0xFF4A1F6B.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                    c.drawRect(r, p); p.shader = null
                }
                p.shader = LinearGradient(0f, r.top, 0f, r.top + cs * 0.5f, Color.argb(95, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawOval(RectF(r.left - cs * 0.15f, r.top - cs * 0.35f, r.right + cs * 0.1f, r.top + cs * 0.42f), p); p.shader = null
                c.restore()
                p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, cs * 0.02f); p.color = Color.argb(minOf(255, lv.rim), 255, 255, 255)
                c.drawPath(path, p); p.style = Paint.Style.FILL
                if (songRing != null) LayerForms.around(c, r, cr, if (sample) 0.55f else NowPlaying.currentProgress(ctx), if (songRing.color == "ice") 0xFFB9D4EC.toInt() else acc)
            }

            // Columna de textos y barra, en el orden de la lista
            val tx = if (compact || cover == null) (if (compact) rect.centerX() else rect.left + pad) else cover.right + pad * 0.9f
            val tw = if (compact) rect.width() - pad * 2 else rect.right - pad - (if (cover == null) rect.left + pad else tx)
            var y = if (compact && cover != null) cover.bottom + pad * 0.6f else rect.top + pad
            val limit = buttonsTop - pad * 0.3f
            // Sin carátula, el bloque de textos va centrado en el alto libre (no pegado arriba)
            if (cover == null) {
                val need = doc.filter { it.visible }.sumOf { l -> when (l.kind) {
                    "text" -> if (l.free) 0.0 else (l.size * k * 1.24f).toDouble()
                    "progress" -> if (l.free || l === songRing) 0.0 else (rect.height() * 0.054f * (if (l.form == "wave") WAVE + 1f else 2.2f)).toDouble()
                    else -> 0.0 } }.toFloat()
                if (need < limit - y) y += (limit - y - need) / 2f
            }
            for (l in doc) {
                if (!l.visible || l.free || l === songRing) continue
                when (l.kind) {
                    "text" -> {
                        // Una letra muy grande se achica hasta caber; las de siempre, si no caben, no se muestran
                        val fs = (l.size * k).let { f -> if (l.size > 40 && y + f * 1.24f > limit) ((limit - y) / 1.24f).coerceAtLeast(12 * k) else f }
                        if (y + fs > limit + fs * 0.2f) continue   // no cabe: no se monta sobre los botones
                        val col = Layers.color(l.color, acc)
                        val dots = l.form == "dots" && l.data == "time"; val tp = font(ctx, l.bold, fs, col, dots)
                        // Alineación: «auto» centra en los tamaños altos y alinea a la izquierda en los anchos
                        val colLeft = if (compact) rect.left + pad else tx
                        val (al, ax) = when (if (l.align == "auto") (if (compact) "center" else "left") else l.align) {
                            "center" -> Paint.Align.CENTER to colLeft + tw / 2
                            "right" -> Paint.Align.RIGHT to colLeft + tw
                            else -> Paint.Align.LEFT to colLeft
                        }
                        tp.textAlign = al
                        val clock = clocks != null && l.data == "time"
                        val s = if (clock) WIDEST else Layers.value(ctx, l, track)
                        Kit.fit(tp, s, fs, tw, minOf(fs * 0.75f, 26 * k))
                        y += tp.textSize * 1.12f
                        if (clock) clocks!! += ClockSpot(ax, y - tp.textSize * 0.2f, tp.textSize, tp.fontMetrics.ascent, al, col, l.bold, dots)
                        else c.drawText(Kit.ellipsize(tp, s, tw), ax, y - tp.textSize * 0.2f, tp)
                        y += tp.textSize * 0.12f
                    }
                    "progress" -> {
                        val th = rect.height() * 0.054f
                        if (y + th * 2 > limit + th) continue
                        if (l.form == "wave") y += th * (WAVE - 1f) / 2
                        y += th * 0.6f
                        val left = if (compact) rect.left + pad else tx
                        val tube = RectF(left, y, left + tw, y + th)
                        if (l.form != "wave") { p.color = Color.argb(40, 255, 255, 255); c.drawRoundRect(tube, th, th, p) }
                        tubeAt(c, p, tube, th, l, acc, ctx, sample)
                        y += th * 1.6f + if (l.form == "wave") th * (WAVE - 1f) / 2 else 0f
                    }
                }
            }

            // Capas en posición libre: encima de la columna, en el orden de la lista
            for (l in doc) {
                if (!l.visible || !l.free) continue
                val px = rect.left + l.x * rect.width(); val py = rect.top + l.y * rect.height()
                when (l.kind) {
                    "text" -> {
                        val col = Layers.color(l.color, acc)
                        val fs = l.size * k
                        val dots = l.form == "dots" && l.data == "time"; val tp = font(ctx, l.bold, fs, col, dots)
                        val al = when (l.align) { "left" -> Paint.Align.LEFT; "right" -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
                        tp.textAlign = al
                        // Ancho disponible desde el punto hasta el borde (según la alineación)
                        val room = when (al) { Paint.Align.LEFT -> rect.right - pad * 0.5f - px; Paint.Align.RIGHT -> px - rect.left - pad * 0.5f
                            else -> 2f * minOf(px - rect.left, rect.right - px) - pad }.coerceAtLeast(minOf(fs * 2, rect.width() - pad))
                        val clock = clocks != null && l.data == "time"
                        val s = if (clock) WIDEST else Layers.value(ctx, l, track)
                        Kit.fit(tp, s, fs, room, minOf(fs * 0.75f, 26 * k))
                        if (clock) clocks!! += ClockSpot(px, py + tp.textSize * 0.35f, tp.textSize, tp.fontMetrics.ascent, al, col, l.bold, dots)
                        else c.drawText(Kit.ellipsize(tp, s, room), px, py + tp.textSize * 0.35f, tp)
                    }
                    "progress" -> if (l !== songRing) {
                        val th = rect.height() * 0.054f; val w = rect.width() * 0.6f
                        val cx = px.coerceIn(rect.left + pad + w / 2, rect.right - pad - w / 2)
                        tubeAt(c, p, RectF(cx - w / 2, py - th / 2, cx + w / 2, py + th / 2), th, l, acc, ctx, sample)
                    }
                    "analog" -> box(l).let { r -> dial(ctx, c, r, Layers.color(l.color, acc), hands == null, l.form); hands?.add(r to (l.form == "thin")) }
                    "ring" -> if (l.form.isBlank()) ring(ctx, c, box(l), l, acc) else LayerForms.battery(ctx, c, l, box(l), acc)
                    "sky" -> LayerForms.sky(ctx, c, l, box(l), acc, lv)
                    "cal" -> LayerForms.calendar(ctx, c, l, box(l), acc)
                    "apps" -> {
                        val n = mine.size.coerceAtLeast(1)
                        // Que se puedan tocar: nunca tan chicos que se confundan, ni más anchos que el widget
                        val s = minOf(l.size * k, (rect.width() - pad) / (n * 1.35f)); val step = s * 1.35f
                        val x0 = px.coerceIn(rect.left + step * n / 2, rect.right - step * n / 2) - step * n / 2
                        val cy = py.coerceIn(rect.top + step / 2, rect.bottom - step / 2)
                        if (mine.isEmpty()) font(ctx, false, 13 * k, Color.WHITE).let { tp -> tp.textAlign = Paint.Align.CENTER
                            c.drawText(Kit.ellipsize(tp, I18n.tr(ctx, "Elige tus apps en Glassbloom"), rect.width() - pad * 2), px, cy, tp) }
                        mine.forEachIndexed { i, (slot, pkg) ->
                            val r = RectF(x0 + step * i, cy - step / 2, x0 + step * (i + 1), cy + step / 2)
                            if (apps != null) apps += AppSpot(slot, pkg, r)
                            else Graphics.appIcon(ctx, pkg, mono = Color.WHITE)?.let { b -> val g = (step - s) / 2
                                c.drawBitmap(b, null, RectF(r.left + g, r.top + g, r.right - g, r.bottom - g), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
                        }
                    }
                }
            }

            // Botones: uno en el centro de cada tercio (las zonas táctiles son esos tercios)
            if (buttons != null) {
                val cyB = buttonsTop + ph / 2
                for (i in 0..2) {
                    val bx = rect.left + rect.width() * (i + 0.5f) / 3f
                    val pw = minOf(if (i == 1) ph * 1.6f else ph * 1.2f, third * (if (i == 1) 0.9f else 0.82f))
                    if (buttons.style == "pills") LiquidGlass.body(c, RectF(bx - pw / 2, cyB - ph / 2, bx + pw / 2, cyB + ph / 2), ph / 2, LiquidGlass.ink(ctx), lv)
                    p.color = Color.WHITE
                    val s = ph * (if (buttons.style == "pills") 0.22f else 0.3f)
                    when (i) {
                        0 -> { c.drawPath(Path().apply { moveTo(bx + s * 0.8f, cyB - s); lineTo(bx - s * 0.4f, cyB); lineTo(bx + s * 0.8f, cyB + s); close() }, p)
                            c.drawRect(bx - s * 0.85f, cyB - s, bx - s * 0.55f, cyB + s, p) }
                        1 -> if (playing) { c.drawRoundRect(RectF(bx - s * 0.8f, cyB - s, bx - s * 0.3f, cyB + s), s * 0.15f, s * 0.15f, p)
                            c.drawRoundRect(RectF(bx + s * 0.3f, cyB - s, bx + s * 0.8f, cyB + s), s * 0.15f, s * 0.15f, p) }
                            else c.drawPath(Path().apply { moveTo(bx - s * 0.6f, cyB - s * 1.05f); lineTo(bx + s * 1.0f, cyB); lineTo(bx - s * 0.6f, cyB + s * 1.05f); close() }, p)
                        else -> { c.drawPath(Path().apply { moveTo(bx - s * 0.8f, cyB - s); lineTo(bx + s * 0.4f, cyB); lineTo(bx - s * 0.8f, cyB + s); close() }, p)
                            c.drawRect(bx + s * 0.55f, cyB - s, bx + s * 0.85f, cyB + s, p) }
                    }
                }
            }

            // Gota
            doc.firstOrNull { it.kind == "drop" && it.visible }?.let { d ->
                // Con tope: en un widget grande la gota no crece hasta parecer un ojo
                val rad = minOf(d.size * k / 2f, minOf(rect.width(), rect.height()) * 0.045f)
                if (d.free) LiquidGlass.drop(c, (rect.left + d.x * rect.width()).coerceIn(rect.left + rad, rect.right - rad),
                    (rect.top + d.y * rect.height()).coerceIn(rect.top + rad, rect.bottom - rad), rad)
                else {
                    // Por dentro de la curva de la esquina (24 dp), también en tarjetas bajas
                    val inset = maxOf(pad * 0.6f, 9f * sz.w / sz.wDp)
                    LiquidGlass.drop(c, rect.right - inset - rad, rect.top + inset + rad, rad)
                }
            }
            return out
        }
    }
}
