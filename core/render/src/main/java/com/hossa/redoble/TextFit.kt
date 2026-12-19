package com.hossa.redoble

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils

/** Texto dibujado en los widgets: medir, achicar, cortar, partir en líneas, píldoras y horas. */
object TextFit {
    fun font(ctx: Context, id: Int): Typeface? = try { ResourcesCompat.getFont(ctx, id) } catch (e: Exception) { null }

    /** Achica el texto hasta que quepa en [maxW]. */
    fun fit(p: Paint, text: String, size: Float, maxW: Float, min: Float = 8f): Float {
        p.textSize = size
        while (p.textSize > min && p.measureText(text) > maxW) p.textSize -= 1f
        return p.textSize
    }


    /** Corta el texto con «…» para que quepa. */
    fun ellipsize(p: Paint, text: String, maxW: Float): String {
        if (p.measureText(text) <= maxW) return text
        var t = text
        while (t.length > 1 && p.measureText("$t…") > maxW) t = t.dropLast(1)
        return t.trimEnd() + "…"
    }


    /** Parte un texto en líneas que quepan en [maxW] (máximo [lines]; la última con «…» si sobra). */
    fun wrap(p: Paint, text: String, maxW: Float, lines: Int): List<String> {
        val words = text.split(" ").filter { it.isNotEmpty() }
        val out = ArrayList<String>(); var cur = ""; var i = 0
        while (i < words.size && out.size < lines) {
            val tryLine = if (cur.isEmpty()) words[i] else "$cur ${words[i]}"
            if (cur.isEmpty() || p.measureText(tryLine) <= maxW) { cur = tryLine; i++ }
            else { out.add(cur); cur = "" }
        }
        if (out.size < lines && cur.isNotEmpty()) { out.add(cur); cur = "" }
        if ((i < words.size || cur.isNotEmpty()) && out.isNotEmpty()) {
            var l = out.last()
            while (l.isNotEmpty() && p.measureText("$l…") > maxW) l = l.dropLast(1)
            out[out.size - 1] = l.trimEnd() + "…"
        }
        return out.map { ellipsize(p, it, maxW) }
    }

    /** Píldora con texto (botones dibujados). [filled]: rellena con el acento. */
    fun pill(c: Canvas, r: RectF, text: String, tf: Typeface?, color: Int, textColor: Int, filled: Boolean, size: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rad = r.height() / 2f
        if (filled) { p.color = color; c.drawRoundRect(r, rad, rad, p) }
        else {
            p.color = ColorUtils.setAlphaComponent(color, 36); c.drawRoundRect(r, rad, rad, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, r.height() / 22f)
            p.color = ColorUtils.setAlphaComponent(color, 150); c.drawRoundRect(r, rad, rad, p)
        }
        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; this.color = textColor; textAlign = Paint.Align.CENTER; letterSpacing = 0.06f }
        fit(t, text, size, r.width() * 0.86f)
        val fm = t.fontMetrics
        c.drawText(text, r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2f, t)
    }


    /** Texto con el color de contraste para ir encima del acento. */
    fun onAccent(accent: Int) = if (ColorUtils.calculateLuminance(accent) > 0.45) Color.parseColor("#14110E") else Color.WHITE

    /** Hora y minutos con el formato del teléfono (12 o 24 h), sin «a. m.». */
    fun hm(ctx: Context, t: Long = System.currentTimeMillis()): String {
        val f = if (android.text.format.DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm"
        return java.text.SimpleDateFormat(f, java.util.Locale.US).format(java.util.Date(t))
    }


    /** "1 h 24 min" o "38 min". */
    fun dur(ctx: Context, minutes: Int): String {
        val m = minutes.coerceAtLeast(0)
        return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
    }
}
