package com.hossa.redoble

import com.hossa.redoble.designsystem.R as DsR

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
import android.graphics.RectF
import android.graphics.Shader
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap

/*
 * Widgets de vidrio líquido (19.11): Reloj lente, Batería en frasco, Clima burbuja,
 * Reproductor de cristal y Accesos en gotas. Todos se dibujan con [LiquidGlass] y siguen
 * la intensidad elegida en Ajustes › Vidrio líquido.
 */

private fun dpx(sz: Kit.Size) = sz.w.toFloat() / sz.wDp

private fun textPaint(ctx: Context, font: Int, size: Float, color: Int = Color.WHITE) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = Kit.font(ctx, font); textSize = size; this.color = color
}

// ---------------------------------------------------------------------------- Reloj lente

/**
 * La hora (reloj del sistema: avanza solo y no gasta) con el reflejo de color, y a la derecha una
 * gota de vidrio que se mueve como líquido: se balancea, se deforma un poco y su borde iridiscente
 * gira. Son cuadros que el launcher funde uno en otro solo mientras se ve la pantalla de inicio.
 * En modo Ligero o con «Quitar animaciones» la gota queda quieta.
 */
class LensClockWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 280, 150)
        val lv = LiquidGlass.level(ctx)
        val d = dpx(sz)
        // La gota ocupa el espacio libre a la derecha; la hora se achica para dejárselo
        val orbDp = ((sz.hDp - 40) * 0.66f).coerceIn(52f, 112f)
        val showOrb = sz.wDp - orbDp >= 150
        val room = sz.wDp - 34 - (if (showOrb) orbDp + 14 else 0f)
        val ts = minOf((sz.hDp - 46) * 0.95f, room / 2.45f).coerceIn(28f, 150f)
        val v = RemoteViews(ctx.packageName, R.layout.widget_glass_clock)
        v.setImageViewBitmap(R.id.glass_bg, background(ctx, sz, ts * d))
        v.setImageViewBitmap(R.id.glass_fg, overlay(sz, lv))
        for (tc in intArrayOf(R.id.glass_tc_c, R.id.glass_tc_m, R.id.glass_tc_w)) v.setTextViewTextSize(tc, TypedValue.COMPLEX_UNIT_DIP, ts)
        val fringe = if (lv.chroma > 0) View.VISIBLE else View.GONE
        v.setViewVisibility(R.id.glass_tc_c, fringe); v.setViewVisibility(R.id.glass_tc_m, fringe)
        v.setTextColor(R.id.glass_tc_m, ColorUtils.setAlphaComponent(LiquidGlass.MAGENTA, minOf(255, (lv.chroma * 1.25f).toInt())))
        v.setTextColor(R.id.glass_tc_c, ColorUtils.setAlphaComponent(LiquidGlass.CYAN, minOf(255, (lv.chroma * 1.25f).toInt())))
        v.removeAllViews(R.id.glass_orb)
        v.setViewVisibility(R.id.glass_orb, View.GONE); v.setViewVisibility(R.id.glass_orb_still, View.GONE)
        if (showOrb) {
            val px = ((if (android.os.Build.VERSION.SDK_INT >= 31) orbDp else 96f) * d).toInt().coerceAtLeast(32)
            val still = Prefs.batteryMode(ctx) != "todo" || !Ui.motionOn(ctx)   // la gota solo se mueve en Máximo
            // Quieta: una imagen fija. Con un solo cuadro, el ViewFlipper lo fundía desde cero cada 1,6 s
            // y la gota se veía apagada y parpadeando
            val target = if (still) R.id.glass_orb_still else R.id.glass_orb
            v.setViewVisibility(target, View.VISIBLE)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                v.setViewLayoutWidth(target, orbDp, TypedValue.COMPLEX_UNIT_DIP)
                v.setViewLayoutHeight(target, orbDp, TypedValue.COMPLEX_UNIT_DIP)
            }
            if (still) v.setImageViewBitmap(R.id.glass_orb_still, orbFrame(px, 0, 1, lv))
            else for (k in 0 until FRAMES) {
                val f = RemoteViews(ctx.packageName, R.layout.glass_orb_frame)
                f.setImageViewBitmap(R.id.orb_img, orbFrame(px, k, FRAMES, lv))
                v.addView(R.id.glass_orb, f)
            }
        }
        v.setContentDescription(R.id.glass_root, Kit.hm(ctx) + ", " + dateLine(ctx))
        v.setOnClickPendingIntent(R.id.glass_root, Kit.alarms(ctx, 720))
        Kit.push(mgr, id, v)
    }

    companion object {
        /** Cuadros de la gota: 8 a 0,7 s cada uno = una vuelta cada 5,6 s. */
        private const val FRAMES = 8

        fun updateAll(ctx: Context) = Kit.update(ctx, LensClockWidget::class.java)

        private fun dateLine(ctx: Context): String {
            val loc = I18n.locale(ctx)
            val pat = android.text.format.DateFormat.getBestDateTimePattern(loc, "EEEEdMMMM")
            val date = java.text.SimpleDateFormat(pat, loc).format(Now.date()).replaceFirstChar { it.titlecase(loc) }
            return if (Prefs.weatherFresh(ctx)) "$date · ${Prefs.weatherTemp(ctx)}°" else date
        }

        /** Vidrio y la línea de fecha y clima (la hora es el reloj del sistema, encima). */
        private fun background(ctx: Context, sz: Kit.Size, timePx: Float): Bitmap {
            val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dpx(sz))
            val d = dpx(sz)
            val small = textPaint(ctx, DsR.font.inter_medium, 13.5f * d)
            val line = dateLine(ctx)
            Kit.fit(small, line, 13.5f * d, rect.width() - 40f * d)
            val y = rect.bottom - 16f * d
            if (y - small.textSize > 6f * d + timePx * 0.9f) {
                small.setShadowLayer(small.textSize * 0.3f, 0f, small.textSize * 0.05f, Color.argb(160, 0, 0, 20))
                c.drawText(Kit.ellipsize(small, line, rect.width() - 40f * d), 22f * d, y, small)
            }
            return out
        }

        /** Encima de la hora: solo una gota en la esquina de abajo (la gota grande va aparte). */
        private fun overlay(sz: Kit.Size, lv: LiquidGlass.Level): Bitmap {
            val out = Bitmap.createBitmap(sz.w, sz.h, Bitmap.Config.ARGB_8888)
            if (lv.drops) {
                val m = minOf(sz.w, sz.h).toFloat()
                LiquidGlass.drop(Canvas(out), sz.w - m * 0.15f, sz.h - m * 0.21f, m * 0.028f)
            }
            return out
        }

        /** Un cuadro de la gota: se balancea, se aplasta y estira, y el borde de color gira. */
        private fun orbFrame(px: Int, k: Int, n: Int, lv: LiquidGlass.Level): Bitmap {
            val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val t = (2 * Math.PI * k / n).toFloat()
            val r = px * 0.4f
            val cx = px / 2f
            val cy = px / 2f + px * 0.012f * kotlin.math.sin(t)   // flota apenas
            val wob = 0.015f * kotlin.math.sin(t)
            // Sombra suave debajo, que se achica cuando la gota sube
            val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(70, 0, 0, 25)
                maskFilter = android.graphics.BlurMaskFilter(r * 0.18f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            val sw = r * (0.8f - 0.03f * kotlin.math.sin(t))
            c.drawOval(RectF(cx - sw, px * 0.86f, cx + sw, px * 0.94f), sh)
            c.save()
            c.scale(1f + wob, 1f - wob, cx, cy)
            LiquidGlass.lens(c, cx, cy, r, lv, fill = 30)
            c.save(); c.rotate(18f * kotlin.math.sin(t), cx, cy)   // el brillo de color se mece, no gira
            LiquidGlass.iridescent(c, cx, cy, r, lv)
            c.restore()
            // Una burbuja de luz que se mece por dentro
            LiquidGlass.drop(c, cx + r * 0.3f + r * 0.06f * kotlin.math.cos(t), cy + r * 0.25f + r * 0.05f * kotlin.math.sin(t), r * 0.1f, 0.85f)
            LiquidGlass.drop(c, cx - r * 0.42f, cy - r * 0.46f, r * 0.13f, 0.95f)
            c.restore()
            return out
        }
    }
}

// ---------------------------------------------------------------------------- Batería en frasco

/** La batería como líquido en un frasco de vidrio: sube y baja, con burbujas y el rayo al cargar. */
class VialBatteryWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 150, 150)
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas_hot)
        val lvl = BatteryMonitor.level(ctx).coerceAtLeast(0)
        val chg = BatteryMonitor.isCharging(ctx)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, lvl, chg))
        val i = Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = if (i.resolveActivity(ctx.packageManager) != null)
            PendingIntent.getActivity(ctx, 730, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        else Kit.openApp(ctx, 730)
        Kit.hot(v, pi, emptyList())
        v.setViewVisibility(R.id.hot_row, View.GONE)
        v.setContentDescription(R.id.hot_top, I18n.tr(ctx, "Batería") + " $lvl %" + if (chg) ", " + I18n.tr(ctx, "cargando") else "")
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, VialBatteryWidget::class.java)

        @Volatile private var lastKey = ""
        /** Desde el monitor de batería: redibuja solo si cambió el porcentaje, la carga o la intensidad. */
        fun refreshIfChanged(ctx: Context) {
            val key = "${BatteryMonitor.level(ctx)}|${BatteryMonitor.isCharging(ctx)}|${Prefs.glassLevel(ctx)}|${LiquidGlass.ink(ctx)}"
            if (key == lastKey) return
            lastKey = key
            updateAll(ctx)
        }

        private fun draw(ctx: Context, sz: Kit.Size, level: Int, charging: Boolean): Bitmap {
            val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dpx(sz))
            val lv = LiquidGlass.level(ctx)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val vw = minOf(rect.width() * 0.32f, rect.height() * 0.36f)
            val vh = rect.height() * 0.64f
            val vial = RectF(rect.centerX() - vw / 2, rect.top + rect.height() * 0.09f, rect.centerX() + vw / 2, rect.top + rect.height() * 0.09f + vh)
            val vr = vw / 2f
            val path = Path().apply { addRoundRect(vial, vr, vr, Path.Direction.CW) }
            p.color = Color.argb(20, 255, 255, 255); c.drawPath(path, p)
            p.color = Color.WHITE   // el alfa del pincel multiplica al degradado: opaco para el líquido
            c.save(); c.clipPath(path)
            // Líquido: verde con carga, ámbar en la mitad, rojo con poca
            val (hi, mid, lo) = when {
                level <= 20 -> Triple(0xFFFF9C8A.toInt(), 0xFFF0473A.toInt(), 0xFF9C1F2B.toInt())
                level <= 50 -> Triple(0xFFFFE08A.toInt(), 0xFFF2B33A.toInt(), 0xFFB0701A.toInt())
                else -> Triple(0xFF7DFFB2.toInt(), 0xFF21C97A.toInt(), 0xFF0F8F62.toInt())
            }
            val top = vial.bottom - vh * (level.coerceIn(3, 100) / 100f)
            p.shader = LinearGradient(0f, top, 0f, vial.bottom, intArrayOf(hi, mid, lo), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            val wave = vw * 0.09f
            val liquid = Path().apply {
                moveTo(vial.left, top)
                quadTo(vial.left + vw * 0.25f, top - wave, vial.centerX(), top)
                quadTo(vial.left + vw * 0.75f, top + wave, vial.right, top)
                lineTo(vial.right, vial.bottom); lineTo(vial.left, vial.bottom); close()
            }
            c.drawPath(liquid, p); p.shader = null
            // Menisco: línea de luz en la superficie
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, vw * 0.035f); p.color = Color.argb(200, 255, 255, 255)
            c.drawPath(Path().apply {
                moveTo(vial.left, top); quadTo(vial.left + vw * 0.25f, top - wave, vial.centerX(), top)
                quadTo(vial.left + vw * 0.75f, top + wave, vial.right, top)
            }, p)
            p.style = Paint.Style.FILL
            // Burbujas fijas: solo cambian de lugar cuando cambia el porcentaje
            val rnd = java.util.Random(level * 31L + if (charging) 7 else 0)
            repeat(if (charging) 6 else 3) {
                val by = top + (vial.bottom - top) * (0.15f + rnd.nextFloat() * 0.8f)
                if (by < vial.bottom - 4) LiquidGlass.drop(c, vial.left + vw * (0.25f + rnd.nextFloat() * 0.5f), by, vw * (0.05f + rnd.nextFloat() * 0.06f), 0.85f)
            }
            // Brillo vertical del frasco
            p.color = Color.WHITE
            p.shader = LinearGradient(0f, vial.top, 0f, vial.bottom, Color.argb(215, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(vial.left + vw * 0.14f, vial.top + vw * 0.2f, vial.left + vw * 0.27f, vial.bottom - vw * 0.25f), vw, vw, p)
            p.shader = null
            if (charging) {
                p.color = Color.argb(235, 255, 255, 255)
                val bx = vial.centerX(); val by = vial.centerY(); val s = vw * 0.32f
                c.drawPath(Path().apply {
                    moveTo(bx + s * 0.2f, by - s); lineTo(bx - s * 0.55f, by + s * 0.12f); lineTo(bx - s * 0.02f, by + s * 0.12f)
                    lineTo(bx - s * 0.2f, by + s); lineTo(bx + s * 0.55f, by - s * 0.12f); lineTo(bx + s * 0.02f, by - s * 0.12f); close()
                }, p)
            }
            c.restore()
            // Canto del frasco con el reflejo de color
            if (lv.chroma > 0) {
                val dx = maxOf(1f, vw * lv.cx * 4.5f)
                p.style = Paint.Style.STROKE; p.strokeWidth = dx * 2
                c.save(); c.clipPath(path)
                p.color = ColorUtils.setAlphaComponent(LiquidGlass.MAGENTA, lv.chroma); c.save(); c.translate(dx, 0f); c.drawPath(path, p); c.restore()
                p.color = ColorUtils.setAlphaComponent(LiquidGlass.CYAN, lv.chroma); c.save(); c.translate(-dx, 0f); c.drawPath(path, p); c.restore()
                c.restore()
            }
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, vw * 0.03f); p.color = Color.argb(minOf(255, lv.rim), 255, 255, 255)
            c.drawPath(path, p); p.style = Paint.Style.FILL
            val t = textPaint(ctx, DsR.font.inter_semibold, rect.height() * 0.13f).apply { textAlign = Paint.Align.CENTER }
            LiquidGlass.chromaText(c, "$level %", rect.centerX(), rect.bottom - rect.height() * 0.07f, t, lv)
            return out
        }
    }
}

// ---------------------------------------------------------------------------- Clima burbuja

/** El clima dentro de una pompa iridiscente, con la temperatura debajo. */
class BubbleWeatherWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 150, 150)
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas_hot)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz))
        Kit.hot(v, Kit.openApp(ctx, 740) { putExtra("ficha", "bubble") }, emptyList())
        v.setViewVisibility(R.id.hot_row, View.GONE)
        v.setContentDescription(R.id.hot_top, WeatherPhrase.build(ctx))
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, BubbleWeatherWidget::class.java)

        private fun draw(ctx: Context, sz: Kit.Size): Bitmap {
            val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dpx(sz))
            val lv = LiquidGlass.level(ctx)
            val has = Prefs.weatherFresh(ctx)
            val rad = minOf(rect.width(), rect.height()) * 0.31f
            val cx = rect.centerX(); val cy = rect.top + rect.height() * 0.42f
            LiquidGlass.lens(c, cx, cy, rad, lv, fill = 26)
            LiquidGlass.iridescent(c, cx, cy, rad, lv)
            icon(c, if (has) Prefs.weatherCode(ctx) else -1, cx, cy, rad * 0.55f)
            // Brillo de la pompa por encima del dibujo
            LiquidGlass.drop(c, cx - rad * 0.42f, cy - rad * 0.48f, rad * 0.12f, 0.9f)
            val t = textPaint(ctx, DsR.font.intertight_extralight, rect.height() * 0.2f).apply { textAlign = Paint.Align.CENTER }
            val label = if (has) "${Prefs.weatherTemp(ctx)}°" else "—"
            LiquidGlass.chromaText(c, label, cx, rect.bottom - rect.height() * 0.07f, t, lv)
            return out
        }

        /** Ícono del clima (códigos WMO): sol, nubes, lluvia, nieve o tormenta. */
        internal fun icon(c: Canvas, code: Int, cx: Float, cy: Float, s: Float) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val sun = 0xFFFFE27A.toInt()
            fun cloud(x: Float, y: Float, k: Float, col: Int) {
                p.style = Paint.Style.FILL; p.color = col
                c.drawCircle(x - k * 0.45f, y + k * 0.08f, k * 0.38f, p)
                c.drawCircle(x + k * 0.05f, y - k * 0.12f, k * 0.5f, p)
                c.drawCircle(x + k * 0.5f, y + k * 0.12f, k * 0.34f, p)
                c.drawRoundRect(RectF(x - k * 0.83f, y + k * 0.05f, x + k * 0.84f, y + k * 0.46f), k * 0.2f, k * 0.2f, p)
            }
            fun sunAt(x: Float, y: Float, k: Float) {
                p.style = Paint.Style.STROKE; p.strokeWidth = k * 0.14f; p.strokeCap = Paint.Cap.ROUND; p.color = sun
                p.setShadowLayer(k * 0.4f, 0f, 0f, Color.argb(200, 255, 214, 90))
                c.drawCircle(x, y, k * 0.42f, p)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    c.drawLine(x + (k * 0.66f * Math.cos(a)).toFloat(), y + (k * 0.66f * Math.sin(a)).toFloat(),
                        x + (k * 0.9f * Math.cos(a)).toFloat(), y + (k * 0.9f * Math.sin(a)).toFloat(), p)
                }
                p.clearShadowLayer()
            }
            when (code) {
                0, 1 -> sunAt(cx, cy, s)
                2 -> { sunAt(cx - s * 0.3f, cy - s * 0.3f, s * 0.7f); cloud(cx + s * 0.1f, cy + s * 0.12f, s * 0.8f, Color.argb(235, 255, 255, 255)) }
                in 51..67, in 80..82 -> {
                    cloud(cx, cy - s * 0.25f, s * 0.85f, Color.argb(230, 220, 232, 255))
                    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.11f; p.strokeCap = Paint.Cap.ROUND; p.color = 0xFF7FD4FF.toInt()
                    for (i in -1..1) c.drawLine(cx + i * s * 0.38f, cy + s * 0.42f, cx + i * s * 0.38f - s * 0.12f, cy + s * 0.75f, p)
                }
                in 71..77, 85, 86 -> {
                    cloud(cx, cy - s * 0.25f, s * 0.85f, Color.argb(230, 235, 240, 255))
                    p.style = Paint.Style.FILL; p.color = Color.WHITE
                    for (i in -1..1) c.drawCircle(cx + i * s * 0.38f, cy + s * 0.62f, s * 0.08f, p)
                }
                in 95..99 -> {
                    cloud(cx, cy - s * 0.25f, s * 0.85f, Color.argb(225, 190, 196, 230))
                    p.style = Paint.Style.FILL; p.color = sun
                    c.drawPath(Path().apply {
                        moveTo(cx + s * 0.08f, cy + s * 0.2f); lineTo(cx - s * 0.22f, cy + s * 0.62f); lineTo(cx, cy + s * 0.62f)
                        lineTo(cx - s * 0.1f, cy + s * 0.95f); lineTo(cx + s * 0.25f, cy + s * 0.48f); lineTo(cx + s * 0.02f, cy + s * 0.48f); close()
                    }, p)
                }
                -1 -> cloud(cx, cy, s * 0.85f, Color.argb(120, 255, 255, 255))
                else -> cloud(cx, cy, s * 0.9f, Color.argb(235, 235, 240, 255))
            }
        }
    }
}

// ---------------------------------------------------------------------------- Reproductor de cristal

/** La carátula bajo un cristal, el avance como un tubo de líquido y botones de vidrio. */
class GlassPlayerWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 280, 150)
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas_hot)
        val track = NowPlaying.currentTrack(ctx)
        val playing = NowPlaying.currentPlaying(ctx)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, track, playing))
        Kit.hot(v, Kit.musicApp(ctx, 750), listOf(
            Kit.action(ctx, 751, Player.ACTION_PREV), Kit.action(ctx, 752, Player.ACTION_PLAY_PAUSE), Kit.action(ctx, 753, Player.ACTION_NEXT)))
        v.setContentDescription(R.id.hot_top, track?.let { "${it.first}, ${it.second}" } ?: Player.idleText(ctx).first)
        v.setContentDescription(R.id.hot0, I18n.tr(ctx, "Anterior"))
        v.setContentDescription(R.id.hot1, I18n.tr(ctx, if (playing) "Pausa" else "Reproducir"))
        v.setContentDescription(R.id.hot2, I18n.tr(ctx, "Siguiente"))
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, GlassPlayerWidget::class.java)

        private fun draw(ctx: Context, sz: Kit.Size, track: Pair<String, String>?, playing: Boolean): Bitmap {
            // Vidrio más oscuro: el título tiene que leerse aunque detrás se mueva un fondo con luces
            val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dpx(sz), minInk = 0xA6)
            val lv = LiquidGlass.level(ctx)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            // Compacto (2×2 o casi cuadrado): carátula arriba, texto debajo a todo el ancho y botones abajo.
            // Ancho (4×2): carátula a la izquierda y texto a su lado.
            val compact = rect.width() < rect.height() * 1.7f
            val pad = if (compact) minOf(rect.width(), rect.height()) * 0.08f else rect.height() * 0.1f
            // En compacto todo va centrado; la carátula, lo más grande que quepa sin quitarle lugar al texto
            // Alto (2×3): carátula más grande, que ocupe el espacio que antes quedaba vacío
            val tall = compact && rect.height() > rect.width() * 1.3f
            val cs = if (compact) minOf(rect.height() * (if (tall) 0.48f else 0.36f), rect.width() - pad * 2) else rect.height() * 0.46f
            val cl = if (compact) rect.centerX() - cs / 2 else rect.left + pad
            val cover = RectF(cl, rect.top + pad, cl + cs, rect.top + pad + cs)
            val cr = cs * 0.28f
            val coverPath = Path().apply { addRoundRect(cover, cr, cr, Path.Direction.CW) }
            // Carátula (recortada al centro) o un degradado si no hay
            c.save(); c.clipPath(coverPath)
            val art = if (track != null) NowPlaying.currentArt(ctx) else null
            if (art != null && !art.isRecycled) {
                val k = maxOf(cs / art.width, cs / art.height)
                val dw = art.width * k; val dh = art.height * k
                c.drawBitmap(art, null, RectF(cover.centerX() - dw / 2, cover.centerY() - dh / 2, cover.centerX() + dw / 2, cover.centerY() + dh / 2),
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            } else {
                p.shader = android.graphics.RadialGradient(cover.left + cs * 0.7f, cover.top + cs * 0.3f, cs,
                    intArrayOf(0xFFFFB86B.toInt(), 0xFFE0455F.toInt(), 0xFF4A1F6B.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
                c.drawRect(cover, p); p.shader = null
            }
            // El cristal encima de la carátula: reflejo curvo arriba
            p.shader = LinearGradient(0f, cover.top, 0f, cover.top + cs * 0.5f, Color.argb(95, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawOval(RectF(cover.left - cs * 0.15f, cover.top - cs * 0.35f, cover.right + cs * 0.1f, cover.top + cs * 0.42f), p)
            p.shader = null
            if (lv.chroma > 0) {
                val dx = maxOf(1f, cs * lv.cx * 3f)
                p.style = Paint.Style.STROKE; p.strokeWidth = dx * 2
                p.color = ColorUtils.setAlphaComponent(LiquidGlass.MAGENTA, lv.chroma); c.save(); c.translate(dx, 0f); c.drawPath(coverPath, p); c.restore()
                p.color = ColorUtils.setAlphaComponent(LiquidGlass.CYAN, lv.chroma); c.save(); c.translate(-dx, 0f); c.drawPath(coverPath, p); c.restore()
                p.style = Paint.Style.FILL
            }
            c.restore()
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, cs * 0.02f); p.color = Color.argb(minOf(255, lv.rim), 255, 255, 255)
            c.drawPath(coverPath, p); p.style = Paint.Style.FILL
            // Título, artista y el avance como tubo de líquido
            val tx = if (compact) rect.centerX() else cover.right + pad * 0.9f
            val tw = if (compact) rect.width() - pad * 2 else rect.right - pad - tx
            val t1 = track?.first ?: Player.idleText(ctx).first
            val t2 = track?.second ?: Player.idleText(ctx).second
            // Título grande (se achica solo si no cabe) y artista en blanco casi pleno, los dos con sombra
            val fs = if (compact) minOf(rect.height() * 0.075f, rect.width() * 0.11f) else cs * 0.3f
            val title = textPaint(ctx, DsR.font.inter_semibold, fs)
            Kit.fit(title, t1, fs, tw, fs * 0.75f)
            val artist = textPaint(ctx, DsR.font.inter_medium, fs * 0.74f, Color.argb(240, 255, 255, 255))
            if (compact) { title.textAlign = Paint.Align.CENTER; artist.textAlign = Paint.Align.CENTER }
            val shadow = Color.argb(200, 0, 0, 20)
            title.setShadowLayer(fs * 0.2f, 0f, fs * 0.05f, shadow)
            artist.setShadowLayer(fs * 0.2f, 0f, fs * 0.05f, shadow)
            // En alto, el bloque de texto se centra entre la carátula y los botones (sin hueco abajo)
            val third0 = rect.width() / 3f
            val ph0 = minOf(rect.height() * 0.19f, third0 * 0.78f)
            val block = fs * (1.25f + 1.05f + 0.55f) + rect.height() * 0.045f
            val free = (rect.bottom - pad - ph0) - cover.bottom - block
            val shift = if (tall && free > 0f) free * 0.45f else 0f
            val titleY = if (compact) cover.bottom + shift + fs * 1.25f else cover.top + cs * 0.32f
            val artistY = if (compact) titleY + fs * 1.05f else cover.top + cs * 0.6f
            c.drawText(Kit.ellipsize(title, t1, tw), tx, titleY, title)
            c.drawText(Kit.ellipsize(artist, t2, tw), tx, artistY, artist)
            val th = if (compact) rect.height() * 0.045f else cs * 0.16f
            val tube = if (compact) RectF(rect.left + pad, artistY + fs * 0.55f, rect.right - pad, artistY + fs * 0.55f + th)
                else RectF(tx, cover.bottom - th * 1.4f, rect.right - pad, cover.bottom - th * 0.4f)
            p.color = Color.argb(40, 255, 255, 255); c.drawRoundRect(tube, th, th, p)
            val prog = NowPlaying.currentProgress(ctx)
            if (prog > 0f) {
                // (antes el líquido salía casi invisible: el alfa del pincel apagaba el degradado)
                p.color = Color.WHITE
                val fill = RectF(tube.left, tube.top, tube.left + maxOf(tube.height(), tube.width() * prog), tube.bottom)
                // El líquido toma el color de la carátula (el tono con más color); sin carátula o en blanco y negro, plateado hielo
                val acc = art?.let { if (it.isRecycled) null else Player.coverAccent(it, false) } ?: 0xFFB9D4EC.toInt()
                p.shader = LinearGradient(0f, tube.top, 0f, tube.bottom, intArrayOf(ColorUtils.blendARGB(acc, Color.WHITE, 0.55f), acc,
                    ColorUtils.blendARGB(acc, Color.BLACK, 0.35f)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(fill, th, th, p); p.shader = null
                LiquidGlass.drop(c, fill.right - th * 0.4f, tube.centerY(), th * 0.46f)
            }
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, th * 0.1f); p.color = Color.argb(150, 255, 255, 255)
            c.drawRoundRect(tube, th, th, p); p.style = Paint.Style.FILL
            // Botones de vidrio, uno en el centro de cada tercio (las zonas táctiles son esos tercios)
            val third = rect.width() / 3f
            // Alto del botón limitado por su tercio: en un widget angosto no queda un óvalo parado
            val ph = if (compact) minOf(rect.height() * 0.19f, third * 0.78f) else minOf(rect.height() * 0.27f, third * 0.7f)
            val cyB = if (compact) rect.bottom - pad - ph / 2 else rect.top + rect.height() * 0.77f
            for (i in 0..2) {
                val bx = rect.left + rect.width() * (i + 0.5f) / 3f
                // Nunca más anchos que su tercio: en el tamaño chico no se montan unos sobre otros
                val pw = minOf(if (i == 1) ph * 1.6f else ph * 1.2f, third * (if (i == 1) 0.9f else 0.82f))
                val pr = RectF(bx - pw / 2, cyB - ph / 2, bx + pw / 2, cyB + ph / 2)
                LiquidGlass.body(c, pr, ph / 2, LiquidGlass.ink(ctx), lv)
                p.color = Color.WHITE; p.style = Paint.Style.FILL
                val s = ph * 0.22f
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
            val ms = minOf(rect.width(), rect.height())
            if (lv.drops && !compact) LiquidGlass.drop(c, rect.right - ms * 0.13f, rect.top + ms * 0.15f, ms * 0.04f)
            return out
        }
    }
}

// ---------------------------------------------------------------------------- Accesos en gotas

/**
 * Apps de tu lista, cada una dentro de una gota de vidrio. Al estirarlo caben más: hasta 6 por
 * fila y hasta 3 filas (18 apps). Una gota vacía («+») abre directamente el selector de apps.
 */
class DropsDockWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        MyWidgets.claim(ctx, "drops", id)
        val sz = Kit.size(ctx, mgr, id, 280, 80)
        val v = RemoteViews(ctx.packageName, R.layout.widget_glass_grid)
        val pm = ctx.packageManager
        val (cols, rows) = grid(sz)
        // Con apps propias, esas; si no, las de «Mis apps» en su lugar de siempre
        val own = AppSets.own(ctx, "drops", id)?.apps
        val apps = (0 until cols * rows).map { s -> (if (own != null) own.getOrNull(s).orEmpty() else Prefs.app(ctx, s, 0)).takeIf { it.isNotBlank() && pm.getLaunchIntentForPackage(it) != null } }
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, apps, cols, rows, AppSets.own(ctx, "drops", id)?.icons == "mono"))
        for (r in 0 until 4) v.setViewVisibility(ROWS[r], if (r < rows) View.VISIBLE else View.GONE)
        for (k in 0 until 24) {
            val r = k / 6; val c = k % 6
            if (r >= rows) continue
            if (c >= cols) { v.setViewVisibility(CELLS[k], View.GONE); continue }
            v.setViewVisibility(CELLS[k], View.VISIBLE)
            val i = r * cols + c
            val pkg = apps[i]
            val pi = pkg?.let { pm.getLaunchIntentForPackage(it)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                ?.let { PendingIntent.getActivity(ctx, 2000 + i + (id % 50) * 20, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
                ?: Kit.openApp(ctx, 3000 + i + (id % 50) * 20) { if (own != null) putExtra("ficha", "drops").putExtra("lookCopy", id) else putExtra("pickApp", i) }
            v.setOnClickPendingIntent(CELLS[k], pi)
            v.setContentDescription(CELLS[k], pkg?.let { Badges.name(ctx, it) } ?: I18n.tr(ctx, "Agregar app"))
        }
        Kit.push(mgr, id, v)
    }

    companion object {
        private val ROWS = intArrayOf(R.id.gr0, R.id.gr1, R.id.gr2, R.id.gr3)
        private val CELLS = intArrayOf(R.id.g0, R.id.g1, R.id.g2, R.id.g3, R.id.g4, R.id.g5, R.id.g6, R.id.g7, R.id.g8,
            R.id.g9, R.id.g10, R.id.g11, R.id.g12, R.id.g13, R.id.g14, R.id.g15, R.id.g16, R.id.g17,
            R.id.g18, R.id.g19, R.id.g20, R.id.g21, R.id.g22, R.id.g23)

        fun updateAll(ctx: Context) = Kit.update(ctx, DropsDockWidget::class.java)

        /**
         * Columnas y filas según el tamaño: una gota cada ~70 dp (2 a 6 por fila, 1 a 4 filas),
         * así un widget angosto y alto tiene 2 columnas de gotas grandes y no 4 diminutas.
         * Como mucho 20 apps (los lugares de la lista).
         */
        private fun grid(sz: Kit.Size): Pair<Int, Int> {
            val cols = kotlin.math.round((sz.wDp - 12) / 70f).toInt().coerceIn(2, 6)
            var rows = kotlin.math.round((sz.hDp - 8) / 74f).toInt().coerceIn(1, 4)
            while (cols * rows > Prefs.GROUP_SLOTS) rows--
            return cols to rows
        }

        /** Cómo queda con esas apps, para las vistas previas. */
        fun picture(ctx: Context, sz: Kit.Size, apps: List<String>, mono: Boolean = false): Bitmap {
            val (cols, rows) = grid(sz); return draw(ctx, sz, List(cols * rows) { apps.getOrNull(it) }, cols, rows, mono)
        }

        private fun draw(ctx: Context, sz: Kit.Size, apps: List<String?>, cols: Int, rows: Int, mono: Boolean = false): Bitmap {
            val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dpx(sz))
            val lv = LiquidGlass.level(ctx)
            val cw = rect.width() / cols; val ch = rect.height() / rows
            val rad = minOf(cw * 0.36f, ch * 0.36f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            apps.forEachIndexed { i, pkg ->
                val cx = rect.left + cw * (i % cols + 0.5f); val cy = rect.top + ch * (i / cols + 0.5f)
                val circle = Path().apply { addCircle(cx, cy, rad, Path.Direction.CW) }
                val white = if (mono && pkg != null) Graphics.monoIcon(ctx, pkg, Color.WHITE, (rad * 1.1f).toInt().coerceIn(24, 220)) else null
                val icon = white ?: pkg?.let { try { ctx.packageManager.getApplicationIcon(it).toBitmap((rad * 2).toInt(), (rad * 2).toInt()) } catch (e: Exception) { null } }
                if (white != null) {
                    val s = rad * 0.6f; c.drawBitmap(white, null, RectF(cx - s, cy - s, cx + s, cy + s), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
                } else if (icon != null) {
                    c.save(); c.clipPath(circle)
                    c.drawBitmap(icon, null, RectF(cx - rad, cy - rad, cx + rad, cy + rad), Paint(Paint.FILTER_BITMAP_FLAG))
                    c.restore()
                } else {
                    p.style = Paint.Style.STROKE; p.strokeWidth = rad * 0.1f; p.strokeCap = Paint.Cap.ROUND; p.color = Color.argb(220, 255, 255, 255)
                    c.drawLine(cx - rad * 0.32f, cy, cx + rad * 0.32f, cy, p); c.drawLine(cx, cy - rad * 0.32f, cx, cy + rad * 0.32f, p)
                    p.style = Paint.Style.FILL
                }
                LiquidGlass.lens(c, cx, cy, rad, lv, fill = if (icon != null && white == null) 8 else 34)
                if (pkg != null) Badges.on(ctx, c, RectF(cx - rad, cy - rad, cx + rad, cy + rad), pkg, dpx(sz))
            }
            return out
        }
    }
}
