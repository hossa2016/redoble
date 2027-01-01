package com.hossa.redoble

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

// ---------------------------------------------------------------------------- Calendario del mes

/** El mes completo, con hoy resaltado, flechas para mirar otros meses y un punto en los días con eventos. */
class MonthWidget : CanvasWidget() {
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { MonthCal.forget(ctx, it) } }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 160); val today = todayNum(); val m = MonthCal.shown(ctx, id, today); val spots = ArrayList<RectF>()
        val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, m, today, MonthCal.busy(ctx, m), MonthCal.monday(ctx), Extras.nextEvent(ctx), spots, Holidays.days(ctx, m), Holidays.label(ctx, m, today)))
        val loc = I18n.locale(ctx); v.setContentDescription(R.id.canvas_root, LocalDate.ofEpochDay(today).format(DateTimeFormatter.ofPattern("EEEE d MMMM", loc)) + Extras.nextEvent(ctx).let { if (it.isBlank()) "" else ", $it" } + Holidays.label(ctx, m, today).let { if (it.isBlank()) "" else ", ${I18n.tr(ctx, "Festivo")}: $it" })
        val open = Intent(Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(android.net.Uri.parse("content://com.android.calendar/time"), Now.ms())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        v.setOnClickPendingIntent(R.id.canvas_root, if (open.resolveActivity(ctx.packageManager) != null) PendingIntent.getActivity(ctx, 790, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) else Kit.openApp(ctx, 790) { putExtra("ficha", "month") })
        listOf(-1 to "Mes anterior", 1 to "Mes siguiente").forEachIndexed { i, (by, name) ->
            v.tapAt(ctx, sz, spots[i], PendingIntent.getBroadcast(ctx, 100_000 + (id % 40_000) * 2 + i, RockWidget.internal(ctx, MonthCal.ACTION).putExtra("copy", id).putExtra("by", by), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT), I18n.tr(ctx, name)) }
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, MonthWidget::class.java)
        /** Rojo suave de los festivos. */
        private const val FREE = 0xFFFF9C92.toInt()

        fun draw(ctx: Context, sz: Kit.Size, m: YearMonth, today: Long, busy: Set<Int>, monday: Boolean, next: String, spots: MutableList<RectF> = ArrayList(),
                 free: Set<Int> = emptySet(), holiday: String = ""): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA6); val loc = I18n.locale(ctx); val acc = Themes.widget(ctx).let { if (it.light) 0xFFFF7A6B.toInt() else ColorUtils.blendARGB(it.accent(ctx), Color.WHITE, 0.12f) }
            val w = rect.width(); val h = rect.height(); val pad = minOf(w, h) * 0.075f; val wide = w > h * 1.5f; val date = LocalDate.ofEpochDay(today); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            var gl = rect.left + pad
            if (wide) {   // A la izquierda, hoy en grande
                val lw = w * 0.31f; val x = rect.left + pad * 1.6f; val room = lw - pad * 2f; val fs = minOf(h * 0.115f, 17 * dp)
                c.line(pen(ctx, fs, ColorUtils.blendARGB(acc, Color.WHITE, 0.35f)), date.format(DateTimeFormatter.ofPattern("EEEE", loc)).replaceFirstChar { it.uppercase(loc) }, x, rect.top + pad * 1.4f + fs * 0.85f, fs, room)
                val big = minOf(h * 0.42f, room * 0.78f); val np = pen(ctx, big); val ny = rect.top + pad * 1.4f + fs * 1.1f + big * 0.86f; c.drawText("${date.dayOfMonth}", x - big * 0.04f, ny, np)
                val s = fs * 0.78f; val sp = pen(ctx, s, Color.argb(225, 255, 255, 255), false); // Abajo: lo que sigue en la agenda y el próximo festivo, según quepa; sin nada de eso, el mes
                val fit = ((rect.bottom - pad * 1.2f - ny) / (s * 1.25f)).toInt().coerceIn(1, 4); val month = date.format(DateTimeFormatter.ofPattern("MMMM yyyy", loc)).replaceFirstChar { it.uppercase(loc) }
                // El festivo ocupa dos renglones: el día y su nombre completo
                val hol = if (holiday.isBlank() || fit < (if (next.isBlank()) 2 else 3)) emptyList() else holiday.split(" · ", limit = 2)
                val ev = if (next.isBlank() && hol.isNotEmpty()) emptyList() else Kit.wrap(sp, next.ifBlank { month }, room, minOf(2, fit - hol.size))
                val lines = ev.map { it to Color.argb(225, 255, 255, 255) } + hol.map { it to FREE }; val y0 = rect.bottom - pad * 1.5f - (lines.size - 1) * s * 1.2f
                lines.forEachIndexed { i, (t, ink) -> c.line(pen(ctx, s, ink, false), t, x, y0 + i * s * 1.2f, s, room) }
                gl = rect.left + lw + pad * 1.4f; p.color = Color.argb(46, 255, 255, 255); c.drawRect(gl - pad * 0.8f, rect.top + pad * 1.6f, gl - pad * 0.8f + maxOf(1f, 0.8f * dp), rect.bottom - pad * 1.6f, p)
            }
            val gr = rect.right - pad; val cw = (gr - gl) / 7f; val first = m.atDay(1); val lead = if (monday) first.dayOfWeek.value - 1 else first.dayOfWeek.value % 7; val weeks = (lead + m.lengthOfMonth() + 6) / 7
            // En la forma alta, el próximo festivo va debajo del mes
            val foot = if (!wide && holiday.isNotBlank() && h > 190 * dp) minOf(h * 0.085f, 22 * dp) else 0f
            if (foot > 0f) c.line(pen(ctx, foot * 0.62f, FREE, false, Paint.Align.CENTER), holiday, (gl + gr) / 2, rect.bottom - pad * 0.95f, foot * 0.62f, gr - gl)
            val top = rect.top + pad * 0.9f; val bot = rect.bottom - pad * 0.8f - foot; val head = minOf((bot - top) * 0.17f, 34 * dp); val rh = (bot - top - head) / (weeks + 0.85f)
            // Mes y flechas
            val hf = minOf(head * 0.62f, 18 * dp); val name = m.format(DateTimeFormatter.ofPattern("MMMM yyyy", loc)).replaceFirstChar { it.uppercase(loc) }; val hy = top + head * 0.5f
            c.line(pen(ctx, hf, align = Paint.Align.CENTER), name, (gl + gr) / 2, hy + hf * 0.36f, hf, (gr - gl) - cw * 2f)
            p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = maxOf(1.6f, hf * 0.13f); p.color = Color.argb(225, 255, 255, 255)
            for (d in listOf(-1f, 1f)) { val x = if (d < 0) gl + cw / 2 else gr - cw / 2; val s = hf * 0.27f; c.drawPath(Path().apply { moveTo(x - d * s * 0.5f, hy - s); lineTo(x + d * s * 0.5f, hy); lineTo(x - d * s * 0.5f, hy + s) }, p); spots += RectF(x - cw / 2, hy - head / 2, x + cw / 2, hy + head / 2) }
            p.style = Paint.Style.FILL
            val df = minOf(rh * 0.56f, cw * 0.46f, 17 * dp); val ip = pen(ctx, df * 0.82f, Color.argb(165, 255, 255, 255), false, Paint.Align.CENTER, shadow = false); val iy = top + head + rh * 0.42f
            for (i in 0..6) { val dow = if (monday) i + 1 else if (i == 0) 7 else i; c.drawText(java.time.DayOfWeek.of(dow).getDisplayName(java.time.format.TextStyle.NARROW, loc).uppercase(loc), gl + cw * (i + 0.5f), iy + ip.textSize * 0.36f, ip) }
            for (d in 1..m.lengthOfMonth()) {
                val k = lead + d - 1; val x = gl + cw * (k % 7 + 0.5f); val y = top + head + rh * (0.85f + k / 7 + 0.5f); val on = first.toEpochDay() + d - 1 == today; val gone = first.toEpochDay() + d - 1 < today; val r = minOf(rh, cw) * 0.47f
                if (on) { p.shader = LinearGradient(0f, y - r, 0f, y + r, ColorUtils.blendARGB(acc, Color.WHITE, 0.25f), acc, Shader.TileMode.CLAMP); c.drawCircle(x, y, r, p); p.shader = null }
                val dark = on && ColorUtils.calculateLuminance(acc) > 0.42; val tp = pen(ctx, df, if (dark) 0xFF10141C.toInt() else if (d in free && !on) (if (gone) ColorUtils.setAlphaComponent(FREE, 165) else FREE) else if (gone) Color.argb(140, 255, 255, 255) else Color.WHITE, on || !gone, Paint.Align.CENTER, shadow = !on)
                val dot = d in busy; val ty = if (dot && !on) y - rh * 0.06f else y; c.drawText("$d", x, ty + df * 0.36f, tp)
                if (dot) { p.color = if (on) (if (dark) 0xFF10141C.toInt() else Color.WHITE) else acc; c.drawCircle(x, y + minOf(rh * 0.37f, r * 0.76f), maxOf(1.2f * dp, rh * 0.055f), p) }
            }
            return out
        }
    }
}

// ---------------------------------------------------------------------------- Notas y tareas

/** Una nota o una lista: las tareas se marcan en el mismo widget. */
class NotesWidget : CanvasWidget() {
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { Picks.forget(ctx, "notes", it) } }
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) { super.onRestored(ctx, oldIds, newIds); Picks.restored(ctx, "notes", oldIds, newIds) }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 160); val list = Memos.all(ctx)
        val m = Picks.resolve(ctx, "notes", id, list.map { it.id }, Kit.ids(ctx, NotesWidget::class.java))?.let { n -> list.first { it.id == n } } ?: if (id < 0) Memos.sample(ctx) else null
        val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer); val spots = ArrayList<Pair<Task, RectF>>(); val plus = RectF()
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, m, spots, plus))
        v.setContentDescription(R.id.canvas_root, if (m == null) I18n.tr(ctx, "Crea tu primera nota") else if (m.list) m.title + ", " + I18n.tr(ctx, "Faltan {}").replace("{}", m.tasks.count { !it.done }.toString()) else m.title + ", " + m.text)
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 8800 + id % 500) { putExtra("ficha", "notes").putExtra("lookCopy", id).putExtra("note", m?.id ?: 0) })
        if (m != null) {
            for ((t, r) in spots) v.tapAt(ctx, sz, r, PendingIntent.getBroadcast(ctx, 200_000 + m.id * 1000 + t.id % 1000, RockWidget.internal(ctx, Memos.ACTION).putExtra("note", m.id).putExtra("task", t.id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                t.text + ", " + I18n.tr(ctx, if (t.done) "Hecho" else "Sin marcar"), 34f)
            if (m.list) v.tapAt(ctx, sz, plus, Kit.openApp(ctx, 9400 + id % 500) { putExtra("ficha", "notes").putExtra("lookCopy", id).putExtra("note", m.id).putExtra("addTask", true) }, I18n.tr(ctx, "Agregar tareas"))
        }
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, NotesWidget::class.java)

        fun draw(ctx: Context, sz: Kit.Size, m: Memo?, spots: MutableList<Pair<Task, RectF>> = ArrayList(), plus: RectF = RectF()): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0xA6); val w = rect.width(); val h = rect.height(); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (m == null) {
                val fs = minOf(h * 0.15f, w * 0.085f); c.line(pen(ctx, fs, align = Paint.Align.CENTER), I18n.tr(ctx, "Crea tu primera nota"), rect.centerX(), rect.centerY(), fs, w * 0.86f)
                c.line(pen(ctx, fs * 0.72f, Color.argb(220, 255, 255, 255), false, Paint.Align.CENTER), I18n.tr(ctx, "Toca para empezar"), rect.centerX(), rect.centerY() + fs * 1.3f, fs * 0.72f, w * 0.86f); return out
            }
            val col = Layers.color(m.color, 0); val padX = minOf(w * 0.07f, 18 * dp); val padY = minOf(h * 0.09f, 15 * dp); val L = rect.left + padX; val R = rect.right - padX
            // Título con su raya de color y, en las listas, el «+»
            val fs = minOf(h * 0.13f, w * 0.1f, 18 * dp).coerceAtLeast(12 * dp); val ty = rect.top + padY + fs * 0.9f; val pr = fs * 0.78f
            p.color = col; c.drawRoundRect(RectF(L, ty - fs * 0.78f, L + fs * 0.24f, ty + fs * 0.12f), fs * 0.12f, fs * 0.12f, p)
            var right = if (m.list) R - pr * 2.3f else R
            // En las listas, cuántas faltan (también las que no caben), junto al «+»
            val left = m.tasks.count { !it.done }
            if (m.list && m.tasks.isNotEmpty() && w > 200 * dp) { val np = pen(ctx, fs * 0.8f, Color.argb(205, 255, 255, 255), false, Paint.Align.RIGHT); val t = if (left == 0) I18n.tr(ctx, "Todo hecho") else I18n.tr(ctx, "Faltan {}").replace("{}", "$left"); c.drawText(t, right - fs * 0.3f, ty, np); right -= np.measureText(t) + fs * 0.8f }
            c.line(pen(ctx, fs), m.title, L + fs * 0.55f, ty, fs, right - L - fs * 0.55f)
            if (m.list) { val x = R - pr; val y = ty - fs * 0.33f; plus.set(x - pr, y - pr, x + pr, y + pr); p.color = ColorUtils.setAlphaComponent(col, 60); c.drawCircle(x, y, pr, p); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = maxOf(1.6f, 1.5f * dp); p.color = ColorUtils.blendARGB(col, Color.WHITE, 0.4f)
                c.drawLine(x - pr * 0.42f, y, x + pr * 0.42f, y, p); c.drawLine(x, y - pr * 0.42f, x, y + pr * 0.42f, p); p.style = Paint.Style.FILL }
            val top = ty + fs * 0.55f; val bot = rect.bottom - padY * 0.8f; val ts = minOf(15.5f * dp, w * 0.085f)
            if (!m.list) {
                val tp = pen(ctx, ts, Color.argb(240, 255, 255, 255), false); val n = ((bot - top) / (ts * 1.32f)).toInt().coerceAtLeast(1); val text = m.text.ifBlank { I18n.tr(ctx, "Nota vacía") }
                val lines = ArrayList<String>(); for (par in text.lines()) { if (lines.size >= n) break; if (par.isBlank()) lines += "" else lines += Kit.wrap(tp, par, R - L, n - lines.size) }
                lines.forEachIndexed { i, t -> c.drawText(Kit.ellipsize(tp, t, R - L), L, top + ts * 1.1f + i * ts * 1.32f, tp) }; return out
            }
            if (m.tasks.isEmpty()) { c.line(pen(ctx, ts, Color.argb(215, 255, 255, 255), false), I18n.tr(ctx, "Toca + para agregar"), L, (top + bot) / 2 + ts * 0.36f, ts, R - L); return out }
            // A lo ancho, dos columnas si no caben en una
            val all = m.sorted; val rows = ((bot - top) / (30 * dp)).toInt().coerceAtLeast(1); val cols = if (all.size > rows && w > 230 * dp) 2 else 1; val room = rows * cols
            val more = all.size > room && w <= 200 * dp; val n = minOf(if (more && rows > 1) room - 1 else room, all.size); val used = minOf(rows, if (cols == 2) rows else n + if (more) 1 else 0); val rh = minOf((bot - top) / used, 42 * dp); val gap = 10 * dp; val cwid = (R - L - gap * (cols - 1)) / cols
            all.take(n).forEachIndexed { i, t ->
                val x0 = L + (i / rows) * (cwid + gap); val R = x0 + cwid; val r = RectF(x0, top + rh * (i % rows), R, top + rh * (i % rows + 1)); spots += t to r; val cr = minOf(rh * 0.27f, 10 * dp); val x = x0 + cr; val y = r.centerY()
                if (t.done) { p.color = col; c.drawCircle(x, y, cr, p); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = cr * 0.26f; p.color = 0xFF10141C.toInt()
                    c.drawPath(Path().apply { moveTo(x - cr * 0.42f, y + cr * 0.02f); lineTo(x - cr * 0.1f, y + cr * 0.34f); lineTo(x + cr * 0.45f, y - cr * 0.32f) }, p); p.style = Paint.Style.FILL }
                else { p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.6f, 1.5f * dp); p.color = ColorUtils.blendARGB(col, Color.WHITE, 0.25f); c.drawCircle(x, y, cr - p.strokeWidth / 2, p); p.style = Paint.Style.FILL }
                val tp = pen(ctx, ts, if (t.done) Color.argb(150, 255, 255, 255) else Color.WHITE, false); val tx = x + cr * 1.9f; Kit.fit(tp, t.text, ts, R - tx, ts * 0.85f); val s = Kit.ellipsize(tp, t.text, R - tx); c.drawText(s, tx, y + tp.textSize * 0.36f, tp)
                if (t.done) { p.color = Color.argb(150, 255, 255, 255); val sw = maxOf(1.2f, dp); c.drawRect(tx, y - sw / 2, tx + tp.measureText(s), y + sw / 2, p) }
            }
            if (more && rows > 1) c.line(pen(ctx, ts * 0.86f, Color.argb(205, 255, 255, 255), false), I18n.tr(ctx, "y {} más").replace("{}", (all.size - n).toString()), L + 2 * dp, top + rh * (n + 0.5f) + ts * 0.3f, ts * 0.86f, R - L)
            return out
        }
    }
}

// ---------------------------------------------------------------------------- Dos relojes

/** La hora en dos ciudades (relojes del sistema: avanzan solos) y la próxima alarma. */
class ClocksWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 290, 150); val clocks = ArrayList<CustomWidget.Companion.ClockSpot>(); val alarm = RectF(); val next = Extras.nextAlarm(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_clocks); v.removeAllViews(R.id.app_layer); v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, World.zone(ctx, false), World.zone(ctx, true), next, clocks, alarm))
        CustomWidget.placeClocks(ctx, v, sz, clocks)
        v.setContentDescription(R.id.canvas_root, World.city(ctx, World.zone(ctx, false)) + ", " + World.city(ctx, World.zone(ctx, true)))
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 791) { putExtra("ficha", "clocks") })
        if (!alarm.isEmpty) v.tapAt(ctx, sz, alarm, Kit.alarms(ctx, 792), next.ifBlank { I18n.tr(ctx, "Sin alarma en 24 h") } + ", " + I18n.tr(ctx, "abrir alarmas"))
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, ClocksWidget::class.java)

        fun draw(ctx: Context, sz: Kit.Size, a: String, b: String, next: String, clocks: MutableList<CustomWidget.Companion.ClockSpot>, alarm: RectF = RectF()): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp, minInk = 0x90); val w = rect.width(); val h = rect.height(); val pad = minOf(w, h) * 0.07f; val wide = w > h * 1.25f; val p = Paint(Paint.ANTI_ALIAS_FLAG)
            // La alarma va abajo si hay alto para ella
            val ah = if (h > 128 * dp) minOf(h * 0.2f, 38 * dp) else 0f; val B = rect.bottom - pad - if (ah > 0) ah + pad * 0.7f else 0f; val gap = pad * 0.7f
            val boxes = if (wide) { val bw = (w - pad * 2 - gap) / 2; listOf(RectF(rect.left + pad, rect.top + pad, rect.left + pad + bw, B), RectF(rect.right - pad - bw, rect.top + pad, rect.right - pad, B)) }
                else { val bh = (B - rect.top - pad - gap) / 2; listOf(RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.top + pad + bh), RectF(rect.left + pad, B - bh, rect.right - pad, B)) }
            for ((i, z) in listOf(a, b).withIndex()) {
                val r = boxes[i]; val hr = World.hour(z); val day = hr in 6..17; val rad = minOf(r.width(), r.height()) * 0.2f; val ip = minOf(r.width(), r.height()) * 0.11f; val clip = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
                // Cielo de esa ciudad: de día o de noche, con su sol o su luna
                c.save(); c.clipPath(clip); p.shader = LinearGradient(0f, r.top, 0f, r.bottom, if (day) Color.argb(200, 74, 142, 214) else Color.argb(205, 26, 28, 66), if (day) Color.argb(150, 40, 86, 150) else Color.argb(165, 14, 16, 38), Shader.TileMode.CLAMP); c.drawRect(r, p)
                val sr = minOf(r.height() * 0.13f, r.width() * 0.09f, 13 * dp); val sx = r.right - ip - sr; val sy = r.top + ip + sr; val glow = if (day) 0xFFFFD66B.toInt() else 0xFFC9D4FF.toInt()
                p.shader = RadialGradient(sx, sy, sr * 4.5f, ColorUtils.setAlphaComponent(glow, 120), Color.TRANSPARENT, Shader.TileMode.CLAMP); c.drawCircle(sx, sy, sr * 4.5f, p); p.shader = null; p.color = glow
                if (day) c.drawCircle(sx, sy, sr, p) else { val moon = Path().apply { addCircle(sx, sy, sr, Path.Direction.CW) }; moon.op(Path().apply { addCircle(sx + sr * 0.55f, sy - sr * 0.3f, sr * 0.85f, Path.Direction.CW) }, Path.Op.DIFFERENCE); c.drawPath(moon, p) }
                c.restore(); p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, 0.9f * dp); p.color = Color.argb(70, 255, 255, 255); c.drawPath(clip, p); p.style = Paint.Style.FILL
                val x = r.left + ip; val room = r.width() - ip * 2; val fs = minOf(r.height() * 0.155f, r.width() * 0.105f, 17 * dp); c.line(pen(ctx, fs), World.city(ctx, z), x, r.top + ip + fs * 0.85f, fs, room - sr * 2.4f)
                val ds = fs * 0.82f; val dy = r.bottom - ip; val df = if (i == 1) World.diff(ctx, b, a) else ""; val dp2 = pen(ctx, ds, Color.argb(235, 255, 255, 255), false, Paint.Align.RIGHT); val dw = if (df.isBlank()) 0f else dp2.measureText(df)
                if (dw > 0 && dw < room * 0.55f) c.drawText(df, r.right - ip, dy, dp2)
                // La hora, tan grande como quepa entre la ciudad y la fecha
                val t0 = r.top + ip + fs * 1.15f; val t1 = dy - ds * 1.15f; val tp = pen(ctx, minOf((t1 - t0) * 1.12f, 60 * dp)); Kit.fit(tp, "88:88", tp.textSize, room - sr * 2.1f, 10 * dp); val base = (t0 + t1) / 2 + tp.textSize * 0.36f
                val fm = tp.fontMetrics.ascent; clocks += CustomWidget.Companion.ClockSpot(x, base, tp.textSize, fm, Paint.Align.LEFT, Color.WHITE, true, zone = World.tz(z).id)
                val sp = pen(ctx, ds, bold = false); clocks += CustomWidget.Companion.ClockSpot(x, dy, ds, sp.fontMetrics.ascent, Paint.Align.LEFT, Color.argb(235, 255, 255, 255), false, zone = World.tz(z).id, f12 = "a · EEE d", f24 = "EEE d")
            }
            if (ah > 0) {
                alarm.set(rect.left + pad, rect.bottom - pad - ah, rect.right - pad, rect.bottom - pad); p.color = Color.argb(40, 255, 255, 255); c.drawRoundRect(alarm, ah / 2, ah / 2, p)
                val fs = ah * 0.42f; val t = next.ifBlank { I18n.tr(ctx, "Sin alarma en 24 h") }; val tp = pen(ctx, fs, if (next.isBlank()) Color.argb(200, 255, 255, 255) else Color.WHITE, next.isNotBlank(), Paint.Align.CENTER); val r = fs * 0.42f
                Kit.fit(tp, t, fs, alarm.width() - ah * 1.6f, fs * 0.7f); val s = Kit.ellipsize(tp, t, alarm.width() - ah * 1.6f); val cx = alarm.centerX() + r * 1.3f; c.drawText(s, cx, alarm.centerY() + tp.textSize * 0.36f, tp)
                // Un despertador pequeño
                val x = cx - tp.measureText(s) / 2 - r * 1.9f; val y = alarm.centerY(); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = maxOf(1.4f, r * 0.24f); p.color = tp.color
                c.drawCircle(x, y, r, p); c.drawLine(x, y, x, y - r * 0.55f, p); c.drawLine(x, y, x + r * 0.42f, y, p); c.drawLine(x - r * 1.15f, y - r * 0.75f, x - r * 0.7f, y - r * 1.15f, p); c.drawLine(x + r * 1.15f, y - r * 0.75f, x + r * 0.7f, y - r * 1.15f, p); p.style = Paint.Style.FILL
            }
            return out
        }
    }
}
