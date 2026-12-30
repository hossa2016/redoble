package com.hossa.redoble

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** El vidrio brilla más en cada nivel y el texto blanco se sigue leyendo encima. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiquidGlassTest {
    private fun glass(level: Int, bg: Int): Bitmap {
        val b = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(bg)
        LiquidGlass.body(c, RectF(0f, 0f, 600f, 300f), 42f, LiquidGlass.INK_BASE, LiquidGlass.LEVELS[level])
        return b
    }

    @Test fun eachLevelShinesMore() {
        // Arriba a la izquierda, dentro del brillo de luz
        val shine = (0..2).map { ColorUtils.calculateLuminance(glass(it, Color.BLACK).getPixel(110, 30)) }
        assertTrue("Brillo por nivel: $shine", shine[1] > shine[0] * 1.3 && shine[2] > shine[1] * 1.3)
    }

    /** El color «Del fondo»: un gris da el neutro; un color conserva su tono, siempre oscuro. */
    @Test fun inkFollowsTheWallpaperHue() {
        assertTrue(LiquidGlass.inkFrom(Color.rgb(120, 122, 121)) == LiquidGlass.INK_NEUTRAL)
        for (c in intArrayOf(Color.rgb(220, 40, 60), Color.rgb(40, 160, 70), Color.rgb(250, 240, 120), Color.rgb(60, 90, 230))) {
            val a = FloatArray(3); val b = FloatArray(3); val ink = LiquidGlass.inkFrom(c)
            ColorUtils.colorToHSL(c, a); ColorUtils.colorToHSL(ink, b)
            assertTrue("Tono de ${Integer.toHexString(c)}: ${a[0]} → ${b[0]}", kotlin.math.abs(a[0] - b[0]) < 6f)
            assertTrue("Texto blanco sobre ${Integer.toHexString(ink)}", ColorUtils.calculateContrast(Color.WHITE, ink) > 12.0)
        }
    }

    /** Todas las tarjetas de vidrio llevan las mismas esquinas, midan lo que midan. */
    @Test fun cardsShareTheirCorners() {
        val d = 3f
        assertTrue(listOf(300f to 140f, 300f to 230f, 140f to 140f).map { (w, h) -> LiquidGlass.radius(w * d, h * d, d) }.distinct().size == 1)
        assertTrue("En una fila muy baja no pasa de cápsula", LiquidGlass.radius(300f * d, 40f * d, d) == 20f * d)
    }

    /** Sin el modo Máximo, la gota del reloj es una imagen fija y no un ViewFlipper que la funde sin parar. */
    @Test fun stillDropDoesNotFade() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.setBatteryMode(ctx, "equilibrado")
        val v = Kit.renderAt(ctx, LensClockWidget::class.java, 320, 150)!!.apply(ctx, android.widget.FrameLayout(ctx))
        assertTrue(v.findViewById<android.view.View>(R.id.glass_orb_still).visibility == android.view.View.VISIBLE)
        val flip = v.findViewById<android.widget.ViewFlipper>(R.id.glass_orb)
        assertTrue(flip.visibility == android.view.View.GONE && flip.childCount == 0)
    }

    @Test fun whiteTextStaysReadable() {
        for (level in 0..2) {
            val contrast = ColorUtils.calculateContrast(Color.WHITE, ColorUtils.setAlphaComponent(glass(level, Color.rgb(96, 104, 120)).getPixel(300, 150), 255))
            assertTrue("Contraste en el centro, nivel $level: $contrast", contrast >= 4.5)
        }
    }
}
