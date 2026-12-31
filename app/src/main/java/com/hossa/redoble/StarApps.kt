package com.hossa.redoble

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.hossa.redoble.designsystem.R as DsR

/** «Apps destacadas»: unas apps grandes y otras pequeñas en la misma tarjeta de cristal ([AppSets.LAYOUTS]). */
class StarAppsWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        MyWidgets.claim(ctx, "star", id)
        val sz = Kit.size(ctx, mgr, id, 290, 140)
        val set = AppSets.load(ctx, "star", id)
        val apps = AppSets.ordered(ctx, set).filter { AppSets.installed(ctx, it) }
        val spots = ArrayList<Pair<String?, RectF>>()
        val v = RemoteViews(ctx.packageName, R.layout.widget_star)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, apps, set.layout, spots, set.icons))
        v.removeAllViews(R.id.app_layer)
        spots.forEachIndexed { i, (pkg, r) ->
            val code = i + (id % 50) * 20
            val go = if (pkg != null) PendingIntent.getActivity(ctx, 5000 + code, Intent(ctx, OpenApp::class.java).putExtra("pkg", pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                else Kit.openApp(ctx, 6000 + code) { putExtra("ficha", "star").putExtra("lookCopy", id) }
            v.addView(R.id.app_layer, RemoteViews(ctx.packageName, R.layout.custom_app).apply {
                CustomWidget.boxIn(ctx, this, R.id.app_box, sz, r)
                setContentDescription(R.id.app_icon, pkg?.let { Badges.name(ctx, it) } ?: I18n.tr(ctx, "Agregar app"))
                setOnClickPendingIntent(R.id.app_icon, go)
            })
        }
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, StarAppsWidget::class.java)
        const val BIG = 2; const val MID = 1; const val SMALL = 0

        /** El tamaño de cada lugar, en orden. */
        fun sizes(layout: String): List<Int> = when (layout) {
            "duo" -> listOf(BIG, BIG, SMALL, SMALL, SMALL, SMALL)
            "mosaic" -> listOf(BIG, MID, MID, SMALL, SMALL, SMALL, SMALL)
            else -> listOf(BIG, SMALL, SMALL, SMALL, SMALL)
        }

        /** Dónde va cada lugar dentro de [r]; en un widget cuadrado o alto lo grande queda arriba. */
        fun places(layout: String, r: RectF, gap: Float): List<RectF> {
            val wide = r.width() > r.height() * 1.45f; val out = ArrayList<RectF>()
            fun box(x: Float, y: Float, w: Float, h: Float) { out += RectF(r.left + x, r.top + y, r.left + x + w, r.top + y + h) }
            fun grid(x: Float, y: Float, w: Float, h: Float, cols: Int, rows: Int) {
                val cw = (w - gap * (cols - 1)) / cols; val ch = (h - gap * (rows - 1)) / rows
                for (j in 0 until rows) for (i in 0 until cols) box(x + i * (cw + gap), y + j * (ch + gap), cw, ch)
            }
            val w = r.width(); val h = r.height()
            if (layout == "duo") { val top = (h - gap) * 0.6f; grid(0f, 0f, w, top, 2, 1); grid(0f, top + gap, w, h - top - gap, 4, 1); return out }
            if (wide) {
                val a = if (layout == "mosaic") minOf(h * 1.05f, w * 0.36f) else minOf(h * 1.2f, w * 0.44f)
                box(0f, 0f, a, h)
                if (layout == "mosaic") { val b = (w - a - gap * 2) * 0.42f; grid(a + gap, 0f, b, h, 1, 2); grid(a + b + gap * 2, 0f, w - a - b - gap * 2, h, 2, 2) }
                else grid(a + gap, 0f, w - a - gap, h, 2, 2)
            } else {
                val top = (h - gap) * 0.64f
                if (layout == "mosaic") { val a = (w - gap) * 0.62f; box(0f, 0f, a, top); grid(a + gap, 0f, w - a - gap, top, 1, 2) } else box(0f, 0f, w, top)
                grid(0f, top + gap, w, h - top - gap, 4, 1)
            }
            return out
        }

        fun draw(ctx: Context, sz: Kit.Size, apps: List<String>, layout: String, spots: MutableList<Pair<String?, RectF>>? = null, icons: String = "color"): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp
            val (out, c, rect) = LiquidGlass.card(ctx, sz.w, sz.h, dp)
            val pad = minOf(rect.width(), rect.height()) * 0.075f; val gap = 6 * dp
            val inner = RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad)
            val sizes = sizes(layout)
            places(layout, inner, gap).forEachIndexed { i, r ->
                val pkg = apps.getOrNull(i)
                tile(ctx, c, r, pkg, sizes[i], dp, icons == "color" || icons == "mix" && sizes[i] != SMALL)
                spots?.add(pkg to r)
            }
            return out
        }

        private fun tile(ctx: Context, c: Canvas, r: RectF, pkg: String?, size: Int, dp: Float, color: Boolean) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val m = minOf(r.width(), r.height()); val rad = minOf(m * 0.3f, 20 * dp)
            val col = if (pkg != null && size != SMALL && color) tint(ctx, pkg) else Color.WHITE
            val (a, b) = when { pkg == null -> 16 to 10; size != SMALL && !color -> 62 to 24; size == BIG -> 190 to 90; size == MID -> 120 to 60; else -> 40 to 18 }
            p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, ColorUtils.setAlphaComponent(col, a), ColorUtils.setAlphaComponent(ColorUtils.blendARGB(col, Color.BLACK, if (size == SMALL || !color) 0f else 0.45f), b), Shader.TileMode.CLAMP)
            c.drawRoundRect(r, rad, rad, p)
            if (size == BIG && pkg != null && color) {   // luz detrás del ícono
                p.shader = RadialGradient(r.centerX(), r.top + r.height() * 0.42f, m * 0.62f, Color.argb(95, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawRoundRect(r, rad, rad, p)
            }
            p.shader = LinearGradient(0f, r.top, 0f, r.bottom, Color.argb(if (size == BIG) 170 else 105, 255, 255, 255), Color.argb(28, 255, 255, 255), Shader.TileMode.CLAMP)
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, dp * 0.9f)
            val h = p.strokeWidth / 2; c.drawRoundRect(RectF(r.left + h, r.top + h, r.right - h, r.bottom - h), rad, rad, p)
            p.shader = null
            if (pkg == null) {
                val s = m * 0.16f; p.strokeWidth = maxOf(1.5f, dp * 1.6f); p.strokeCap = Paint.Cap.ROUND; p.color = Color.argb(190, 255, 255, 255)
                c.drawLine(r.centerX() - s, r.centerY(), r.centerX() + s, r.centerY(), p); c.drawLine(r.centerX(), r.centerY() - s, r.centerX(), r.centerY() + s, p); return
            }
            val named = size == BIG && r.height() > 58 * dp
            val ts = (r.height() * 0.15f).coerceIn(11 * dp, 17 * dp)
            val s = (minOf(r.width(), r.height() - if (named) ts * 1.5f else 0f) * when (size) { BIG -> 0.68f; MID -> if (color) 0.66f else 0.52f; else -> if (color) 0.7f else 0.52f } * if (size == BIG && !color) 0.8f else 1f)
            val cy = r.centerY() - if (named) ts * 0.72f else 0f
            val px = s.toInt().coerceIn(24, 220)
            val icon = if (!color) Graphics.monoIcon(ctx, pkg, Color.WHITE, px) else Graphics.colorIcon(ctx, pkg, px)
            icon?.let { c.drawBitmap(it, null, RectF(r.centerX() - s / 2, cy - s / 2, r.centerX() + s / 2, cy + s / 2), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
            Badges.on(ctx, c, RectF(r.centerX() - s / 2, cy - s / 2, r.centerX() + s / 2, cy + s / 2), pkg, dp)
            if (named) Paint(Paint.ANTI_ALIAS_FLAG).let { tp ->
                tp.typeface = Kit.font(ctx, DsR.font.inter_semibold); tp.textSize = ts; tp.color = Color.WHITE; tp.textAlign = Paint.Align.CENTER
                tp.setShadowLayer(ts * 0.25f, 0f, ts * 0.06f, Color.argb(210, 0, 0, 16))
                c.drawText(Kit.ellipsize(tp, Apps.label(ctx, pkg), r.width() - 12 * dp), r.centerX(), cy + s / 2 + ts * 1.15f, tp)
            }
        }

        private val tints = android.util.LruCache<String, Int>(40)
        /** El color que más se nota en el ícono de una app, a media luz para que el texto blanco se lea encima. */
        fun tint(ctx: Context, pkg: String): Int = tints.get(pkg) ?: run {
            val b = Graphics.colorIcon(ctx, pkg, 48) ?: return Color.rgb(90, 110, 160)
            var rr = 0f; var gg = 0f; var bb = 0f; var sum = 0f; val hsv = FloatArray(3)
            for (y in 4 until b.height step 3) for (x in 4 until b.width step 3) {
                val px = b.getPixel(x, y); if (Color.alpha(px) < 200) continue
                Color.colorToHSV(px, hsv); val w = hsv[1] * hsv[1] * hsv[2] + 0.002f
                rr += Color.red(px) * w; gg += Color.green(px) * w; bb += Color.blue(px) * w; sum += w
            }
            if (sum <= 0f) return Color.rgb(90, 110, 160)
            val hsl = FloatArray(3); ColorUtils.colorToHSL(Color.rgb((rr / sum).toInt().coerceIn(0, 255), (gg / sum).toInt().coerceIn(0, 255), (bb / sum).toInt().coerceIn(0, 255)), hsl)
            hsl[2] = hsl[2].coerceIn(0.32f, 0.48f)
            ColorUtils.HSLToColor(hsl).also { tints.put(pkg, it) }
        }
    }
}

/** Abre una app de «Apps destacadas» y anota el toque (para el tamaño automático). No muestra nada. */
class OpenApp : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent?.getStringExtra("pkg").orEmpty()
        val go = if (pkg.isBlank()) null else packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (go != null) try {
            startActivity(go); AppSets.tapped(this, pkg)
            val app = applicationContext
            if (Kit.ids(app, StarAppsWidget::class.java).any { AppSets.load(app, "star", it).auto }) StarAppsWidget.updateAll(app)
        } catch (e: Exception) { ErrorLog.quiet(e, "OpenApp") }
        finish()
    }
}
