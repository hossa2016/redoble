package com.hossa.redoble

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** «Mi widget»: las capas se guardan, se leen con límites y viajan en el código para compartir. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LayersTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun jsonRoundTrip() {
        val doc = Layers.template()
        doc[2].size = 21; doc[2].color = "cover"; doc[0].level = 2
        doc += Layer("x1", "text", data = "free", text = "Hola banda")
        val back = Layers.fromJson(Layers.toJson(doc))!!
        assertEquals(doc, back)
    }

    @Test fun badInputIsCleaned() {
        assertNull(Layers.fromJson("no es json"))
        val s = """[{"id":"a","kind":"glass"},{"id":"b","kind":"glass"},{"id":"c","kind":"text","data":"hack","size":999,"color":"red"},{"id":"d","kind":"bomb"}]"""
        val doc = Layers.fromJson(s)!!
        assertEquals("Un solo vidrio y nada desconocido", 2, doc.size)
        assertEquals("free", doc[1].data); assertEquals(40, doc[1].size); assertEquals("white", doc[1].color)
    }

    @Test fun perCopyAndReset() {
        Layers.reset(ctx); Layers.reset(ctx, 5)
        val mine = Layers.template().apply { first { it.kind == "drop" }.visible = false }
        Layers.save(ctx, mine, 5)
        assertTrue(Layers.load(ctx, 5).first { it.kind == "drop" }.visible.not())
        assertTrue("Las demás copias siguen con la plantilla", Layers.load(ctx, 6).first { it.kind == "drop" }.visible)
        Layers.forget(ctx, 5)
        assertTrue(Layers.load(ctx, 5).first { it.kind == "drop" }.visible)
    }

    @Test fun shareCodeCarriesLayers() {
        Layers.save(ctx, Layers.template().apply { add(Layer("x9", "text", data = "battery")) })
        val code = Backup.shareCode(ctx)
        Layers.reset(ctx)
        Backup.applyCode(ctx, code)
        assertNotNull(Layers.load(ctx).firstOrNull { it.id == "x9" })
        Layers.reset(ctx)
    }
}
