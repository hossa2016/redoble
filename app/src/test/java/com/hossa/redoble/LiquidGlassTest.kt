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

    @Test fun whiteTextStaysReadable() {
        for (level in 0..2) {
            val contrast = ColorUtils.calculateContrast(Color.WHITE, ColorUtils.setAlphaComponent(glass(level, Color.rgb(96, 104, 120)).getPixel(300, 150), 255))
            assertTrue("Contraste en el centro, nivel $level: $contrast", contrast >= 4.5)
        }
    }
}
