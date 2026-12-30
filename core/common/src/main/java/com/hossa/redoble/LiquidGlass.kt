package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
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
import android.graphics.SweepGradient
import androidx.core.graphics.ColorUtils

/**
 * Vidrio líquido marcado (19.11): cinco capas que se dibujan una encima de otra.
 * 1 cuerpo translúcido · 2 bisel grueso · 3 reflejo de color (rosa / cian, como un prisma)
 * · 4 brillo de luz · 5 gotas y lente. Android no deja a un widget desenfocar lo que tiene
 * detrás: el efecto sale de estas capas sobre el fondo nítido.
 *
 * Intensidad (Ajustes › Vidrio líquido): 0 Sutil (lo de antes), 1 Marcado (de fábrica), 2 Extremo.
 */
object LiquidGlass {
    const val MAGENTA = 0xFFFF46BE.toInt()
    const val CYAN = 0xFF28DCFF.toInt()

    /** Cuánto se nota cada capa. [cx]: separación del reflejo de color, en fracción del lado corto. */
    class Level(val fill: Int, val rim: Int, val chroma: Int, val cx: Float, val spec: Int, val drops: Boolean, val legib: Int)

    val LEVELS = arrayOf(
        // Medidos con los degradados a plena fuerza (19.32.0): más brillo con el texto blanco todavía legible
        Level(fill = 24, rim = 150, chroma = 0, cx = 0f, spec = 50, drops = false, legib = 0x7A),
        Level(fill = 28, rim = 235, chroma = 42, cx = 0.005f, spec = 88, drops = true, legib = 0x6E),
        Level(fill = 32, rim = 255, chroma = 120, cx = 0.010f, spec = 132, drops = true, legib = 0x70))

    /** Qué intensidad eligió el usuario (0–2). La app la conecta a sus ajustes al arrancar (PrismaApp). */
    @Volatile var levelIndex: (Context) -> Int = { 1 }
    fun level(ctx: Context): Level = LEVELS[levelIndex(ctx).coerceIn(0, 2)]

    /** Color de la capa que hace legible el texto blanco sobre cualquier fondo («Azulado», el original). */
    const val INK_BASE = 0xFF0E1230.toInt()
    /** «Neutro»: gris casi negro, sin color. */
    const val INK_NEUTRAL = 0xFF111214.toInt()
    /** El color de vidrio que toca ahora (Ajustes › Vidrio líquido). La app lo conecta al arrancar (GlassTint). */
    @Volatile var ink: (Context) -> Int = { INK_NEUTRAL }

    /** El tono de un color, oscurecido para usarlo de vidrio: el texto blanco se lee igual con cualquiera. */
    fun inkFrom(color: Int): Int {
        val hsl = FloatArray(3); ColorUtils.colorToHSL(color, hsl)
        // Casi gris: neutro de verdad (un gris con una pizca de color no debe teñir el vidrio)
        if (hsl[1] < 0.08f) return INK_NEUTRAL
        hsl[1] = hsl[1].coerceAtMost(0.5f); hsl[2] = 0.10f
        return ColorUtils.HSLToColor(hsl)
    }

    /** Esquinas, margen y canto iguales en todas las tarjetas de vidrio, midan lo que midan (en dp). */
    private const val RADIUS_DP = 24f
    private const val MARGIN_DP = 5f
    private const val EDGE_REF_DP = 150f
    /** Radio de una tarjeta; en las muy bajas (1 fila) se reduce para no morder el contenido. [dp]: píxeles por dp. */
    fun radius(w: Float, h: Float, dp: Float) = minOf(RADIUS_DP * dp, minOf(w, h) * 0.3f)

    private fun minSide(r: RectF) = minOf(r.width(), r.height())
    private fun rr(rect: RectF, r: Float) = Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) }

    /** La tarjeta de vidrio completa (capas 1 a 4). [base]: color de la capa de legibilidad. [edge]: lado que fija el grosor del canto. */
    fun body(c: Canvas, rect: RectF, r: Float, base: Int, lv: Level, edge: Float = 0f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val m = if (edge > 0f) edge else minSide(rect)
        val sw = maxOf(1.5f, m / 110f)
        val clip = rr(rect, r)
        // 1 · Cuerpo: capa de legibilidad + vidrio blanco en diagonal
        p.color = ColorUtils.setAlphaComponent(base, lv.legib)
        c.drawPath(clip, p)
        p.color = Color.WHITE   // el alfa del pincel multiplica al degradado: opaco, o el vidrio sale apagado
        p.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            intArrayOf(Color.argb(lv.fill * 2, 255, 255, 255), Color.argb(lv.fill / 2, 255, 255, 255), Color.argb(lv.fill, 255, 255, 255)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(clip, p)
        c.save(); c.clipPath(clip)
        // 4 · Brillo de luz: una «ventana» grande arriba a la izquierda (elipse aplastada)
        val sr = rect.width() * 0.62f
        val g = RadialGradient(0f, 0f, 1f, intArrayOf(Color.argb(lv.spec, 255, 255, 255), Color.argb(0, 255, 255, 255)),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        g.setLocalMatrix(Matrix().apply { setScale(sr, sr * 0.58f); postTranslate(rect.left + rect.width() * 0.18f, rect.top - rect.height() * 0.12f) })
        p.shader = g; c.drawRect(rect, p)
        // 2 · Bisel: luz que sube desde el canto de abajo
        p.shader = LinearGradient(0f, rect.bottom, 0f, rect.bottom - rect.height() * 0.32f,
            Color.argb((lv.rim * 0.24f).toInt(), 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(rect, p)
        p.shader = null
        // 3 · Reflejo de color: rosa en el canto izquierdo, cian en el derecho
        if (lv.chroma > 0) {
            val dx = maxOf(1.5f, m * lv.cx)
            p.style = Paint.Style.STROKE; p.strokeWidth = dx * 2f
            p.color = ColorUtils.setAlphaComponent(MAGENTA, lv.chroma)
            c.save(); c.translate(dx, 0f); c.drawRoundRect(rect, r, r, p); c.restore()
            p.color = ColorUtils.setAlphaComponent(CYAN, lv.chroma)
            c.save(); c.translate(-dx, 0f); c.drawRoundRect(rect, r, r, p); c.restore()
            p.style = Paint.Style.FILL
        }
        c.restore()
        // 2 · Bisel: canto fino alrededor, línea de luz arriba y una más tenue abajo
        p.style = Paint.Style.STROKE; p.strokeWidth = sw
        p.color = Color.argb((lv.rim * 0.38f).toInt(), 255, 255, 255)
        val inner = RectF(rect.left + sw / 2, rect.top + sw / 2, rect.right - sw / 2, rect.bottom - sw / 2)
        c.drawRoundRect(inner, r, r, p)
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        p.shader = LinearGradient(rect.left + r * 0.6f, 0f, rect.right - r * 0.6f, 0f,
            intArrayOf(Color.TRANSPARENT, Color.argb(lv.rim, 255, 255, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawRect(rect.left + r * 0.6f, rect.top + sw * 0.6f, rect.right - r * 0.6f, rect.top + sw * 2.2f, p)
        p.shader = LinearGradient(rect.left + r, 0f, rect.right - r, 0f,
            intArrayOf(Color.TRANSPARENT, Color.argb(lv.rim / 2, 255, 255, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        c.drawRect(rect.left + r, rect.bottom - sw * 1.8f, rect.right - r, rect.bottom - sw * 0.6f, p)
        p.shader = null
    }

    /** 5 · Una gota de agua con su propio brillo y sombra. */
    fun drop(c: Canvas, cx: Float, cy: Float, rad: Float, alpha: Float = 1f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.argb((60 * alpha).toInt(), 0, 0, 25)
        c.drawCircle(cx, cy + rad * 0.18f, rad, p)
        p.color = Color.WHITE   // igual que en [body]: el degradado de la gota, a plena fuerza
        p.shader = RadialGradient(cx - rad * 0.32f, cy - rad * 0.4f, rad * 1.7f,
            intArrayOf(Color.argb((245 * alpha).toInt(), 255, 255, 255), Color.argb((64 * alpha).toInt(), 255, 255, 255),
                Color.argb((14 * alpha).toInt(), 255, 255, 255), Color.argb((90 * alpha).toInt(), 255, 255, 255)),
            floatArrayOf(0f, 0.14f, 0.45f, 0.75f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rad, p)
        p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, rad * 0.12f)
        p.color = Color.argb((150 * alpha).toInt(), 255, 255, 255)
        c.drawArc(RectF(cx - rad, cy - rad, cx + rad, cy + rad), 20f, 140f, false, p)
    }

    /** Tres gotas en la esquina de arriba a la derecha (solo en Marcado y Extremo). */
    fun drops(c: Canvas, rect: RectF, lv: Level) {
        if (!lv.drops) return
        val m = minSide(rect)
        drop(c, rect.right - m * 0.13f, rect.top + m * 0.16f, m * 0.045f)
        drop(c, rect.right - m * 0.25f, rect.top + m * 0.3f, m * 0.024f)
        drop(c, rect.right - m * 0.1f, rect.bottom - m * 0.2f, m * 0.032f)
    }

    /** Lente o burbuja: círculo de vidrio con canto, reflejo de color y brillo. */
    fun lens(c: Canvas, cx: Float, cy: Float, rad: Float, lv: Level, fill: Int = 40) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val circle = Path().apply { addCircle(cx, cy, rad, Path.Direction.CW) }
        p.shader = RadialGradient(cx - rad * 0.3f, cy - rad * 0.44f, rad * 1.5f,
            intArrayOf(Color.argb(150, 255, 255, 255), Color.argb(fill / 2, 255, 255, 255), Color.argb(fill, 255, 255, 255)),
            floatArrayOf(0f, 0.18f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(circle, p)
        c.save(); c.clipPath(circle)
        p.shader = LinearGradient(0f, cy + rad, 0f, cy + rad * 0.3f, Color.argb(80, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        c.drawRect(cx - rad, cy - rad, cx + rad, cy + rad, p)
        p.shader = null
        if (lv.chroma > 0) {
            val dx = maxOf(1.5f, rad * 0.06f)
            p.style = Paint.Style.STROKE; p.strokeWidth = dx * 2f
            p.color = ColorUtils.setAlphaComponent(MAGENTA, minOf(255, lv.chroma + 40)); c.drawCircle(cx + dx, cy, rad, p)
            p.color = ColorUtils.setAlphaComponent(CYAN, minOf(255, lv.chroma + 40)); c.drawCircle(cx - dx, cy, rad, p)
        }
        c.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1.5f, rad * 0.035f); p.shader = null
        p.color = Color.argb(minOf(255, lv.rim), 255, 255, 255)
        c.drawCircle(cx, cy, rad - p.strokeWidth / 2, p)
    }

    /** Borde iridiscente de pompa de jabón (clima burbuja). */
    fun iridescent(c: Canvas, cx: Float, cy: Float, rad: Float, lv: Level) {
        val a = (40 + lv.chroma * 0.7f).toInt().coerceIn(0, 255)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = rad * 0.16f
            shader = SweepGradient(cx, cy, intArrayOf(
                ColorUtils.setAlphaComponent(MAGENTA, a), ColorUtils.setAlphaComponent(0xFFFFE97A.toInt(), a),
                ColorUtils.setAlphaComponent(CYAN, a), ColorUtils.setAlphaComponent(0xFF9C7BFF.toInt(), a),
                ColorUtils.setAlphaComponent(MAGENTA, a)), null)
        }
        val circle = Path().apply { addCircle(cx, cy, rad, Path.Direction.CW) }
        c.save(); c.clipPath(circle)
        c.drawCircle(cx, cy, rad - p.strokeWidth * 0.35f, p)
        c.restore()
    }

    /** Texto con el reflejo de color a los lados (y sombra suave para que se lea). */
    fun chromaText(c: Canvas, text: String, x: Float, y: Float, p: Paint, lv: Level) {
        val color = p.color
        if (lv.chroma > 0) {
            val dx = maxOf(1.2f, p.textSize * (if (lv.chroma > 150) 0.022f else 0.015f))
            p.clearShadowLayer()
            p.color = ColorUtils.setAlphaComponent(MAGENTA, minOf(255, (lv.chroma * 1.25f).toInt())); c.drawText(text, x - dx, y, p)
            p.color = ColorUtils.setAlphaComponent(CYAN, minOf(255, (lv.chroma * 1.25f).toInt())); c.drawText(text, x + dx, y, p)
        }
        p.color = color
        p.setShadowLayer(p.textSize * 0.12f, 0f, p.textSize * 0.02f, Color.argb(90, 0, 0, 40))
        c.drawText(text, x, y, p)
        p.clearShadowLayer()
    }

    private fun margin(w: Float, h: Float, dp: Float) = minOf(MARGIN_DP * dp, minOf(w, h) * 0.06f)
    /** Dónde queda la tarjeta dentro de un widget de [w] × [h] píxeles. */
    fun cardRect(w: Float, h: Float, dp: Float): RectF = margin(w, h, dp).let { m -> RectF(m, m * 0.6f, w - m, h - m * 1.4f) }

    /** Lienzo con la tarjeta de vidrio ya dibujada (margen para la sombra exterior). [dp]: píxeles por dp de este lienzo. */
    fun card(ctx: Context, w: Int, h: Int, dp: Float, minInk: Int = 0, lvl: Level? = null): Triple<Bitmap, Canvas, RectF> {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        // [lvl]: una intensidad propia (la capa de vidrio de «Mi widget»); si no, la de Ajustes
        val base = lvl ?: level(ctx)
        // minInk: más oscuridad detrás del texto donde importa leer (el reproductor sobre un fondo animado)
        val lv = if (minInk > base.legib) Level(base.fill, base.rim, base.chroma, base.cx, base.spec, base.drops, minInk) else base
        val m = margin(w.toFloat(), h.toFloat(), dp)
        val rect = cardRect(w.toFloat(), h.toFloat(), dp)
        val r = radius(rect.width(), rect.height(), dp)
        // Sombra suave debajo (el vidrio «flota» sobre el fondo)
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 4, 6, 30)
            maskFilter = android.graphics.BlurMaskFilter(m * 0.9f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        c.drawRoundRect(RectF(rect.left + m * 0.3f, rect.top + m * 0.7f, rect.right - m * 0.3f, rect.bottom + m * 0.6f), r, r, sp)
        body(c, rect, r, ink(ctx), lv, EDGE_REF_DP * dp)
        return Triple(out, c, rect)
    }

    /** Agujero (borra lo dibujado dentro del círculo): para la lente que agranda la hora. */
    fun punch(c: Canvas, cx: Float, cy: Float, rad: Float) {
        c.drawCircle(cx, cy, rad, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }
}
