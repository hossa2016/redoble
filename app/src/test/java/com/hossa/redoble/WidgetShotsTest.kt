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
 * Dibuja cada widget nuevo en los tamaños más comunes (2×1, 2×2, 2×3, 4×2, 4×4 y 5×2) y comprueba
 * que no falle y que la imagen no salga vacía. Las capturas quedan en build/outputs/widget-shots
 * (el CI las adjunta a la versión de prueba) para revisarlas a ojo antes de entregar un APK.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetShotsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }

    /** Tamaños en dp: ancho × alto, como los da el launcher en vertical. */
    private val sizes = listOf(110 to 50, 110 to 110, 110 to 180, 250 to 110, 250 to 250, 320 to 110)

    @Test fun everyWidgetRendersAtEverySize() {
        val problems = ArrayList<String>()
        for (cls in Kit.NEW) for ((w, h) in sizes) {
            val name = "${cls.simpleName}_${w}x$h"
            try {
                val rv = Kit.renderAt(ctx, cls, w, h)
                assertNotNull("$name no entregó vistas", rv)
                val shot = inflate(rv!!, w, h)
                if (shot != null) {
                    File(out, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    if (!hasInk(shot)) problems += "$name salió vacío"
                }
            } catch (e: Throwable) {
                problems += "$name falló: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
        assertTrue("Widgets con problemas:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** Infla las vistas remotas como lo haría el launcher y las dibuja en una imagen. */
    private fun inflate(rv: android.widget.RemoteViews, wDp: Int, hDp: Int): Bitmap? {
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
        // Además, al menos una imagen del widget tiene que tener contenido
        return if (images(host).any { hasInk(it) }) b else null.also { assertTrue("${rv.layoutId}: ninguna imagen con contenido", false) }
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
