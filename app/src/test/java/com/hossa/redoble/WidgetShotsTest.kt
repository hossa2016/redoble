package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Dibuja los 20 widgets (los 12 de lienzo y los 8 clásicos) en los tamaños a los que Android los deja llevar, de entre los más comunes (2×1, 2×2, 2×3, 4×2, 4×4, 5×2 y el 4×4 grande del Completo) y comprueba
 * que no falle y que la imagen no salga vacía. Las capturas quedan en build/outputs/widget-shots
 * (el CI las adjunta a la versión de prueba) para revisarlas a ojo antes de entregar un APK.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetShotsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    /**
     * Referencias aprobadas (src/test/golden). Cada captura se compara con la suya: si cambia más del
     * [TOLERANCE] de los píxeles, la prueba falla y deja la diferencia en widget-shots/diff-*.png.
     * Para aprobar un cambio de diseño a propósito: reemplazar la referencia por la captura nueva del CI.
     */
    private val golden = File("src/test/golden")
    private val TOLERANCE = 0.005

    /** Tamaños en dp: ancho × alto, como los da el launcher en vertical. */
    private val sizes = listOf(110 to 50, 110 to 110, 110 to 180, 250 to 110, 250 to 250, 320 to 110, 350 to 320)

    /** Widgets clásicos (vistas de Android en vez de lienzo), por su id de vista previa. */
    private val classic = listOf("full", "clock", "player", "apps", "mini", "week", "smart", "agenda")

    /** Las capturas siempre dibujan el mismo instante (domingo 20 de diciembre de 2026, 05:00 UTC). */
    @org.junit.Before fun fixTime() { Now.fixed = 1_766_206_800_000L }
    @org.junit.After fun realTime() { Now.fixed = null }

    @Test fun everyWidgetRendersAtEverySize() {
        val problems = ArrayList<String>()
        val jobs = Kit.NEW.map { cls -> Triple(cls.simpleName, cls as Class<*>, { w: Int, h: Int -> Kit.renderAt(ctx, cls, w, h) }) to true } +
            classic.map { id -> Triple("classic-$id", WidgetCatalog.byId(id)!!.cls, { w: Int, h: Int -> Kit.previewAt(ctx, id, w, h) }) to false }
        var drawn = 0; var changed = 0
        for ((job, canvas) in jobs) {
            val (label, cls, render) = job
            // Solo los tamaños a los que Android deja llevar ese widget (su mínimo, en el XML del widget)
            val (minW, minH) = minSize(cls)
            for ((w, h) in sizes) {
            if (w + 1 < minW || h + 1 < minH) continue
            drawn++
            val name = "${label}_${w}x$h"
            try {
                val rv = render(w, h)
                assertNotNull("$name no entregó vistas", rv)
                val shot = inflate(rv!!, w, h, canvas)
                if (shot != null) {
                    File(out, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    if (!hasInk(shot)) problems += "$name salió vacío"
                    compare(name, shot)?.let { problems += it; changed++ }
                }
            } catch (e: Throwable) {
                problems += "$name falló: ${e.javaClass.simpleName}: ${e.message}"
            }
            }
        }
        File(out, "golden.txt").writeText("Capturas: $drawn · distintas de su referencia: $changed · sin referencia: $missing\n" + problems.joinToString("\n"))
        assertTrue("Se dibujaron muy pocas capturas ($drawn): ¿se leyó mal el tamaño mínimo?", drawn >= 40)
        assertTrue("Widgets con problemas:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private var missing = 0

    /** Compara con la referencia; devuelve el problema o null. Sin referencia, solo lo cuenta. */
    private fun compare(name: String, shot: Bitmap): String? {
        val ref = File(golden, "$name.png")
        if (!ref.isFile) { missing++; return null }
        val g = android.graphics.BitmapFactory.decodeFile(ref.path) ?: return "$name: no se pudo leer su referencia"
        if (g.width != shot.width || g.height != shot.height) return "$name: cambió de tamaño (${g.width}×${g.height} → ${shot.width}×${shot.height})"
        val diff = Bitmap.createBitmap(shot.width, shot.height, Bitmap.Config.ARGB_8888)
        var n = 0
        for (y in 0 until shot.height) for (x in 0 until shot.width) {
            val a = shot.getPixel(x, y); val b = g.getPixel(x, y)
            val d = maxOf(kotlin.math.abs(Color.red(a) - Color.red(b)), kotlin.math.abs(Color.green(a) - Color.green(b)),
                kotlin.math.abs(Color.blue(a) - Color.blue(b)), kotlin.math.abs(Color.alpha(a) - Color.alpha(b)))
            if (d > 24) { n++; diff.setPixel(x, y, Color.MAGENTA) } else diff.setPixel(x, y, Color.argb(255, Color.red(a) / 3, Color.green(a) / 3, Color.blue(a) / 3))
        }
        val frac = n.toDouble() / (shot.width * shot.height)
        if (frac <= TOLERANCE) return null
        File(out, "diff-$name.png").outputStream().use { diff.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return "$name: cambió el ${"%.1f".format(java.util.Locale.ROOT, frac * 100)} % de los píxeles (ver diff-$name.png)"
    }

    /** Tamaño mínimo en dp (minResize, o el mínimo si no tiene) leído del XML del widget en el Manifest. */
    private fun minSize(cls: Class<*>): Pair<Int, Int> {
        val info = ctx.packageManager.getReceiverInfo(android.content.ComponentName(ctx, cls), android.content.pm.PackageManager.GET_META_DATA)
        val res = info.metaData?.getInt("android.appwidget.provider") ?: return 0 to 0
        val p = ctx.resources.getXml(res)
        val ns = "http://schemas.android.com/apk/res/android"
        while (p.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (p.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && p.name == "appwidget-provider") {
                fun dp(n: String) = p.getAttributeValue(ns, n)?.let { Regex("^[0-9.]+").find(it)?.value?.toFloat()?.toInt() }
                return (dp("minResizeWidth") ?: dp("minWidth") ?: 0) to (dp("minResizeHeight") ?: dp("minHeight") ?: 0)
            }
        }
        return 0 to 0
    }

    /** Infla las vistas remotas como lo haría el launcher y las dibuja en una imagen. */
    private fun inflate(rv: android.widget.RemoteViews, wDp: Int, hDp: Int, canvas: Boolean): Bitmap? {
        val d = ctx.resources.displayMetrics.density
        val w = (wDp * d).toInt(); val h = (hDp * d).toInt()
        val host = FrameLayout(ctx)
        val v = rv.apply(ctx, host)
        host.addView(v, FrameLayout.LayoutParams(w, h))
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, w, h)
        // Las capturas van sobre un gris medio: así se ve tanto el vidrio claro como el oscuro
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(Color.rgb(96, 104, 120))
        host.draw(c)
        // Los de lienzo, además, tienen que traer al menos una imagen con contenido
        if (canvas && images(host).none { hasInk(it) }) throw AssertionError("ninguna imagen con contenido")
        return b
    }

    private fun images(v: View): List<Bitmap> = when (v) {
        is ImageView -> listOfNotNull((v.drawable as? BitmapDrawable)?.bitmap)
        is ViewGroup -> (0 until v.childCount).flatMap { images(v.getChildAt(it)) }
        else -> emptyList()
    }

    /** ¿Hay algo dibujado? (algún píxel no transparente distinto del fondo de prueba) */
    private fun hasInk(b: Bitmap): Boolean {
        val bg = Color.rgb(96, 104, 120)
        val step = maxOf(1, minOf(b.width, b.height) / 40)
        var y = 0
        while (y < b.height) { var x = 0
            while (x < b.width) { val p = b.getPixel(x, y); if (Color.alpha(p) > 8 && p != bg) return true; x += step }
            y += step }
        return false
    }
}
