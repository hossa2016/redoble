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

    @Test fun imageLayerOnlyNamesOwnFiles() {
        val s = """[{"id":"x1","kind":"image","text":"../../shared_prefs/x.xml","shape":"weird"},{"id":"x2","kind":"image","text":"img_abc.jpg"}]"""
        val doc = Layers.fromJson(s)!!
        assertEquals("Una sola imagen", 1, doc.size)
        assertEquals("Ninguna ruta: el nombre se descarta", "", doc[0].text)
        assertEquals("back", doc[0].shape)
        val ok = Layers.fromJson("""[{"id":"x2","kind":"image","text":"img_abc.jpg","shape":"cover","level":2}]""")!![0]
        assertEquals("img_abc.jpg", ok.text); assertEquals("cover", ok.shape); assertEquals(2, ok.level)
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun drawsWithOwnImage() {
        val b = android.graphics.Bitmap.createBitmap(400, 300, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF2266AA.toInt()) }
        val f = java.io.File(ctx.cacheDir, "p.jpg"); f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        val name = LayerImages.save(ctx, android.net.Uri.fromFile(f))
        assertNotNull(name)
        val doc = Layers.template().apply { add(1, Layer("x9", "image", text = name!!, shape = "back", level = 0)) }
        val with = CustomWidget.draw(ctx, Kit.Size(300, 150, 600, 300), doc, null, false).getPixel(450, 150)
        val without = CustomWidget.draw(ctx, Kit.Size(300, 150, 600, 300), Layers.template(), null, false).getPixel(450, 150)
        assertTrue("Se ve la foto de fondo", android.graphics.Color.blue(with) > android.graphics.Color.blue(without) + 20)
        Layers.save(ctx, doc, 7); Layers.forget(ctx, 7)
    }

    @Test fun moveAndAlign() {
        val doc = Layers.template()
        val moved = Layers.move(doc, 3, 1)   // el artista sube hasta debajo del vidrio
        assertEquals("artist", moved[1].id); assertEquals(doc.size, moved.size)
        assertEquals("Fuera de rango no rompe", doc.size, Layers.move(doc, 0, 99).size)
        val back = Layers.fromJson(Layers.toJson(listOf(Layer("t", "text", data = "time", align = "right"))))!![0]
        assertEquals("right", back.align)
        assertEquals("auto", Layers.fromJson("""[{"id":"t","kind":"text","align":"diagonal"}]""")!![0].align)
    }

    /** Cada plantilla es válida, sobrevive al JSON y se dibuja en 4×2 y 2×2 (capturas en widget-shots). */
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun presetsAreValidAndDraw() {
        val out = java.io.File("build/outputs/widget-shots").apply { mkdirs() }
        Layers.PRESETS.forEachIndexed { n, (name, make) ->
            val doc = make()
            assertEquals(name, doc, Layers.fromJson(Layers.toJson(doc)))
            assertEquals("$name: ids únicos", doc.size, doc.map { it.id }.toSet().size)
            for ((tag, sz) in listOf("4x2" to Kit.Size(290, 140, 870, 420), "2x2" to Kit.Size(140, 140, 420, 420))) {
                val bmp = CustomWidget.draw(ctx, sz, doc, "Indians" to "Anthrax", true)
                java.io.File(out, "preset-$n-$tag.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** Posición libre: se guarda, se limita a 0..1 y una capa libre se dibuja donde se puso. */
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun freePosition() {
        val back = Layers.fromJson("""[{"id":"t","kind":"text","x":0.25,"y":7},{"id":"u","kind":"text","x":-3}]""")!!
        assertEquals(0.25f, back[0].x); assertEquals(1f, back[0].y); assertTrue(back[0].free); assertTrue(!back[1].free)
        val base = mutableListOf(Layer("glass", "glass"), Layer("t", "text", data = "free", text = "MMMM", size = 30, bold = true))
        val sz = Kit.Size(290, 140, 870, 420)
        fun inkAt(doc: List<Layer>, x: Int, y: Int): Int { val b = CustomWidget.draw(ctx, sz, doc, null, false)
            var n = 0; for (i in x - 40..x + 40) for (j in y - 20..y + 20) if (android.graphics.Color.red(b.getPixel(i, j)) > 200) n++; return n }
        val free = base.map { it.copy() }.toMutableList().apply { this[1].x = 0.8f; this[1].y = 0.8f }
        assertTrue("Libre: el texto está abajo a la derecha", inkAt(free, 696, 336) > 100)
        assertTrue("Automático: ahí no hay texto", inkAt(base, 696, 336) < 30)
    }
}
