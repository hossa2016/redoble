package com.hossa.redoble

import com.hossa.redoble.designsystem.R as DsR

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import java.util.Locale
import kotlin.math.ceil

/**
 * Dibuja textos como imagen con la letra de cada tema.
 * HyperOS ignora las fuentes propias dentro de los widgets, así que la única
 * forma de que se vean las letras del diseño es entregarlas ya dibujadas.
 */
object TextArt {

    /** Letras y medidas de cada familia de tema (las mismas del layout). */
    class Spec(
        val time: Int, val colon: Int, val body: Int, val med: Int, val semi: Int, val title: Int, val label: Int,
        val tsize: Float, val dsize: Float, val wsize: Float, val tomsize: Float, val lsize: Float,
        val tls: Float, val lls: Float, val tspace: Float,
        val caps: Boolean, val shadow: Boolean, val glow: Int = 0,
    )

    private val SPECS = mapOf(
        "rock" to Spec(DsR.font.barlow_condensed_extralight, DsR.font.barlow_condensed_light, DsR.font.barlow_condensed_regular,
            DsR.font.barlow_condensed_medium, DsR.font.barlow_condensed_semibold, DsR.font.anton_regular, DsR.font.barlow_condensed_regular,
            64f, 17f, 16f, 14f, 13f, 0.06f, 0f, 0f, caps = false, shadow = true),
        "cristal" to Spec(DsR.font.jakarta_light, DsR.font.jakarta_light, DsR.font.jakarta_regular, DsR.font.jakarta_semibold,
            DsR.font.jakarta_bold, DsR.font.jakarta_bold, DsR.font.jakarta_semibold,
            76f, 15f, 15f, 13f, 12f, 0.04f, 0f, -0.03f, caps = false, shadow = true),
        "claro" to Spec(DsR.font.intertight_extralight, DsR.font.intertight_extralight, DsR.font.inter_regular, DsR.font.inter_medium,
            DsR.font.inter_semibold, DsR.font.inter_semibold, DsR.font.inter_medium,
            76f, 14f, 15f, 13f, 12f, 0.2f, 0f, -0.04f, caps = false, shadow = true),
        "neon" to Spec(DsR.font.orbitron_medium, DsR.font.orbitron_medium, DsR.font.rajdhani_medium, DsR.font.rajdhani_semibold,
            DsR.font.rajdhani_semibold, DsR.font.orbitron_bold, DsR.font.rajdhani_semibold,
            54f, 15f, 16f, 14f, 12f, 0.25f, 0.1f, 0f, caps = true, shadow = false, glow = Color.parseColor("#3DF2FF")),
        "lujo" to Spec(DsR.font.cormorant_light, DsR.font.cormorant_light, DsR.font.cormorant_italic, DsR.font.montserrat_medium,
            DsR.font.cormorant_medium, DsR.font.montserrat_medium, DsR.font.montserrat_medium,
            80f, 12f, 18f, 12f, 12f, 0.22f, 0.12f, 0f, caps = true, shadow = true),
    )

    /** «Taller de Afiches»: letra elegida por el usuario para títulos y textos (0 = la del tema). */
    @Volatile var fontOverride: Int = 0

    fun spec(family: String): Spec {
        val b = SPECS[family] ?: SPECS.getValue("rock")
        val f = fontOverride
        if (f == 0) return b
        return Spec(b.time, b.colon, f, f, f, f, b.label, b.tsize, b.dsize, b.wsize, b.tomsize, b.lsize,
            b.tls, b.lls, b.tspace, b.caps, b.shadow, b.glow)
    }

    /** Letra elegida para una parte en el editor visual ("tema" = la normal, con el Taller si hay). */
    fun specFor(family: String, fontName: String): Spec {
        val f = WORKSHOP_FONTS.firstOrNull { it.first == fontName }?.second ?: 0
        if (f == 0) return spec(family)
        val b = SPECS[family] ?: SPECS.getValue("rock")
        return Spec(f, f, f, f, f, f, f, b.tsize, b.dsize, b.wsize, b.tomsize, b.lsize,
            b.tls, b.lls, b.tspace, b.caps, b.shadow, b.glow)
    }

    /** Agranda o achica una imagen ya dibujada (para el clima con ícono). */
    fun scaled(b: Bitmap, k: Float): Bitmap = if (k == 1f) b else
        Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true)

    /** Letras disponibles en el Taller de Afiches. */
    val WORKSHOP_FONTS = listOf("tema" to 0, "Anton" to DsR.font.anton_regular, "Orbitron" to DsR.font.orbitron_medium,
        "Rajdhani" to DsR.font.rajdhani_semibold, "Jakarta" to DsR.font.jakarta_semibold, "Cormorant" to DsR.font.cormorant_medium,
        "Montserrat" to DsR.font.montserrat_medium, "Barlow" to DsR.font.barlow_condensed_medium)

    private val faces = java.util.concurrent.ConcurrentHashMap<Int, Typeface>()
    private fun face(ctx: Context, id: Int): Typeface = faces.getOrPut(id) {
        try { ResourcesCompat.getFont(ctx, id) } catch (e: Exception) { null } ?: Typeface.DEFAULT
    }

    private val es = Locale("es", "CO")

    /** Un texto en una sola línea, recortado con "…" si pasa de [maxWidthPx]. */
    fun render(
        ctx: Context, text: String, font: Int, sp: Float, color: Int,
        spacing: Float = 0f, caps: Boolean = false, shadow: Boolean = false, glow: Int = 0,
        maxWidthPx: Int = 0, translate: Boolean = true, firm: Boolean = false,
    ): Bitmap {
        val text = if (translate) I18n.tr(ctx, text) else text
        var t: CharSequence = if (caps) text.uppercase(I18n.locale(ctx)) else text
        val pad = pad(ctx, shadow, glow)
        var p = paint(ctx, font, sp, color, spacing, shadow, glow)
        // Si no cabe, primero se achica (hasta 72 %); solo después se corta con "…"
        if (maxWidthPx > 0) {
            var size = sp
            while (p.measureText(t.toString()) + pad * 2 > maxWidthPx && size > sp * 0.72f) {
                size -= 0.5f
                p = paint(ctx, font, size, color, spacing, shadow, glow)
            }
        }
        if (maxWidthPx > 0 && p.measureText(t.toString()) + pad * 2 > maxWidthPx) {
            t = TextUtils.ellipsize(t, p, (maxWidthPx - pad * 2).toFloat().coerceAtLeast(1f), TextUtils.TruncateAt.END)
        }
        // Alto ajustado a las letras (no al espacio reservado de la fuente), así las
        // líneas quedan juntas como un bloque. Se toma al menos la altura de mayúscula.
        val (top, bottom) = vBounds(p, t.toString())
        val (pt, pb) = vPad(ctx, shadow, glow)
        val w = ceil(p.measureText(t.toString())).toInt() + pad * 2
        val h = (bottom - top) + pt + pb
        val bmp = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        // [firm]: además, una sombra ceñida a cada letra, para que se lea sobre un fondo casi blanco (llamas, luces)
        if (firm && shadow && androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.4) {
            val d = ctx.resources.displayMetrics.density
            val q = TextPaint(p).apply { setShadowLayer(2.2f * d, 0f, 0.4f * d, Color.parseColor("#E6000000")) }
            repeat(2) { c.drawText(t.toString(), pad.toFloat(), (pt - top).toFloat(), q) }
        }
        c.drawText(t.toString(), pad.toFloat(), (pt - top).toFloat(), p)
        return bmp
    }

    /**
     * Tamaño común para varios textos que van en fila (los nombres de las apps):
     * el que necesita el más largo para caber, así todos quedan del mismo tamaño.
     * Nunca baja del 72 % (igual que [render]).
     */
    fun commonSize(
        ctx: Context, texts: List<String>, font: Int, sp: Float, spacing: Float = 0f,
        caps: Boolean = false, shadow: Boolean = false, glow: Int = 0, maxWidthPx: Int,
    ): Float {
        if (maxWidthPx <= 0 || texts.isEmpty()) return sp
        val pad = pad(ctx, shadow, glow)
        var size = sp
        texts.forEach { raw ->
            val t = if (caps) raw.uppercase(es) else raw
            var p = paint(ctx, font, size, Color.WHITE, spacing, shadow, glow)
            while (p.measureText(t) + pad * 2 > maxWidthPx && size > sp * 0.72f) {
                size -= 0.5f
                p = paint(ctx, font, size, Color.WHITE, spacing, shadow, glow)
            }
        }
        return size
    }

    /** La hora "8:15" con los dos puntos en otro color (y otra letra si aplica). */
    fun clock(ctx: Context, hh: String, mm: String, s: Spec, sp: Float, color: Int, colonColor: Int): Bitmap {
        val main = paint(ctx, s.time, sp, color, s.tspace, s.shadow, s.glow)
        val col = paint(ctx, s.colon, sp, colonColor, 0f, s.shadow, s.glow)
        val pad = pad(ctx, s.shadow, s.glow)
        val wH = main.measureText(hh); val wC = col.measureText(":"); val wM = main.measureText(mm)
        val (top, bottom) = vBounds(main, "0123456789")
        val (pt, pb) = vPad(ctx, s.shadow, s.glow)
        val w = ceil(wH + wC + wM).toInt() + pad * 2
        val h = (bottom - top) + pt + pb
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val base = (pt - top).toFloat()
        c.drawText(hh, pad.toFloat(), base, main)
        c.drawText(":", pad + wH, base, col)
        c.drawText(mm, pad + wH + wC, base, main)
        return bmp
    }

    /**
     * Clima con ícono: Cristal = ícono + temperatura grande + descripción al lado;
     * Claro = ícono pequeño + texto en una línea (con "Mañana" incluido).
     */
    fun weather(ctx: Context, code: Int, temp: Int, desc: String, extra: String, s: Spec,
                big: Boolean, color: Int, dim: Int, accent: Int, maxWidthPx: Int): Bitmap {
        val d = ctx.resources.displayMetrics.density
        val iconPx = ((if (big) 30f else if (extra.isNotBlank()) 24f else 18f) * d).toInt()
        val icon = icon(code, iconPx, color, accent)
        val gap = (if (big) 10f else 7f) * d
        // La sombra agranda el margen de cada texto: se descuenta para que todo quede donde estaba
        val ex = if (big) (pad(ctx, true, 0) - pad(ctx, false, 0)).toFloat() else 0f
        val parts = ArrayList<Bitmap>()
        if (big) {
            parts += render(ctx, "$temp°", s.time, 34f, color, -0.02f, shadow = true, firm = true)
            val sub = if (extra.isBlank()) desc else "$desc\n$extra"
            parts += twoLines(ctx, sub, s.med, s.body, 13f, 11f, color, dim,
                (maxWidthPx - iconPx - gap * 2 + ex * 3 - parts[0].width).toInt().coerceAtLeast(40), shadow = true)
        } else {
            val avail = (maxWidthPx - iconPx - gap).toInt().coerceAtLeast(40)
            val one = if (extra.isBlank()) "$desc, $temp°" else "$desc, $temp° · ${extra.replace(":", "")}"
            val fits = paint(ctx, s.med, s.wsize, color, 0f, false, 0).measureText(one) + pad(ctx, false, 0) * 2 <= avail
            parts += if (extra.isBlank() || fits) render(ctx, one, s.med, s.wsize, color, maxWidthPx = avail)
                else twoLines(ctx, "$desc, $temp°\n$extra", s.med, s.body, s.wsize, s.tomsize, color, dim, avail)
        }
        val w = (iconPx + gap * parts.size - ex * (2 * parts.size - 1) + parts.sumOf { it.width }).toInt()
        val h = maxOf(iconPx, parts.maxOf { it.height })
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        if (big && androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.4) {
            val off = IntArray(2)
            val dark = icon.extractAlpha(android.graphics.Paint().apply { maskFilter = android.graphics.BlurMaskFilter(2.2f * d, android.graphics.BlurMaskFilter.Blur.NORMAL) }, off)
            c.drawBitmap(dark, off[0].toFloat(), (h - iconPx) / 2f + off[1] + 0.4f * d, android.graphics.Paint().apply { this.color = Color.parseColor("#B3000000") })
        }
        c.drawBitmap(icon, 0f, (h - iconPx) / 2f, null)
        var x = iconPx + gap - ex
        for (b in parts) { c.drawBitmap(b, x, (h - b.height) / 2f, null); x += b.width + gap - ex * 2 }
        return out
    }

    private fun twoLines(ctx: Context, text: String, f1: Int, f2: Int, s1: Float, s2: Float, c1: Int, c2: Int, maxW: Int,
                         shadow: Boolean = false): Bitmap {
        val lines = text.split("\n")
        val a = render(ctx, lines[0], f1, s1, c1, shadow = shadow, maxWidthPx = maxW, firm = shadow)
        if (lines.size < 2) return a
        val b = render(ctx, lines[1], f2, s2, c2, shadow = shadow, maxWidthPx = maxW, firm = shadow)
        // Con sombra, los márgenes de las dos líneas se montan: la separación de las letras no cambia
        val y = a.height - if (shadow) vPad(ctx, true, 0).let { it.first + it.second } - vPad(ctx, false, 0).let { it.first + it.second } else 0
        val out = Bitmap.createBitmap(maxOf(a.width, b.width), y + b.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawBitmap(a, 0f, 0f, null); drawBitmap(b, 0f, y.toFloat(), null) }
        return out
    }

    /** Íconos de clima dibujados (sol, nube, lluvia, tormenta, niebla). */
    fun icon(code: Int, px: Int, color: Int, accent: Int): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE; strokeWidth = px / 14f; strokeCap = android.graphics.Paint.Cap.ROUND
            this.color = color
        }
        val f = px.toFloat()
        fun sun(cx: Float, cy: Float, r: Float) {
            p.color = accent
            c.drawCircle(cx, cy, r, p)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                c.drawLine(cx + (r * 1.45f * Math.cos(a)).toFloat(), cy + (r * 1.45f * Math.sin(a)).toFloat(),
                    cx + (r * 1.85f * Math.cos(a)).toFloat(), cy + (r * 1.85f * Math.sin(a)).toFloat(), p)
            }
            p.color = color
        }
        fun cloud(y: Float) {
            val path = android.graphics.Path().apply {
                moveTo(f * 0.22f, y)
                lineTo(f * 0.78f, y)
                arcTo(android.graphics.RectF(f * 0.62f, y - f * 0.30f, f * 0.94f, y), 90f, -180f)
                arcTo(android.graphics.RectF(f * 0.32f, y - f * 0.46f, f * 0.74f, y - f * 0.06f), -10f, -150f)
                arcTo(android.graphics.RectF(f * 0.06f, y - f * 0.28f, f * 0.38f, y), -90f, -180f)
                close()
            }
            c.drawPath(path, p)
        }
        when (code) {
            0 -> sun(f / 2, f / 2, f * 0.2f)
            1, 2 -> { sun(f * 0.34f, f * 0.32f, f * 0.13f); cloud(f * 0.82f) }
            45, 48 -> for (i in 0..2) c.drawLine(f * 0.15f, f * (0.35f + i * 0.17f), f * 0.85f, f * (0.35f + i * 0.17f), p)
            in 51..67, in 80..82 -> {
                cloud(f * 0.62f)
                p.color = accent
                for (i in 0..2) c.drawLine(f * (0.32f + i * 0.18f), f * 0.74f, f * (0.27f + i * 0.18f), f * 0.92f, p)
            }
            in 95..99 -> {
                cloud(f * 0.62f)
                p.color = accent; p.style = android.graphics.Paint.Style.FILL
                c.drawPath(android.graphics.Path().apply {
                    moveTo(f * 0.54f, f * 0.64f); lineTo(f * 0.40f, f * 0.82f); lineTo(f * 0.50f, f * 0.82f)
                    lineTo(f * 0.44f, f * 0.98f); lineTo(f * 0.62f, f * 0.76f); lineTo(f * 0.52f, f * 0.76f); close()
                }, p)
            }
            else -> cloud(f * 0.75f)
        }
        return b
    }

    /** Ancho (px) que ocupa un texto con esa letra y tamaño, como lo dibujaría el widget. */
    fun widthOf(ctx: Context, text: String, font: Int, sp: Float, spacing: Float = 0f): Float =
        paint(ctx, font, sp, 0, spacing, false, 0).measureText(text)

    private fun paint(ctx: Context, font: Int, sp: Float, color: Int, spacing: Float, shadow: Boolean, glow: Int) =
        TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = face(ctx, font)
            // Respeta la letra grande del sistema (como antes); si un texto no cabe, se achica solo
            val dm = ctx.resources.displayMetrics
            textSize = sp * dm.density * minOf(ctx.resources.configuration.fontScale, 1.6f)
            this.color = color
            letterSpacing = spacing
            if (font == DsR.font.cormorant_light || font == DsR.font.cormorant_medium || font == DsR.font.cormorant_italic)
                fontFeatureSettings = "'lnum'"
            val d = ctx.resources.displayMetrics.density
            when {
                glow != 0 -> setShadowLayer(14f * d, 0f, 0f, glow)
                // Sombra solo bajo letras claras (bajo letras oscuras ensuciaba)
                shadow && androidx.core.graphics.ColorUtils.calculateLuminance(color) > 0.4 ->
                    setShadowLayer(6f * d, 0f, 2f * d, Color.parseColor("#B3000000"))
            }
        }

    /** Parte de arriba y de abajo real de las letras (mínimo, la altura de una mayúscula con acento). */
    private fun vBounds(p: TextPaint, text: String): Pair<Int, Int> {
        val r = android.graphics.Rect()
        p.getTextBounds(text, 0, text.length, r)
        val ref = android.graphics.Rect()
        p.getTextBounds("HÁ", 0, 2, ref)
        return Pair(minOf(r.top, ref.top), maxOf(r.bottom, 0))
    }

    /** Margen vertical: lo justo para la sombra (más abajo, porque cae hacia abajo) o el brillo. */
    private fun vPad(ctx: Context, shadow: Boolean, glow: Int): Pair<Int, Int> {
        val d = ctx.resources.displayMetrics.density
        return when {
            glow != 0 -> Pair((12 * d).toInt(), (12 * d).toInt())
            shadow -> Pair((2 * d).toInt(), (6 * d).toInt())
            else -> Pair((1 * d).toInt(), (2 * d).toInt())
        }
    }

    private fun pad(ctx: Context, shadow: Boolean, glow: Int): Int {
        val d = ctx.resources.displayMetrics.density
        return ((if (glow != 0) 16f else if (shadow) 7f else 2f) * d).toInt()
    }
}
