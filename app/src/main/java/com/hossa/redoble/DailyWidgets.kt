package com.hossa.redoble

import android.app.PendingIntent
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
import android.graphics.SweepGradient
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.hossa.redoble.designsystem.R as DsR

internal fun pen(ctx: Context, size: Float, color: Int = Color.WHITE, bold: Boolean = true, align: Paint.Align = Paint.Align.LEFT, shadow: Boolean = true) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Kit.font(ctx, if (bold) DsR.font.inter_semibold else DsR.font.inter_medium); textSize = size; this.color = color; textAlign = align
    if (shadow) setShadowLayer(size * 0.18f, 0f, size * 0.05f, Color.argb(190, 0, 0, 20))
}
internal fun Canvas.line(p: Paint, text: String, x: Float, y: Float, size: Float, maxW: Float, min: Float = size * 0.7f) { Kit.fit(p, text, size, maxW, min); drawText(Kit.ellipsize(p, text, maxW), x, y, p) }

// ---------------------------------------------------------------------------- Hábitos

/** Un hábito: su racha, el mapa de los días y un botón para marcar hoy sin abrir la app. */
class HabitWidget : CanvasWidget() {
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { Picks.forget(ctx, "habit", it) } }
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) { super.onRestored(ctx, oldIds, newIds); Picks.restored(ctx, "habit", oldIds, newIds) }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 140); val list = Habits.all(ctx); val today = todayNum()
        val h = Picks.resolve(ctx, "habit", id, list.map { it.id }, Kit.ids(ctx, HabitWidget::class.java))?.let { n -> list.first { it.id == n } } ?: if (id < 0) Habits.sample(ctx) else null
        val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer)
        val spot = RectF(); v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, h, today, spot))
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 7000 + id % 500) { putExtra("ficha", "habit").putExtra("lookCopy", id) })
        if (h == null) v.setContentDescription(R.id.canvas_root, I18n.tr(ctx, "Crea tu primer hábito")) else {
            val on = today in h.days
            v.setContentDescription(R.id.canvas_root, h.name + ", " + I18n.tr(ctx, "Racha: {}").replace("{}", h.streak(today).toString()))
            v.tapAt(ctx, sz, spot, PendingIntent.getBroadcast(ctx, 7600 + h.id, RockWidget.internal(ctx, Habits.ACTION).putExtra("habit", h.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                I18n.tr(ctx, if (on) "Hecho hoy. Toca para quitarlo" else "Marcar hoy") + ": " + h.name)
        }
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, HabitWidget::class.java)

        /** [spot]: queda con el lugar del botón. */
        fun draw(ctx: Context, sz: Kit.Size, h: Habit?, today: Long, spot: RectF = RectF()): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA0)
            val pad = minOf(rect.width(), rect.height()) * 0.095f; val w = rect.width(); val hh = rect.height(); val L = rect.left + pad; val R = rect.right - pad; val T = rect.top + pad; val B = rect.bottom - pad
            if (h == null) {
                val fs = minOf(hh * 0.15f, w * 0.085f); val t = pen(ctx, fs, align = Paint.Align.CENTER)
                c.line(t, I18n.tr(ctx, "Crea tu primer hábito"), rect.centerX(), rect.centerY(), fs, R - L)
                c.line(pen(ctx, fs * 0.72f, Color.argb(220, 255, 255, 255), false, Paint.Align.CENTER), I18n.tr(ctx, "Toca para empezar"), rect.centerX(), rect.centerY() + fs * 1.3f, fs * 0.72f, R - L); return out
            }
            val col = Layers.color(h.color, 0); val on = today in h.days; val streak = h.streak(today); val wide = w > hh * 1.5f
            // A lo ancho: datos a la izquierda y mapa a la derecha. Cuadrado o alto: uno debajo del otro
            val infoR = if (wide) L + (R - L) * 0.36f else R
            val fs = if (wide) minOf(hh * 0.13f, 19 * dp) else minOf(w * 0.095f, 21 * dp, hh * 0.115f)
            c.line(pen(ctx, fs), h.name, L, T + fs * 0.85f, fs, infoR - L)
            val num = if (wide) hh * 0.27f else minOf(hh * 0.2f, w * 0.24f, 46 * dp); val np = pen(ctx, num, ColorUtils.blendARGB(col, Color.WHITE, 0.25f))
            val ny = T + fs * 1.15f + num * 0.86f; c.drawText("$streak", L, ny, np)
            val nx = L + np.measureText("$streak") + num * 0.2f; val sp = pen(ctx, fs * 0.72f, Color.argb(225, 255, 255, 255), false)
            val words = I18n.tr(ctx, if (streak == 1) "día seguido" else "días seguidos").split(" ", limit = 2)
            c.line(sp, words[0], nx, ny - num * 0.36f, fs * 0.72f, infoR - nx); if (words.size > 1) c.line(sp, words[1], nx, ny, fs * 0.72f, infoR - nx)
            // Botón
            val bh = if (wide) minOf(hh * 0.25f, 40 * dp) else minOf(hh * 0.2f, 40 * dp); val b = RectF(L, B - bh, infoR, B); spot.set(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (on) { p.color = ColorUtils.setAlphaComponent(col, 60); c.drawRoundRect(b, bh / 2, bh / 2, p); p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, 1.2f * dp); p.color = col
                c.drawRoundRect(RectF(b).apply { inset(p.strokeWidth / 2, p.strokeWidth / 2) }, bh / 2, bh / 2, p); p.style = Paint.Style.FILL }
            else { p.shader = LinearGradient(0f, b.top, 0f, b.bottom, ColorUtils.blendARGB(col, Color.WHITE, 0.3f), col, Shader.TileMode.CLAMP); c.drawRoundRect(b, bh / 2, bh / 2, p); p.shader = null }
            val label = I18n.tr(ctx, if (on) "Hecho" else "Marcar hoy"); val bt = pen(ctx, bh * 0.4f, if (on) Color.WHITE else 0xFF10141C.toInt(), align = Paint.Align.CENTER, shadow = on)
            val ck = if (on) bh * 0.5f else 0f; Kit.fit(bt, label, bh * 0.4f, b.width() - bh * 0.6f - ck, bh * 0.24f); val tw = bt.measureText(label); val cx = b.centerX() + ck / 2
            c.drawText(label, cx, b.centerY() + bt.textSize * 0.36f, bt)
            if (on) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = bh * 0.075f; p.color = col; val x = cx - tw / 2 - ck * 0.75f; val y = b.centerY(); val s = bh * 0.13f
                c.drawPath(Path().apply { moveTo(x - s, y); lineTo(x - s * 0.2f, y + s * 0.8f); lineTo(x + s * 1.2f, y - s * 0.8f) }, p); p.style = Paint.Style.FILL }
            // Mapa: una columna por semana (la de hoy, a la derecha) y una fila por día, de lunes a domingo
            val m = if (wide) RectF(infoR + pad * 1.3f, T, R, B) else RectF(L, ny + pad * 0.8f, R, b.top - pad * 0.8f)
            fun cell(r: RectF, d: Long) {
                val rad = r.width() * 0.27f; val done = d in h.days
                if (done) { var k = 1; while (k < 5 && d - k in h.days) k++; p.color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(col, Color.BLACK, 0.28f - k * 0.056f), 150 + k * 21) } else p.color = Color.argb(34, 255, 255, 255)
                c.drawRoundRect(r, rad, rad, p)
                if (d == today) { p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, r.width() * 0.1f); p.color = Color.WHITE; c.drawRoundRect(r, rad, rad, p); p.style = Paint.Style.FILL }
            }
            val row = (today + 3).mod(7L).toInt()   // 0 = lunes
            if (m.height() > 46 * dp) {
                val mh = if (m.height() > 74 * dp) minOf(m.height() * 0.13f, 12 * dp) else 0f; val step = minOf((m.height() - mh) / 7f, 24 * dp); val s = step * 0.82f
                val cols = ((m.width() + step - s) / step).toInt().coerceIn(1, 53); val stepX = if (cols > 1) minOf((m.width() - s) / (cols - 1), step * 1.25f) else step
                val x1 = if (wide) m.right - s else m.centerX() + ((cols - 1) * stepX + s) / 2 - s; val y0 = m.top + mh + ((m.height() - mh) - (step * 6 + s)) / 2
                var lastM = -1; val mp = pen(ctx, mh * 0.82f, Color.argb(190, 255, 255, 255), false, shadow = false); var free = -1f
                for (i in cols - 1 downTo 0) {
                    val x = x1 - i * stepX; val monday = today - row - i * 7L; val mon = java.time.LocalDate.ofEpochDay(monday + 6).monthValue
                    if (mh > 0 && mon != lastM) { val t = java.time.LocalDate.ofEpochDay(monday + 6).format(java.time.format.DateTimeFormatter.ofPattern("MMM", I18n.locale(ctx))).replace(".", "")
                        if (x > free && x + mp.measureText(t) <= m.right + 1) { c.drawText(t, x, y0 - mh * 0.35f, mp); free = x + mp.measureText(t) + mh * 0.4f }; lastM = mon }
                    for (j in 0..6) { val d = monday + j; if (d > today) continue; cell(RectF(x, y0 + j * step, x + s, y0 + j * step + s), d) }
                }
            } else if (m.height() > 10 * dp) {   // poco alto: solo los últimos días, en una fila
                val s0 = minOf(m.height(), 20 * dp); val n = ((m.width() + s0 * 0.25f) / (s0 * 1.25f)).toInt().coerceIn(3, 14); val step = m.width() / n; val s = minOf(s0, step * 0.84f)
                for (i in 0 until n) { val x = m.left + step * (n - 1 - i) + (step - s) / 2; cell(RectF(x, m.centerY() - s / 2, x + s, m.centerY() + s / 2), today - i) }
            }
            return out
        }
    }
}

// ---------------------------------------------------------------------------- Cuenta regresiva

/** Los días que faltan para una fecha, sobre una foto propia o un cristal de color. */
class CountWidget : CanvasWidget() {
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { Picks.forget(ctx, "count", it) } }
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) { super.onRestored(ctx, oldIds, newIds); Picks.restored(ctx, "count", oldIds, newIds) }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 140); val list = Counts.sorted(ctx); val today = todayNum()
        val k = Picks.resolve(ctx, "count", id, list.map { it.id }, Kit.ids(ctx, CountWidget::class.java))?.let { n -> list.first { it.id == n } } ?: if (id < 0) Counts.sample(ctx) else null
        val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer); v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, k, today))
        v.setContentDescription(R.id.canvas_root, k?.let { x -> Counts.words(ctx, x, today).let { (n, w) -> "${x.name}, $n $w, ${Counts.date(ctx, x, today)}" } } ?: I18n.tr(ctx, "Elige una fecha"))
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 8200 + id % 500) { putExtra("ficha", "count").putExtra("lookCopy", id) })
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, CountWidget::class.java)

        fun draw(ctx: Context, sz: Kit.Size, k: Count?, today: Long): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0x8C)
            val w = rect.width(); val h = rect.height(); val pad = minOf(w, h) * 0.12f; val L = rect.left + pad; val room = w - pad * 2; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (k == null) {
                val fs = minOf(h * 0.16f, w * 0.09f); c.line(pen(ctx, fs, align = Paint.Align.CENTER), I18n.tr(ctx, "Elige una fecha"), rect.centerX(), rect.centerY(), fs, room)
                c.line(pen(ctx, fs * 0.72f, Color.argb(220, 255, 255, 255), false, Paint.Align.CENTER), I18n.tr(ctx, "Toca para empezar"), rect.centerX(), rect.centerY() + fs * 1.3f, fs * 0.72f, room); return out
            }
            val rr = LiquidGlass.radius(w, h, dp); val clip = Path().apply { addRoundRect(rect, rr, rr, Path.Direction.CW) }; val col = Layers.color(k.color, 0); val photo = LayerImages.load(ctx, k.photo)
            c.save(); c.clipPath(clip)
            if (photo != null) {
                val s = maxOf(w / photo.width, h / photo.height); val dw = photo.width * s; val dh = photo.height * s
                c.drawBitmap(photo, null, RectF(rect.centerX() - dw / 2, rect.centerY() - dh / 2, rect.centerX() + dw / 2, rect.centerY() + dh / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                // Sombra donde va el texto: la foto se ve y las letras se leen sobre cualquier imagen
                p.shader = LinearGradient(rect.left, 0f, rect.right, 0f, Color.argb(165, 4, 6, 16), Color.argb(40, 4, 6, 16), Shader.TileMode.CLAMP); c.drawRect(rect, p)
                p.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, Color.argb(60, 4, 6, 16), Color.argb(150, 4, 6, 16), Shader.TileMode.CLAMP); c.drawRect(rect, p)
            } else {
                p.shader = RadialGradient(rect.right - w * 0.08f, rect.top + h * 0.12f, maxOf(w, h) * 0.75f, intArrayOf(ColorUtils.setAlphaComponent(col, 205), ColorUtils.setAlphaComponent(col, 70), Color.TRANSPARENT), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP); c.drawRect(rect, p)
            }
            p.shader = null; c.restore()
            if (photo != null) { p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, 1.1f * dp); p.color = Color.argb(150, 255, 255, 255); c.drawPath(clip, p); p.style = Paint.Style.FILL }
            val (n, word) = Counts.words(ctx, k, today); val fs = minOf(h * 0.135f, w * 0.115f, 24 * dp); val ds = fs * 0.72f
            c.line(pen(ctx, fs), k.name, L, rect.top + pad + fs * 0.8f, fs, room)
            c.line(pen(ctx, ds, Color.argb(225, 255, 255, 255), false), Counts.date(ctx, k, today), L, rect.bottom - pad, ds, room)
            // El número, lo más grande que quepa entre el nombre y la fecha
            val top = rect.top + pad + fs * 1.15f; val bot = rect.bottom - pad - ds * 1.35f; val big = minOf((bot - top) * (if (word.isBlank()) 0.85f else 1.12f), w * 0.44f)
            val wp = pen(ctx, minOf(big * 0.3f, fs * 1.25f), Color.WHITE, false); val lines = if (word.isBlank()) emptyList() else Kit.wrap(wp, word, maxOf(minOf(room * 0.4f, wp.measureText(word) * 0.9f), word.split(" ").maxOf { wp.measureText(it) } + 1f), 2)
            val ww = lines.maxOfOrNull { wp.measureText(it) } ?: 0f; val np = pen(ctx, big, if (photo != null) Color.WHITE else ColorUtils.blendARGB(col, Color.WHITE, 0.72f))
            Kit.fit(np, n, big, room - ww - if (ww > 0) big * 0.14f else 0f, big * 0.35f); val y = (top + bot) / 2 + np.textSize * 0.36f
            c.drawText(n, L, y, np); val x = L + np.measureText(n) + np.textSize * 0.12f
            lines.forEachIndexed { i, t -> c.drawText(t, x, y - (lines.size - 1 - i) * wp.textSize * 1.12f, wp) }
            return out
        }
    }
}

// ---------------------------------------------------------------------------- Vinilo

/** La canción en un tocadiscos: la carátula es la etiqueta del disco y el brazo avanza con ella. */
class VinylWidget : CanvasWidget() {
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { sent.remove(it) } }
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) { ids.forEach { sent.remove(it) }; super.onUpdate(ctx, mgr, ids) }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 140); val track = NowPlaying.currentTrack(ctx); val playing = NowPlaying.currentPlaying(ctx)
        val art = if (track != null) NowPlaying.currentArt(ctx) else null; val prog = NowPlaying.currentProgress(ctx)
        val px = if (track != null && playing && id >= 0 && !Kit.capturing() && spins(ctx)) labelPx(ctx, sz) else 0
        // Solo avanzó la canción: se cambian el dibujo y el brazo, y el disco sigue girando sin saltos
        val sig = listOf(track, playing, sz.w, sz.h, art?.generationId, px, Player.enabled(ctx), I18n.lang(ctx)).joinToString("|")
        if (px > 0 && sent[id] == sig) { mgr.partiallyUpdateAppWidget(id, RemoteViews(ctx.packageName, R.layout.widget_vinyl).also { pictures(ctx, it, sz, track, true, prog, art, true) }); return }
        Kit.push(mgr, id, views(ctx, sz, track, playing, prog, art, px)); if (!Kit.capturing()) sent[id] = sig
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, VinylWidget::class.java)
        /** Lo último que se mandó completo a cada copia. */
        private val sent = java.util.concurrent.ConcurrentHashMap<Int, String>()

        /** Cuadros de una vuelta: a 60 ms cada uno, unas 28 vueltas por minuto. */
        const val FRAMES = 36
        fun spinOn(ctx: Context) = Prefs.p(ctx).getBoolean("vinylSpin", true)
        fun setSpin(ctx: Context, on: Boolean) = Prefs.p(ctx).edit().putBoolean("vinylSpin", on).commit()
        /** ¿Gira? Igual que el fondo animado, se queda quieto si el teléfono ahorra batería o pidió «Quitar animaciones». */
        fun spins(ctx: Context) = spinOn(ctx) && Prefs.batteryMode(ctx) != "ahorro" && Ui.motionOn(ctx) && ctx.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode != true
        /** Lado de cada cuadro, dentro de lo que Android deja a un widget (6 bytes por píxel de pantalla); 0 = no cabe. */
        fun labelPx(ctx: Context, sz: Kit.Size): Int {
            val m = ctx.resources.displayMetrics; val left = m.widthPixels.toLong() * m.heightPixels * 6 - sz.w.toLong() * sz.h * 8; val r = label(sz)
            return minOf(r.width().toInt(), 200, Math.sqrt(left * 0.7 / (4 * FRAMES)).takeIf { !it.isNaN() }?.toInt() ?: 0).let { if (it < 48) 0 else it }
        }

        fun views(ctx: Context, sz: Kit.Size, track: Pair<String, String>?, playing: Boolean, prog: Float, art: Bitmap?, px: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_vinyl); v.removeAllViews(R.id.app_layer); v.removeAllViews(R.id.spin_box)
            val spots = pictures(ctx, v, sz, track, playing, prog, art, px > 0); v.setViewVisibility(R.id.spin_box, if (px > 0) android.view.View.VISIBLE else android.view.View.GONE)
            if (px > 0) {
                CustomWidget.boxIn(ctx, v, R.id.spin_box, sz, label(sz))
                val turn = RemoteViews(ctx.packageName, R.layout.vinyl_spin)
                for (i in 0 until FRAMES) turn.addView(R.id.spin, RemoteViews(ctx.packageName, R.layout.vinyl_frame).apply { setImageViewBitmap(R.id.frame_img, frame(px, art, 360f * i / FRAMES)) })
                v.addView(R.id.spin_box, turn)
            }
            v.setContentDescription(R.id.canvas_root, track?.let { "${it.first}, ${it.second}" } ?: Player.idleText(ctx).first)
            v.setOnClickPendingIntent(R.id.canvas_root, Kit.musicApp(ctx, 770))
            listOf(Player.ACTION_PREV to "Anterior", Player.ACTION_PLAY_PAUSE to if (playing) "Pausa" else "Reproducir", Player.ACTION_NEXT to "Siguiente").forEachIndexed { i, (act, name) -> v.tapAt(ctx, sz, spots[i], Kit.action(ctx, 771 + i, act), I18n.tr(ctx, name)) }
            return v
        }
        private fun pictures(ctx: Context, v: RemoteViews, sz: Kit.Size, track: Pair<String, String>?, playing: Boolean, prog: Float, art: Bitmap?, spin: Boolean): List<RectF> {
            val spots = ArrayList<RectF>(); v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, track, playing, prog, art, spots, spin))
            if (spin) v.setImageViewBitmap(R.id.arm_img, Bitmap.createBitmap(sz.w, sz.h, Bitmap.Config.ARGB_8888).also { b -> val (x, y, r) = place(sz); arm(Canvas(b), x, y, r, prog) })
            v.setViewVisibility(R.id.arm_img, if (spin) android.view.View.VISIBLE else android.view.View.GONE); return spots
        }

        /** Centro y radio del disco. */
        private fun place(sz: Kit.Size): Triple<Float, Float, Float> {
            val dp = sz.w.toFloat() / sz.wDp; val rect = LiquidGlass.cardRect(sz.w.toFloat(), sz.h.toFloat(), dp); val w = rect.width(); val h = rect.height(); val wide = w > h * 1.5f; val pad = minOf(w, h) * 0.08f
            val fs = if (wide) minOf(h * 0.145f, 21 * dp) else minOf(h * 0.075f, w * 0.1f, 24 * dp); val ph = if (wide) minOf(h * 0.27f, 46 * dp) else minOf(h * 0.17f, w * 0.22f, 58 * dp)
            val rad = if (wide) h / 2 - pad else minOf(w * 0.33f, h * 0.29f, (h - pad * 2.6f - fs * 3.9f - ph) / 2)
            return Triple(if (wide) rect.left + pad + rad else rect.centerX() - rad * 0.12f, if (wide) rect.centerY() else rect.top + pad + rad, rad)
        }
        private const val LABEL = 0.44f
        /** El cuadro de la etiqueta, la parte que gira. */
        fun label(sz: Kit.Size): RectF { val (x, y, r) = place(sz); val l = r * LABEL; return RectF(x - l, y - l, x + l, y + l) }
        private fun frame(px: Int, art: Bitmap?, deg: Float): Bitmap {
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888); val c = Canvas(b); val h = px / 2f; c.rotate(deg, h, h); sticker(c, h, h, h / LABEL, art?.takeIf { !it.isRecycled }); return b
        }

        fun draw(ctx: Context, sz: Kit.Size, track: Pair<String, String>?, playing: Boolean, prog: Float, art0: Bitmap?, spots: MutableList<RectF> = ArrayList(), spin: Boolean = false): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA6); val art = art0?.takeIf { !it.isRecycled }
            val w = rect.width(); val h = rect.height(); val wide = w > h * 1.5f; val pad = minOf(w, h) * 0.08f; val acc = art?.let { Player.coverAccent(it, false) } ?: 0xFFFF9A5A.toInt()
            val fs = if (wide) minOf(h * 0.145f, 21 * dp) else minOf(h * 0.075f, w * 0.1f, 24 * dp); val ph = if (wide) minOf(h * 0.27f, 46 * dp) else minOf(h * 0.17f, w * 0.22f, 58 * dp)
            // Cuadrado o alto: el disco deja sitio al texto, a la onda (si cabe) y a los botones
            val (cx, cy, rad) = place(sz)
            disc(c, cx, cy, rad, art, acc); if (!spin) arm(c, cx, cy, rad, if (track != null) prog else -1f)
            // Textos
            val tl = if (wide) cx + rad * 1.42f else rect.left + pad; val tr = rect.right - pad * 1.2f; val tw = tr - tl; val al = if (wide) Paint.Align.LEFT else Paint.Align.CENTER; val tx = if (wide) tl else rect.centerX()
            val t1 = track?.first ?: Player.idleText(ctx).first; val t2 = track?.second ?: Player.idleText(ctx).second
            val y1 = if (wide) rect.top + pad * 1.2f + fs * 0.85f else cy + rad + pad * 0.5f + fs; c.line(pen(ctx, fs, align = al), t1, tx, y1, fs, tw); c.line(pen(ctx, fs * 0.76f, Color.argb(228, 255, 255, 255), false, al), t2, tx, y1 + fs * 1.12f, fs * 0.76f, tw)
            // Botones, abajo
            val by = rect.bottom - pad - ph / 2; val gap = minOf(tw / 3f, ph * 1.7f); val bx = tl + tw / 2
            // La onda, entre los textos y los botones
            val wt = y1 + fs * 1.12f + fs * 0.45f; val wb = by - ph / 2 - fs * 0.3f; val wh = minOf(wb - wt, fs * 1.5f)
            if (wh > 7 * dp) LayerForms.wave(c, RectF(tl, (wt + wb - wh) / 2, tr, (wt + wb + wh) / 2), prog, ColorUtils.blendARGB(acc, Color.WHITE, 0.25f), t1)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            for (i in 0..2) {
                val x = bx + (i - 1) * gap; val r = if (i == 1) ph / 2 else ph * 0.4f; spots += RectF(x - minOf(r, gap / 2), by - r, x + minOf(r, gap / 2), by + r); val s = ph * 0.17f
                if (i == 1) { p.color = Color.WHITE; p.setShadowLayer(ph * 0.12f, 0f, ph * 0.04f, Color.argb(150, 0, 0, 20)); c.drawCircle(x, by, r, p); p.clearShadowLayer(); p.color = 0xFF10141C.toInt()
                    if (playing) { c.drawRoundRect(RectF(x - s * 0.8f, by - s, x - s * 0.25f, by + s), s * 0.15f, s * 0.15f, p); c.drawRoundRect(RectF(x + s * 0.25f, by - s, x + s * 0.8f, by + s), s * 0.15f, s * 0.15f, p) }
                    else c.drawPath(Path().apply { moveTo(x - s * 0.6f, by - s * 1.05f); lineTo(x + s * 1.05f, by); lineTo(x - s * 0.6f, by + s * 1.05f); close() }, p)
                } else { p.color = Color.WHITE; val d = if (i == 0) -1f else 1f
                    c.drawPath(Path().apply { moveTo(x - d * s * 0.8f, by - s); lineTo(x + d * s * 0.5f, by); lineTo(x - d * s * 0.8f, by + s); close() }, p); c.drawRect(minOf(x + d * s * 0.55f, x + d * s * 0.88f), by - s, maxOf(x + d * s * 0.55f, x + d * s * 0.88f), by + s, p) }
            }
            return out
        }

        /** El disco: negro con surcos, dos luces cruzadas y la carátula de etiqueta. */
        private fun disc(c: Canvas, cx: Float, cy: Float, r: Float, art: Bitmap?, acc: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); p.setShadowLayer(r * 0.12f, 0f, r * 0.05f, Color.argb(170, 0, 0, 10)); p.color = 0xFF0B0C10.toInt(); c.drawCircle(cx, cy, r, p); p.clearShadowLayer()
            p.shader = SweepGradient(cx, cy, intArrayOf(Color.argb(0, 255, 255, 255), Color.argb(74, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(56, 255, 255, 255), Color.argb(0, 255, 255, 255), Color.argb(0, 255, 255, 255)),
                floatArrayOf(0.02f, 0.12f, 0.22f, 0.52f, 0.62f, 0.72f, 1f)); c.drawCircle(cx, cy, r, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(0.8f, r * 0.006f); var q = r * 0.5f; var i = 0
            while (q < r * 0.96f) { p.color = if (i % 6 == 5) Color.argb(120, 0, 0, 0) else Color.argb(24, 255, 255, 255); c.drawCircle(cx, cy, q, p); q += r * 0.024f; i++ }
            p.strokeWidth = maxOf(1.2f, r * 0.016f); p.color = Color.argb(120, 255, 255, 255); c.drawCircle(cx, cy, r - p.strokeWidth / 2, p); p.style = Paint.Style.FILL
            sticker(c, cx, cy, r, art, acc)
        }
        /** La etiqueta: la carátula en círculo, con su borde y el agujero del centro. */
        private fun sticker(c: Canvas, cx: Float, cy: Float, r: Float, art: Bitmap?, acc: Int = 0xFFFF9A5A.toInt()) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val lr = r * LABEL; c.save(); c.clipPath(Path().apply { addCircle(cx, cy, lr, Path.Direction.CW) })
            if (art != null) { val k = maxOf(lr * 2 / art.width, lr * 2 / art.height); val dw = art.width * k; val dh = art.height * k; c.drawBitmap(art, null, RectF(cx - dw / 2, cy - dh / 2, cx + dw / 2, cy + dh / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
            else { p.shader = RadialGradient(cx + lr * 0.3f, cy - lr * 0.4f, lr * 1.8f, intArrayOf(ColorUtils.blendARGB(acc, Color.WHITE, 0.35f), 0xFFE0455F.toInt(), 0xFF4A1F6B.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, lr, p); p.shader = null }
            c.restore(); p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.2f, r * 0.014f); p.color = Color.argb(150, 255, 255, 255); c.drawCircle(cx, cy, lr - p.strokeWidth / 2, p); p.style = Paint.Style.FILL
            p.color = 0xFF0B0C10.toInt(); c.drawCircle(cx, cy, r * 0.05f, p); p.color = Color.argb(210, 230, 235, 245); c.drawCircle(cx, cy, r * 0.026f, p)
        }

        /** El brazo: apoyado afuera al empezar la canción y cerca de la etiqueta al terminar; sin música, fuera del disco. */
        private fun arm(c: Canvas, cx: Float, cy: Float, r: Float, prog: Float) {
            val px = cx + r * 1.12f; val py = cy - r * 0.72f; val reach = if (prog < 0) r * 1.08f else r * (0.92f - 0.38f * prog.coerceIn(0f, 1f)); val an = Math.toRadians(if (prog < 0) 22.0 else 38.0)
            val ex = cx + reach * Math.cos(an).toFloat(); val ey = cy + reach * Math.sin(an).toFloat(); val kx = px + r * 0.02f; val ky = cy + r * 0.18f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            val path = Path().apply { moveTo(px, py); lineTo(kx, ky); lineTo(ex, ey) }
            p.strokeWidth = r * 0.075f; p.color = Color.argb(120, 0, 0, 12); c.save(); c.translate(r * 0.02f, r * 0.035f); c.drawPath(path, p); c.restore()
            p.strokeWidth = r * 0.055f; p.color = 0xFFD9DEE8.toInt(); c.drawPath(path, p); p.strokeWidth = r * 0.018f; p.color = Color.WHITE; c.drawPath(path, p)
            p.style = Paint.Style.FILL; val d = Math.hypot((ex - kx).toDouble(), (ey - ky).toDouble()).toFloat().coerceAtLeast(1f); val ux = (ex - kx) / d; val uy = (ey - ky) / d
            p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.12f; p.strokeCap = Paint.Cap.BUTT; p.color = 0xFFEDF0F6.toInt(); c.drawLine(ex - ux * r * 0.12f, ey - uy * r * 0.12f, ex + ux * r * 0.08f, ey + uy * r * 0.08f, p); p.style = Paint.Style.FILL
            p.shader = RadialGradient(px - r * 0.05f, py - r * 0.06f, r * 0.2f, 0xFFF4F6FB.toInt(), 0xFF8C94A6.toInt(), Shader.TileMode.CLAMP); c.drawCircle(px, py, r * 0.13f, p); p.shader = null; p.color = 0xFF3B4150.toInt(); c.drawCircle(px, py, r * 0.05f, p)
        }
    }
}
