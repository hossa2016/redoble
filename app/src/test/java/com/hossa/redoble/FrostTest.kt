package com.hossa.redoble

import android.content.Context
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Desenfoque del fondo (en prueba): el lugar aprendido coincide con la tarjeta y sigue a la página del inicio. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FrostTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun offByDefault() {
        assertTrue(!Frost.on(ctx)); assertTrue(Frost.zonesAt(ctx, 1220).isEmpty())
    }

    @Test fun zoneMatchesTheCard() {
        val z = Frost.zone(Rect(100, 200, 1100, 650), 3f)
        assertEquals(115f, z.l, 0.1f); assertEquals(1085f, z.r, 0.1f); assertEquals(209f, z.t, 0.1f); assertEquals(629f, z.b, 0.1f)
        assertEquals(72f, z.radius, 0.1f)
    }

    @Test fun followsTheHomePage() {
        // 3 páginas: paso 0,5. Aprendido en la primera; al pasar a la segunda, el widget sale por la izquierda
        assertEquals(0f, Frost.shift(0f, 0f, 0.5f, 1000), 0f)
        assertEquals(-1000f, Frost.shift(0f, 0.5f, 0.5f, 1000), 0.01f)
        assertEquals(-500f, Frost.shift(0f, 0.25f, 0.5f, 1000), 0.01f)
        assertEquals("El launcher no avisa de las páginas", 0f, Frost.shift(0f, 0.5f, 0f, 1000), 0f)
    }

    @Test fun learnsAndForgets() {
        Frost.setOn(ctx, true); Frost.offset = 0f; Frost.step = 0f
        Frost.learned(ctx, 77, Rect(50, 100, 450, 300), 200, 100)
        assertEquals(1, Frost.zonesAt(ctx, 0).size)
        Frost.forget(ctx, 77); assertTrue(Frost.places(ctx).isEmpty())
        Frost.learned(ctx, 78, null, 200, 100)
        assertTrue("Sin lugar no se guarda nada", Frost.places(ctx).isEmpty() && Frost.noBounds(ctx))
        Frost.setOn(ctx, false)
    }
}
