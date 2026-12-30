package com.hossa.redoble

import com.hossa.redoble.designsystem.R as DsR

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import kotlin.math.ceil

/**
 * Frase del clima en lenguaje natural («Noche fresca en Envigado: 17°. Sin lluvia hasta mañana.»),
 * armada con reglas a partir de los datos que ya guarda Glassbloom. Sin red ni IA.
 */
object WeatherPhrase {
    private fun moment(h: Int) = when (h) { in 0..4 -> "Madrugada"; in 5..11 -> "Mañana"; in 12..18 -> "Tarde"; else -> "Noche" }

    fun build(ctx: Context): String {
        if (Prefs.weatherAt(ctx) == 0L) return I18n.tr(ctx, "Elige tu ciudad en Glassbloom para ver el clima")
        if (!Prefs.weatherFresh(ctx)) return I18n.tr(ctx, "El clima lleva horas sin actualizarse")
        val code = Prefs.weatherCode(ctx)
        val t = Prefs.weatherTemp(ctx)
        val c = if (Prefs.tempF(ctx)) ((t - 32) * 5f / 9f).toInt() else t
        val h = Now.cal().get(java.util.Calendar.HOUR_OF_DAY)
        val adj = when { c <= 12 -> "fría"; c <= 19 -> "fresca"; c <= 26 -> "agradable"; else -> "calurosa" }
        val city = Prefs.city(ctx).substringBefore(",").trim()
        val head = I18n.tr(ctx, "${moment(h)} $adj")
        val s1 = if (city.isNotBlank()) I18n.tr(ctx, "{} en {}: {}°").replaceFirst("{}", head).replaceFirst("{}", city).replaceFirst("{}", t.toString())
            else "$head: $t°"
        val parts = ArrayList<String>()
        val rainNow = code in 51..67 || code in 80..82
        when {
            code in 95..99 -> parts += "Hay tormenta: mejor bajo techo."
            rainNow -> parts += "Está lloviendo: lleva paraguas."
            code == 45 || code == 48 -> parts += "Hay niebla: maneja con cuidado."
        }
        // Mañana, según el pronóstico guardado ("Hoy;código;mín;máx|Lun;…")
        val days = Prefs.forecast(ctx).split("|").mapNotNull { d -> d.split(";").takeIf { it.size >= 4 } }
        val tom = days.getOrNull(1)
        val today = days.getOrNull(0)
        if (tom != null && parts.size < 2) {
            val tc = tom[1].toIntOrNull() ?: -1
            val tmax = tom[3].toIntOrNull(); val dmax = today?.getOrNull(3)?.toIntOrNull()
            when {
                tc in 95..99 -> parts += "Mañana hay tormenta."
                tc in 51..67 || tc in 80..82 -> parts += "Mañana llueve: ten el paraguas listo."
                tmax != null && dmax != null && tmax >= dmax + 3 -> parts += I18n.tr(ctx, "Mañana sube a {}°.").replace("{}", tmax.toString())
                !rainNow -> parts += "Sin lluvia hasta mañana."
            }
        }
        // Atardecer en menos de una hora
        val set = Prefs.sunTimes(ctx).second
        val toSet = minutesTo(set)
        if (parts.size < 2 && toSet in 1..60) parts += I18n.tr(ctx, "Atardece a las {}.").replace("{}", set)
        if (parts.size < 2 && !rainNow) when {
            c <= 14 -> parts += "Llévate algo de abrigo."
            c >= 29 -> parts += "Hace calor: toma agua."
        }
        return (listOf("$s1.") + parts.take(2).map { if (it.contains("{}")) it else I18n.tr(ctx, it) }).joinToString(" ")
    }

    /** Minutos desde ahora hasta "HH:mm" de hoy (negativo si ya pasó, -9999 si no hay dato). */
    fun minutesTo(hhmm: String): Int {
        val p = hhmm.split(":"); if (p.size < 2) return -9999
        val hh = p[0].toIntOrNull() ?: return -9999; val mm = p[1].take(2).toIntOrNull() ?: return -9999
        val cal = Now.cal()
        val now = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        return hh * 60 + mm - now
    }
}

/** Píxel: reloj de matriz de puntos LED, batería en puntos y la canción en letras de matriz. */
class PixelWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 250, 110)
        val th = Themes.widget(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_pixel)
        val ink = when (th.family) { "cristal", "neon", "lujo" -> th.accent(ctx); else -> th.head }
        val small = sz.hDp < 95
        val dens = sz.w.toFloat() / sz.wDp
        v.setImageViewBitmap(R.id.pixel_bg, background(ctx, th, sz.w, sz.h, ink))
        // Tamaño de la hora: que quepa a lo ancho (5 cifras de matriz ≈ 3 em) y a lo alto
        val fs = ctx.resources.configuration.fontScale
        val avail = (sz.hDp - 16 - (if (small) 0 else 54)).coerceAtLeast(20)
        val dp = minOf((sz.wDp - 24) / 3.1f, avail / 1.2f).coerceIn(18f, 140f)
        v.setTextViewTextSize(R.id.pixel_time, TypedValue.COMPLEX_UNIT_DIP, dp)
        v.setTextColor(R.id.pixel_time, ink)
        if (small) {
            v.setViewVisibility(R.id.pixel_top, View.GONE); v.setViewVisibility(R.id.pixel_info, View.GONE)
        } else {
            v.setViewVisibility(R.id.pixel_top, View.VISIBLE); v.setViewVisibility(R.id.pixel_info, View.VISIBLE)
            val loc = I18n.locale(ctx)
            val date = java.text.SimpleDateFormat("EEE d MMM", loc).format(Now.date()).replace(".", "").uppercase(loc)
            v.setImageViewBitmap(R.id.pixel_top, dotText(ctx, date, (13 * dens), th.dim, (sz.w * 0.86f)))
            v.setImageViewBitmap(R.id.pixel_info, info(ctx, th, ink, (sz.w * 0.86f).toInt(), dens))
        }
        val desc = I18n.tr(ctx, "Batería") + " " + BatteryMonitor.level(ctx).coerceAtLeast(0) + " %"
        v.setContentDescription(R.id.pixel_info, desc)
        v.setOnClickPendingIntent(R.id.pixel_root, Kit.openApp(ctx, 400 + (id % 50)) { putExtra("ficha", "pixel") })
        v.setOnClickPendingIntent(R.id.pixel_time, Kit.alarms(ctx, 460))
        v.setOnClickPendingIntent(R.id.pixel_info, Kit.musicApp(ctx, 461))
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, PixelWidget::class.java)

        /** Tarjeta con la rejilla de LED apagados de fondo. */
        private fun background(ctx: Context, th: Theme, w: Int, h: Int, ink: Int): Bitmap {
            val (out, c) = Kit.card(ctx, th, w, h)
            val W = w.toFloat(); val H = h.toFloat()
            val step = maxOf(6f, minOf(W, H) / 22f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(ink, if (th.light) 22 else 16) }
            val r = step * 0.18f
            val m = minOf(W, H) * 0.08f
            var y = m
            // Esquinas redondas: se respeta un margen para que los puntos no se salgan
            while (y < H - m) { var x = m; while (x < W - m) { c.drawCircle(x, y, r, p); x += step }; y += step }
            if (th.family == "neon" || th.family == "cristal") {
                p.shader = android.graphics.RadialGradient(W / 2f, H / 2f, maxOf(W, H) * 0.5f,
                    ColorUtils.setAlphaComponent(ink, 40), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, W, H, p)
            }
            return out
        }

        /** Texto con la letra de matriz. */
        fun dotText(ctx: Context, s: String, px: Float, color: Int, maxW: Float): Bitmap {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, DsR.font.doto_bold); this.color = color; letterSpacing = 0.06f }
            Kit.fit(p, s, px, maxW)
            val t = Kit.ellipsize(p, s, maxW)
            val fm = p.fontMetrics
            val bmp = Bitmap.createBitmap(ceil(p.measureText(t)).toInt().coerceAtLeast(1) + 2, ceil(fm.descent - fm.ascent).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            Canvas(bmp).drawText(t, 1f, -fm.ascent, p)
            return bmp
        }

        /** Batería como fila de 10 puntos y debajo la canción (o el clima). */
        private fun info(ctx: Context, th: Theme, ink: Int, w: Int, dens: Float): Bitmap {
            val lvl = BatteryMonitor.level(ctx).coerceAtLeast(0); val chg = BatteryMonitor.isCharging(ctx)
            // La fila de 10 puntos + el % caben siempre en el ancho
            val fitK = minOf(1f, w / ((10 * 8.4f + 9 * 3.4f + 50f) * dens))
            val dot = 4.2f * dens * fitK; val gap = 3.4f * dens * fitK
            val track = Player.nowTrack(ctx)
            val line = if (track != null) "♪ " + (track.first + if (track.second.isNotBlank()) " · " + track.second else "").uppercase(I18n.locale(ctx))
                else if (Prefs.weatherFresh(ctx)) Prefs.weatherNow(ctx).uppercase(I18n.locale(ctx)) else ""
            val lineBmp = if (line.isNotBlank()) dotText(ctx, line, 12f * dens, th.dim, w.toFloat()) else null
            val rowH = (dot * 2.2f).toInt()
            val h = rowH + (lineBmp?.height?.plus((4 * dens).toInt()) ?: 0)
            val out = Bitmap.createBitmap(w.coerceAtLeast(10), h.coerceAtLeast(4), Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val label = "$lvl%" + if (chg) " +" else ""
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, DsR.font.doto_black); textSize = dot * 2.4f; color = ink }
            val dotsW = 10 * dot * 2 + 9 * gap
            val total = dotsW + gap * 2 + tp.measureText(label)
            var x = (w - total) / 2f + dot
            val cy = rowH / 2f
            val on = ((lvl + 5) / 10).coerceIn(0, 10)
            val low = lvl <= 15 && !chg
            for (i in 0 until 10) {
                p.color = if (i < on) (if (low) Color.parseColor("#E5483D") else ink) else ColorUtils.setAlphaComponent(ink, 45)
                c.drawCircle(x, cy, dot, p); x += dot * 2 + gap
            }
            val fm = tp.fontMetrics
            c.drawText(label, x - dot + gap, cy - (fm.ascent + fm.descent) / 2f, tp)
            lineBmp?.let { c.drawBitmap(it, (w - it.width) / 2f, rowH + 4 * dens, null) }
            return out
        }
    }
}

/** Titular: píldora de fecha, hora gigante con degradado, el clima en una frase y la batería. */
class HeadlineWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 250, 160)
        val th = Themes.widget(ctx)
        val v = RemoteViews(ctx.packageName, R.layout.widget_headline)
        val dens = sz.w.toFloat() / sz.wDp
        val innerW = ((sz.wDp - 32) * dens).toInt().coerceAtLeast(40)
        v.setImageViewBitmap(R.id.head_bg, Kit.card(ctx, th, sz.w, sz.h).first)
        val tall = sz.hDp >= 150; val mid = sz.hDp >= 110
        val timeDp = timeDp(sz.wDp, sz.hDp, tall, mid)
        setTime(ctx, v, th, timeDp, dens)
        v.setViewVisibility(R.id.head_pill, if (mid) View.VISIBLE else View.GONE)
        if (mid) v.setImageViewBitmap(R.id.head_pill, pill(ctx, th, dens))
        val phrase = WeatherPhrase.build(ctx)
        v.setViewVisibility(R.id.head_phrase, View.VISIBLE)
        v.setImageViewBitmap(R.id.head_phrase, phraseBmp(ctx, th, phrase, innerW, dens, if (tall) 2 else 1, if (tall) 14f else 12.5f))
        v.setContentDescription(R.id.head_phrase, phrase)
        v.setViewVisibility(R.id.head_batt, if (tall) View.VISIBLE else View.GONE)
        if (tall) v.setImageViewBitmap(R.id.head_batt, battery(ctx, th, innerW, dens))
        v.setOnClickPendingIntent(R.id.head_root, Kit.openApp(ctx, 470) { putExtra("ficha", "headline") })
        v.setOnClickPendingIntent(R.id.head_time_box, Kit.alarms(ctx, 471))
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, HeadlineWidget::class.java)

        private fun timeDp(w: Int, h: Int, tall: Boolean, mid: Boolean): Float {
            val byW = (w - 32) / 2.6f
            // Alto que ocupan píldora, frase y batería; la hora usa lo que queda (Jakarta mide 1,26 em)
            val used = (if (mid) 30 else 0) + (if (tall) 43 + 32 else 22)
            val byH = (h - 20 - used) / 1.26f
            return minOf(byW, byH, 110f).coerceAtLeast(22f)
        }

        /** Cada minuto (con la hora en vivo): solo la hora dibujada. */
        fun tick(ctx: Context) {
            if (!RockWidget.liveClock(ctx)) return
            val mgr = AppWidgetManager.getInstance(ctx)
            val th = Themes.widget(ctx)
            for (id in Kit.ids(ctx, HeadlineWidget::class.java)) try {
                val sz = Kit.size(ctx, mgr, id, 250, 160)
                val v = RemoteViews(ctx.packageName, R.layout.widget_headline)
                setTime(ctx, v, th, timeDp(sz.wDp, sz.hDp, sz.hDp >= 150, sz.hDp >= 110), sz.w.toFloat() / sz.wDp)
                mgr.partiallyUpdateAppWidget(id, v)
            } catch (e: Exception) { ErrorLog.quiet(e, "ClockWidgets:225") }
        }

        private fun setTime(ctx: Context, v: RemoteViews, th: Theme, dp: Float, dens: Float) {
            if (RockWidget.liveClock(ctx)) {
                v.setViewVisibility(R.id.head_time, View.GONE); v.setViewVisibility(R.id.head_time_bmp, View.VISIBLE)
                v.setImageViewBitmap(R.id.head_time_bmp, gradientTime(ctx, th, Kit.hm(ctx), dp * dens))
                v.setContentDescription(R.id.head_time_bmp, Kit.hm(ctx))
            } else {
                // Sin servicio en vivo: reloj del sistema (avanza solo), en el color del acento
                v.setViewVisibility(R.id.head_time_bmp, View.GONE); v.setViewVisibility(R.id.head_time, View.VISIBLE)
                v.setTextViewTextSize(R.id.head_time, TypedValue.COMPLEX_UNIT_DIP, dp)
                v.setTextColor(R.id.head_time, if (th.light) th.head else th.accent(ctx))
            }
        }

        private fun timeFont(family: String) = when (family) {
            "rock" -> DsR.font.anton_regular; "neon" -> DsR.font.orbitron_bold; "lujo" -> DsR.font.cormorant_medium
            "claro" -> DsR.font.inter_semibold; else -> DsR.font.jakarta_bold
        }

        /** La hora con el degradado del tema (acento → segundo color). */
        fun gradientTime(ctx: Context, th: Theme, text: String, px: Float): Bitmap {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, timeFont(th.family)); textSize = px; letterSpacing = -0.02f }
            val fm = p.fontMetrics
            val r = android.graphics.Rect(); p.getTextBounds("0123456789:", 0, 11, r)
            val w = ceil(p.measureText(text)).toInt() + 4
            val h = (r.height() + px * 0.12f).toInt().coerceAtLeast(1)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val a = th.accent(ctx)
            val b = if (th.light) th.head else th.accent2
            val mid = ColorUtils.blendARGB(a, Color.WHITE, if (th.light) 0f else 0.25f)
            p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(b, a, mid), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            val base = -r.top.toFloat() + px * 0.06f
            c.drawText(text, 2f, base, p)
            return out
        }

        /** Píldora «Martes | 2 dic», mitad clara y mitad con borde (como la referencia). */
        private fun pill(ctx: Context, th: Theme, dens: Float): Bitmap {
            val loc = I18n.locale(ctx); val now = Now.date()
            val day = java.text.SimpleDateFormat("EEEE", loc).format(now).replaceFirstChar { it.titlecase(loc) }
            val date = java.text.SimpleDateFormat("d MMM", loc).format(now).replace(".", "")
            val spec = TextArt.spec(th.family)
            val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, spec.semi); textSize = 13f * dens }
            val padX = 14f * dens; val h = 28f * dens
            val w1 = t.measureText(day) + padX * 2; val w2 = t.measureText(date) + padX * 2
            val out = Bitmap.createBitmap(ceil(w1 + w2).toInt() + 2, ceil(h).toInt() + 2, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val all = RectF(1f, 1f, w1 + w2, h)
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.3f * dens; p.color = ColorUtils.setAlphaComponent(th.head, 150)
            c.drawRoundRect(all, h / 2, h / 2, p)
            p.style = Paint.Style.FILL; p.color = th.head
            c.drawRoundRect(RectF(w1, 1f, w1 + w2, h), h / 2, h / 2, p)
            val fm = t.fontMetrics; val base = h / 2 + 1f - (fm.ascent + fm.descent) / 2
            t.color = th.head; c.drawText(day, padX, base, t)
            t.color = Kit.onAccent(th.head); c.drawText(date, w1 + padX, base, t)
            return out
        }

        private fun phraseBmp(ctx: Context, th: Theme, s: String, w: Int, dens: Float, lines: Int, sp: Float): Bitmap {
            val spec = TextArt.spec(th.family)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, spec.med); textSize = sp * dens; color = th.head }
            val ls = Kit.wrap(p, s, w.toFloat(), lines)
            val lh = p.textSize * 1.3f
            val out = Bitmap.createBitmap(w, ceil(lh * ls.size + p.textSize * 0.3f).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            ls.forEachIndexed { i, l ->
                p.color = if (i == 0) th.head else th.dim
                c.drawText(l, 0f, p.textSize + i * lh, p)
            }
            return out
        }

        /** Barra de batería con rayo; si se eligió, también la de los audífonos. */
        private fun battery(ctx: Context, th: Theme, w: Int, dens: Float): Bitmap {
            val lvl = BatteryMonitor.level(ctx).coerceAtLeast(0); val chg = BatteryMonitor.isCharging(ctx)
            val bt = if (Prefs.btBattery(ctx)) BtBattery.best(ctx) else null
            val h = (26 * dens).toInt()
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val spec = TextArt.spec(th.family)
            val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, spec.semi); textSize = 12.5f * dens; color = th.head }
            val label = "$lvl %"
            val btLabel = bt?.let { "  ·  " + it.first.take(14) + " " + it.second + " %" } ?: ""
            val textW = t.measureText(label + btLabel) + 8 * dens
            val barW = (w - textW).coerceAtLeast(w * 0.35f)
            val cy = h / 2f
            val bh = 8f * dens
            p.color = ColorUtils.setAlphaComponent(th.head, 40)
            c.drawRoundRect(RectF(bh, cy - bh / 2, barW, cy + bh / 2), bh / 2, bh / 2, p)
            val fillTo = bh + (barW - bh) * lvl / 100f
            p.shader = LinearGradient(bh, 0f, fillTo.coerceAtLeast(bh + 1), 0f,
                if (th.light) th.dim else th.accent2, if (lvl <= 15 && !chg) Color.parseColor("#E5483D") else th.accent(ctx), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(bh, cy - bh / 2, fillTo, cy + bh / 2), bh / 2, bh / 2, p)
            p.shader = null
            // Perilla con rayo al final del relleno
            val kr = 10f * dens
            val kx = fillTo.coerceIn(kr, barW - kr)
            p.color = th.head; c.drawCircle(kx, cy, kr, p)
            p.color = Kit.onAccent(th.head)
            val bolt = android.graphics.Path().apply {
                moveTo(kx + 1.5f * dens, cy - 6 * dens); lineTo(kx - 3.5f * dens, cy + 1 * dens); lineTo(kx - 0.2f * dens, cy + 1 * dens)
                lineTo(kx - 1.5f * dens, cy + 6 * dens); lineTo(kx + 3.5f * dens, cy - 1 * dens); lineTo(kx + 0.2f * dens, cy - 1 * dens); close()
            }
            if (chg) c.drawPath(bolt, p) else c.drawCircle(kx, cy, 3f * dens, p)
            val fm = t.fontMetrics
            c.drawText(label, barW + 8 * dens, cy - (fm.ascent + fm.descent) / 2, t)
            if (btLabel.isNotEmpty()) { t.color = th.dim; c.drawText(btLabel, barW + 8 * dens + t.measureText(label), cy - (fm.ascent + fm.descent) / 2, t) }
            return out
        }
    }
}
