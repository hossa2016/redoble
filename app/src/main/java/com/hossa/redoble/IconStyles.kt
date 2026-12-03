package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.core.graphics.ColorUtils

/**
 * Estilos de íconos: 0 Silueta, 1 Color original, 2 Tinte (silueta del acento),
 * 3 Cristal (color con brillo de vidrio), 4 Neón (silueta del acento que brilla).
 * También dibuja los íconos con placa para el tema del teléfono (.mtz).
 */
object IconStyles {
    val NAMES = listOf("Silueta", "Color original", "Tinte", "Cristal", "Neón")
    fun name(mode: Int) = NAMES.getOrElse(mode) { NAMES[0] }

    private val cache = android.util.LruCache<String, Bitmap>(40)

    /** Ícono de una app con el estilo [mode] (también para las muestras del selector). */
    fun render(ctx: Context, pkg: String, mode: Int, monoSizePx: Int, colorSizePx: Int, mono: Int): Bitmap? = when (mode) {
        1 -> Graphics.colorIcon(ctx, pkg, colorSizePx)
        2 -> Graphics.monoIcon(ctx, pkg, accent(ctx), monoSizePx)
        3 -> Graphics.colorIcon(ctx, pkg, colorSizePx)?.let { glass(it) }
        4 -> Graphics.monoIcon(ctx, pkg, accent(ctx), monoSizePx)?.let { glow(it, accent(ctx)) }
        else -> Graphics.monoIcon(ctx, pkg, mono, monoSizePx)
    }
    fun clear() = cache.evictAll()

    fun accent(ctx: Context): Int = try {
        val th = Themes.widget(ctx)
        if (th.light) ColorUtils.blendARGB(th.accent(ctx), Color.BLACK, 0.1f) else th.accent(ctx)
    } catch (e: Exception) { Color.parseColor("#F2B66B") }

    /** Ícono a color con un brillo de vidrio arriba y un aro fino. */
    fun glass(src: Bitmap): Bitmap {
        val key = "g${System.identityHashCode(src)}"
        cache.get(key)?.let { return it }
        val s = src.width
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // Un poco menos saturado: se ve como detrás de un vidrio
        val cm = android.graphics.ColorMatrix().apply { setSaturation(0.82f) }
        p.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
        c.drawBitmap(src, 0f, 0f, p); p.colorFilter = null
        val layer = c.saveLayer(0f, 0f, s.toFloat(), s.toFloat(), null)
        p.shader = LinearGradient(0f, 0f, 0f, s * 0.6f, Color.argb(120, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawOval(RectF(s * 0.08f, -s * 0.25f, s * 0.92f, s * 0.52f), p); p.shader = null
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        c.drawBitmap(src, 0f, 0f, p); p.xfermode = null
        c.restoreToCount(layer)
        p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.025f; p.color = Color.argb(110, 255, 255, 255)
        c.drawCircle(s / 2f, s / 2f, s / 2f - p.strokeWidth, p)
        cache.put(key, out)
        return out
    }

    /** Silueta con resplandor (neón). */
    fun glow(src: Bitmap, color: Int): Bitmap {
        val key = "n${System.identityHashCode(src)}@$color"
        cache.get(key)?.let { return it }
        val s = src.width
        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val inner = s * 0.78f; val off = (s - inner) / 2f
        val dst = RectF(off, off, off + inner, off + inner)
        val alpha = src.extractAlpha()
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.color = ColorUtils.setAlphaComponent(color, 200); maskFilter = BlurMaskFilter(s * 0.08f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawBitmap(alpha, null, dst, p)
        p.maskFilter = null; p.color = Color.WHITE; p.alpha = 255
        c.drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
        cache.put(key, out)
        return out
    }

    /**
     * Ícono completo con placa (cuadrado redondeado), para el tema del teléfono.
     * [mode] es el estilo; [plate] el color del fondo de la placa.
     */
    fun plated(ctx: Context, pkg: String, mode: Int, size: Int = 192): Bitmap? {
        val th = Themes.saved(ctx)
        val acc = accent(ctx)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val S = size.toFloat(); val r = S * 0.3f
        val full = RectF(0f, 0f, S, S)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val base = if (th.light) Color.parseColor("#F1ECE3") else Color.parseColor("#141210")
        if (mode == 1) {
            // Color original: el ícono adaptativo completo, recortado en la placa
            val d = try { ctx.packageManager.getApplicationIcon(pkg) } catch (e: Exception) { return null }
            val layer = c.saveLayer(full, null)
            p.color = Color.WHITE; c.drawRoundRect(full, r, r, p)
            p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            val tmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            if (d is AdaptiveIconDrawable) { d.setBounds(-size / 6, -size / 6, size + size / 6, size + size / 6) } else d.setBounds(0, 0, size, size)
            if (d !is AdaptiveIconDrawable) { val tc = Canvas(tmp); tc.drawColor(base); d.setBounds((S * 0.12f).toInt(), (S * 0.12f).toInt(), (S * 0.88f).toInt(), (S * 0.88f).toInt()); d.draw(tc) }
            else d.draw(Canvas(tmp))
            c.drawBitmap(tmp, 0f, 0f, p); p.xfermode = null
            c.restoreToCount(layer)
            return out
        }
        when (mode) {
            2 -> { p.color = base; c.drawRoundRect(full, r, r, p); p.color = ColorUtils.setAlphaComponent(acc, 46); c.drawRoundRect(full, r, r, p) }
            3 -> {
                p.color = base; c.drawRoundRect(full, r, r, p)
                p.shader = LinearGradient(0f, 0f, S, S, Color.argb(70, 255, 255, 255), Color.argb(14, 255, 255, 255), Shader.TileMode.CLAMP)
                c.drawRoundRect(full, r, r, p); p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = S * 0.02f; p.color = Color.argb(90, 255, 255, 255)
                c.drawRoundRect(RectF(p.strokeWidth, p.strokeWidth, S - p.strokeWidth, S - p.strokeWidth), r, r, p); p.style = Paint.Style.FILL
            }
            4 -> {
                p.color = Color.parseColor("#0B0A12"); c.drawRoundRect(full, r, r, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = S * 0.025f; p.color = ColorUtils.setAlphaComponent(acc, 170)
                c.drawRoundRect(RectF(p.strokeWidth, p.strokeWidth, S - p.strokeWidth, S - p.strokeWidth), r, r, p); p.style = Paint.Style.FILL
            }
            else -> { p.color = Themes.widgetColor(ctx, th); c.drawRoundRect(full, r, r, p) }
        }
        val inner = (S * (if (mode == 3) 0.62f else 0.56f)).toInt()
        val ic: Bitmap = when (mode) {
            2 -> Graphics.monoIcon(ctx, pkg, acc, inner)
            3 -> Graphics.colorIcon(ctx, pkg, inner)
            4 -> Graphics.monoIcon(ctx, pkg, acc, inner)?.let { glow(it, acc) }
            else -> Graphics.monoIcon(ctx, pkg, th.head, inner)
        } ?: return null
        c.drawBitmap(ic, null, RectF((S - inner) / 2f, (S - inner) / 2f, (S + inner) / 2f, (S + inner) / 2f), p)
        return out
    }
}
