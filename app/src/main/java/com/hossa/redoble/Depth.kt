package com.hossa.redoble

import com.hossa.redoble.designsystem.R as DsR

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.io.File

/**
 * Profundidad: la hora queda entre el fondo y el sujeto de tu foto (persona, montaña,
 * guitarra). El recorte lo hace ML Kit en el teléfono, una sola vez por foto.
 */
object DepthStore {
    fun bg(ctx: Context) = File(ctx.filesDir, "depth_bg.jpg")
    fun subject(ctx: Context) = File(ctx.filesDir, "depth_subject.png")
    fun ready(ctx: Context) = bg(ctx).exists()
    fun hasSubject(ctx: Context) = subject(ctx).exists()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("depth", Context.MODE_PRIVATE)
    /** Cambia cada vez que se arma una foto nueva (el fondo la vuelve a cargar). */
    fun version(ctx: Context) = prefs(ctx).getLong("ver", 0L)
    /** Altura automática de la hora (0..100) calculada con el recorte. */
    fun autoY(ctx: Context) = prefs(ctx).getInt("autoY", 20)

    /** Carga la foto, la recorta con ML Kit y guarda fondo y sujeto. [done] corre en el hilo principal. */
    fun make(ctx: Context, uri: Uri, done: (ok: Boolean, subject: Boolean) -> Unit) {
        val app = ctx.applicationContext
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread {
            val photo = try { decode(app, uri, 1800) } catch (e: Exception) { ErrorLog.soft(app, e, "profundidad foto"); null }
            if (photo == null) { main.post { done(false, false) }; return@Thread }
            try { bg(app).outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
            catch (e: Exception) { main.post { done(false, false) }; return@Thread }
            subject(app).delete()
            val finish = { subj: Bitmap? ->
                Thread {
                    if (subj != null) try {
                        subject(app).outputStream().use { subj.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        prefs(app).edit().putInt("autoY", bestY(subj)).apply()
                    } catch (e: Exception) { subject(app).delete() }
                    prefs(app).edit().putLong("ver", System.currentTimeMillis()).apply()
                    main.post { done(true, subj != null) }
                }.start()
            }
            try {
                val seg = com.google.mlkit.vision.segmentation.subject.SubjectSegmentation.getClient(
                    com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions.Builder()
                        .enableForegroundBitmap().build())
                seg.process(com.google.mlkit.vision.common.InputImage.fromBitmap(photo, 0))
                    .addOnSuccessListener { r -> finish(r.foregroundBitmap); try { seg.close() } catch (e: Exception) { ErrorLog.quiet(e, "Depth:60") } }
                    .addOnFailureListener { e -> ErrorLog.soft(app, e, "profundidad ml"); finish(null); try { seg.close() } catch (x: Exception) { } }
            } catch (e: Throwable) { ErrorLog.soft(app, e, "profundidad ml"); finish(null) }
        }.start()
    }

    private fun decode(ctx: Context, uri: Uri, max: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            val src = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
            return android.graphics.ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                val s = info.size; val k = minOf(1f, max.toFloat() / maxOf(s.width, s.height))
                dec.setTargetSize((s.width * k).toInt().coerceAtLeast(1), (s.height * k).toInt().coerceAtLeast(1))
                dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1; while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= max) sample *= 2
        val b = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val rot = try {
            ctx.contentResolver.openInputStream(uri)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
                }
            } ?: 0f
        } catch (e: Exception) { 0f }
        return if (rot == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(rot) }, true)
    }

    /**
     * Dónde poner la hora: la franja (de la mitad de arriba) que el sujeto tapa más o menos
     * un 25 %: se nota la profundidad y la hora se sigue leyendo.
     */
    private fun bestY(subj: Bitmap): Int {
        val sw = 60; val sh = (60f * subj.height / subj.width).toInt().coerceAtLeast(20)
        val small = Bitmap.createScaledBitmap(subj, sw, sh, true)
        val px = IntArray(sw * sh); small.getPixels(px, 0, sw, 0, 0, sw, sh)
        var best = 20; var bestScore = Float.MAX_VALUE
        // En el teléfono (vertical, ~9:20) solo se ve la franja central de una foto horizontal
        val vis = minOf(1f, subj.height.toFloat() / subj.width * 0.45f)
        val c0 = (sw * (0.5f - vis * 0.45f)).toInt(); val c1 = (sw * (0.5f + vis * 0.45f)).toInt().coerceAtLeast(c0 + 1)
        for (y in 0..50 step 2) {
            val top = (sh * (0.06f + y / 100f * 0.5f)).toInt(); val bot = (top + sh * 0.14f).toInt().coerceAtMost(sh)
            var on = 0; var all = 0
            for (r in top until bot) for (c in c0 until c1) { all++; if (Color.alpha(px[r * sw + c]) > 128) on++ }
            val cov = if (all == 0) 0f else on.toFloat() / all
            val score = kotlin.math.abs(cov - 0.25f) + (if (cov > 0.45f) 1f else 0f) + y / 400f
            if (score < bestScore) { bestScore = score; best = y }
        }
        return best
    }
}

/** Dibujo de la Profundidad (lo usan el fondo y la vista previa de la app). */
object DepthArt {
    val FONTS = listOf("anton" to "Anton", "jakarta" to "Redonda", "orbitron" to "Futura", "cormorant" to "Elegante", "doto" to "Píxel")
    val COLORS = listOf("blanco" to "Blanco", "acento" to "Acento", "negro" to "Negro")

    private fun fontId(name: String) = when (name) {
        "jakarta" -> DsR.font.jakarta_bold; "orbitron" -> DsR.font.orbitron_bold; "cormorant" -> DsR.font.cormorant_medium
        "doto" -> DsR.font.doto_black; else -> DsR.font.anton_regular
    }

    fun draw(ctx: Context, c: Canvas, w: Int, h: Int, bg: Bitmap?, subj: Bitmap?) {
        c.drawColor(Color.BLACK)
        val m = Matrix()
        if (bg != null) {
            val k = maxOf(w.toFloat() / bg.width, h.toFloat() / bg.height)
            m.postScale(k, k); m.postTranslate((w - bg.width * k) / 2f, (h - bg.height * k) / 2f)
            c.drawBitmap(bg, m, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val col = when (Prefs.depthColor(ctx)) {
            "acento" -> Themes.saved(ctx).accent(ctx); "negro" -> Color.parseColor("#141210"); else -> Color.parseColor("#F5F2EC")
        }
        val y0 = Prefs.depthY(ctx).takeIf { it >= 0 } ?: DepthStore.autoY(ctx)
        val text = Kit.hm(ctx)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Kit.font(ctx, fontId(Prefs.depthFont(ctx))); color = col; textAlign = Paint.Align.CENTER
            textSize = h * 0.2f
            setShadowLayer(w * 0.02f, 0f, w * 0.006f, Color.argb(if (col == Color.parseColor("#141210")) 40 else 90, 0, 0, 0))
        }
        // La hora a lo ancho de la pantalla
        val target = w * 0.86f
        p.textSize = (p.textSize * target / p.measureText("00:00").coerceAtLeast(1f)).coerceAtMost(h * 0.24f)
        val r = android.graphics.Rect(); p.getTextBounds("0", 0, 1, r)
        val top = h * (0.06f + y0 / 100f * 0.5f)
        val base = top + r.height()
        if (Prefs.depthDate(ctx)) {
            val loc = I18n.locale(ctx)
            val d = java.text.SimpleDateFormat("EEEE d MMMM", loc).format(java.util.Date()).uppercase(loc)
            val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Kit.font(ctx, DsR.font.jakarta_semibold); color = col; textAlign = Paint.Align.CENTER
                textSize = w * 0.038f; letterSpacing = 0.22f
                setShadowLayer(w * 0.01f, 0f, 0f, Color.argb(90, 0, 0, 0))
            }
            c.drawText(d, w / 2f, top - w * 0.035f, dp)
        }
        c.drawText(text, w / 2f, base, p)
        if (subj != null) c.drawBitmap(subj, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    /** Vista previa para la app. */
    fun preview(ctx: Context, w: Int, h: Int): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bg = load(DepthStore.bg(ctx), w * 2); val sj = load(DepthStore.subject(ctx), w * 2)
        draw(ctx, Canvas(out), w, h, bg, sj)
        return out
    }

    fun load(f: File, max: Int): Bitmap? {
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2
        return try { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s }) } catch (e: Exception) { null }
    }
}

/** Fondo de pantalla «Prisma · Profundidad»: se redibuja cada minuto solo mientras se ve. */
class DepthWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = DepthEngine()

    inner class DepthEngine : Engine() {
        private var bg: Bitmap? = null
        private var subj: Bitmap? = null
        private var ver = -1L
        private var w = 0; private var h = 0
        private var registered = false
        private val tick = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = paint()
        }

        private fun load() {
            val v = DepthStore.version(this@DepthWallpaper)
            if (v == ver && bg != null) return
            ver = v
            val max = maxOf(w, h, 1600)
            bg = DepthArt.load(DepthStore.bg(this@DepthWallpaper), max)
            subj = DepthArt.load(DepthStore.subject(this@DepthWallpaper), max)
        }

        private fun paint() {
            val holder = surfaceHolder ?: return
            if (w <= 0 || h <= 0) return
            load()
            val c = try { holder.lockCanvas() } catch (e: Exception) { null } ?: return
            try { DepthArt.draw(this@DepthWallpaper, c, w, h, bg, subj) } catch (e: Exception) { ErrorLog.quiet(e, "Depth:206") }
            finally { try { holder.unlockCanvasAndPost(c) } catch (e: Exception) { ErrorLog.quiet(e, "Depth:207") } }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height); w = width; h = height; paint()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) {
                if (!registered) try {
                    androidx.core.content.ContextCompat.registerReceiver(this@DepthWallpaper, tick, IntentFilter().apply {
                        addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    }, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED); registered = true
                } catch (e: Exception) { ErrorLog.quiet(e, "Depth:220") }
                paint()
            } else unregister()
        }

        private fun unregister() { if (registered) { try { unregisterReceiver(tick) } catch (e: Exception) { ErrorLog.quiet(e, "Depth:225") }; registered = false } }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) { unregister(); super.onSurfaceDestroyed(holder) }
        override fun onDestroy() { unregister(); bg = null; subj = null; super.onDestroy() }
    }
}
