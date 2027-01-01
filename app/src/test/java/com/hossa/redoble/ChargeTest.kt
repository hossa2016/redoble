package com.hossa.redoble

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Animaciones de carga: textos, archivos y cómo queda el número encima de cada una. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "es-w411dp-h914dp-xhdpi")
class ChargeTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    private fun save(b: Bitmap, n: String) = File(out, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun timeLeft() {
        assertEquals("Carga completa", Charge.left(ctx, 100, true, -1)); assertEquals("", Charge.left(ctx, 50, false, 60_000))
        assertEquals("Cargando", Charge.left(ctx, 50, true, -1)); assertEquals("Lista en 42 min", Charge.left(ctx, 50, true, 41 * 60_000L + 5))
        assertEquals("Lista en 1 h 12 min", Charge.left(ctx, 50, true, 72 * 60_000L))
    }

    /** La tienda nunca abre la animación sola; y el bloqueo se enciende para quien ya la usaba. */
    @Test fun whereItShows() {
        val before = Edition.ownCars
        try {
            Charge.setFull(ctx, true); Edition.ownCars = false; assertTrue(!Charge.full(ctx)); Edition.ownCars = true; assertTrue(Charge.full(ctx)); Charge.setFull(ctx, false)
            assertTrue(!Charge.lock(ctx)); Prefs.setDreamBg(ctx, "charge"); assertTrue(Charge.lock(ctx)); Charge.setLock(ctx, false); assertTrue(!Charge.lock(ctx))
        } finally { Edition.ownCars = before }
        save(Charge.words(ctx, Charge.ALL[0], 63, 540, 1200), "carga-numero")
    }

    @Test fun everyStyle() {
        for (s in Charge.ALL) {
            Charge.setStyle(ctx, s.id); assertEquals(s.id, Charge.style(ctx).id); assertTrue(ctx.assets.open("carga/${s.id}.glsl").use { it.read() > 0 })
            val v = ChargeView(ctx, demo = true); v.measure(View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 540, 1200)
            assertTrue(v.contentDescription.contains("%")); val b = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); save(b, "carga-${s.id}")
        }
        Charge.setTint(ctx, 0xFF4DFF73.toInt()); assertEquals(0xFF4DFF73.toInt(), Charge.color(ctx)); Charge.setTint(ctx, 0); assertEquals(Charge.ALL.last().color, Charge.color(ctx))
        Charge.setStyle(ctx, "cristal"); save(Charge.badge(ctx, 100), "carga-insignia")
    }
}
