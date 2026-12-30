package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** Las formas de cada capa: batería, hora, clima, fecha y canción. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayerFormsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    private fun clean() { listOf("redoble", "layers", "mis_widgets").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() } }
    private fun battery(n: Int) { @Suppress("DEPRECATION") ctx.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra("level", n).putExtra("scale", 100)) }
    @Before fun before() { clean(); Prefs.setLang(ctx, "es"); battery(64)
        ctx.getSharedPreferences("redoble", 0).edit().putInt("wxTemp", 23).putInt("wxCode", 2).putLong("wxAt", Now.ms()).commit() }
    @After fun after() = clean()

    private val all = listOf(Layer("b", "text", data = "battery"), Layer("t", "text", data = "time"), Layer("w", "text", data = "weather"), Layer("d", "text", data = "date"), Layer("p", "progress", color = "cover"))
    private fun save(b: Bitmap, name: String) { val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(0xFF39424F.toInt()); drawBitmap(b, 0f, 0f, null) }
        File(out, "forma-$name.png").outputStream().use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun photo(clear: Boolean): String {
        val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = android.graphics.Paint(1)
        if (!clear) c.drawColor(0xFF2060E0.toInt()); p.color = 0xFFFF7A1A.toInt(); c.drawCircle(200f, 200f, 180f, p); p.color = Color.WHITE; c.drawCircle(200f, 200f, 60f, p)
        val f = File(ctx.cacheDir, "f.png"); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; Thread.sleep(3)
        return LayerImages.save(ctx, android.net.Uri.fromFile(f))!!
    }

    @Test fun everyFormDrawsInsideAndRoundTrips() {
        val img = photo(true); val outside = ArrayList<String>()
        for (l in all) for (f in LayerForms.of(l)) {
            val one = LayerForms.change(l, f, img); val back = Layers.fromJson(Layers.toJson(listOf(one)))!!
            assertEquals("${f.name} se guarda igual", listOf(one), back); assertEquals(f.name, LayerForms.current(back[0])!!.name); assertEquals("Mismo dato", LayerForms.data(l), LayerForms.data(one))
            assertEquals("Vuelve a lo de antes", l.kind, LayerForms.change(one, LayerForms.of(l)[0]).kind)
            save(LayerForms.sample(ctx, l.copy(text = img), f), "muestra-${LayerForms.data(l)}-${f.kind}-${f.form}")
            for ((w, h) in listOf(320 to 150, 170 to 170, 320 to 80)) for (size in listOf(20, 95)) {
                if (f.kind == "text" || f.kind == "progress") continue
                for ((x, y) in listOf(0f to 0f, 1f to 1f)) {   // en las esquinas no se sale del widget
                    val b = CustomWidget.draw(ctx, Kit.Size(w, h, w * 2, h * 2), listOf(one.copy(size = size, x = x, y = y)), null, false)
                    val edge = (0 until b.width).count { Color.alpha(b.getPixel(it, 0)) > 120 || Color.alpha(b.getPixel(it, b.height - 1)) > 120 } + (0 until b.height).count { Color.alpha(b.getPixel(0, it)) > 120 || Color.alpha(b.getPixel(b.width - 1, it)) > 120 }
                    if (edge > 0) outside += "${f.name} $w×$h tamaño $size en $x: $edge"
                }
            }
        }
        File(out, "formas.txt").writeText(outside.joinToString("\n")); assertTrue("Se salen: $outside", outside.isEmpty())
        val bad = Layers.fromJson("""[{"id":"a","kind":"ring","form":"bomba","color":"carga"},{"id":"b","kind":"text","data":"song","color":"carga","form":"bar"},{"id":"c","kind":"ring","form":"photo","text":"../../x.xml"}]""")!!
        assertEquals("", bad[0].form); assertEquals("carga", bad[0].color); assertEquals("white", bad[1].color); assertEquals("", bad[1].form); assertEquals("", bad[2].text)
        assertTrue("Los diseños de antes se guardan igual", "form" !in Layers.toJson(Layers.template()))
    }

    /** La carga se nota: más llena y con su color. */
    @Test fun batteryFillsAndChangesColor() {
        fun px(form: String, lv: Int, img: String = ""): Triple<Int, Int, Int> { battery(lv)
            val b = CustomWidget.draw(ctx, Kit.Size(170, 170, 510, 510), listOf(Layer("b", "ring", size = 90, color = "carga", form = form, text = img, x = .5f, y = .5f)), null, false); save(b, "carga-${form.ifBlank { "anillo" }}-$lv")
            var g = 0; var r = 0; var o = 0; val h = FloatArray(3)
            for (y in 0 until 510 step 3) for (x in 0 until 510 step 3) { val c = b.getPixel(x, y); if (Color.alpha(c) < 200) continue; Color.colorToHSV(c, h); if (h[1] < .4f || h[2] < .35f) continue; if (h[0] in 100f..170f) g++ else if (h[0] < 15f || h[0] > 345f) r++ else if (h[0] in 18f..40f) o++ }
            return Triple(g, r, o) }
        for (f in listOf("", "bar", "cell", "vial", "heart")) {
            val a = px(f, 90); val m = px(f, 55); val z = px(f, 12)
            assertTrue("«$f» se llena: ${a.first} > ${m.first}", a.first > m.first * 1.15f && m.first > 20); assertTrue("«$f» avisa en rojo", z.second > 10 && z.first == 0)
        }
        val img = photo(true); assertTrue("La imagen se llena de color", px("photo", 90, img).third > px("photo", 30, img).third * 1.8f); px("photo", 60, photo(false))
        Layers.save(ctx, listOf(Layer("b", "ring", form = "photo", text = img, x = .5f, y = .5f)), 7); assertTrue("Su foto viaja en la copia", img in Layers.images(ctx) && Layers.inUse(ctx, img))
        Layers.forget(ctx, 7); assertTrue("Y se borra con ella", LayerImages.load(ctx, img) == null)
        for ((k, d) in listOf("sky" to "weather", "cal" to "date", "ring" to "battery")) { Layers.save(ctx, listOf(Layer("x", k, x = .5f, y = .5f))); assertTrue("$k se actualiza", Layers.shows(ctx, d, intArrayOf(5))) }
    }

    /** El anillo de la carátula no deja además la barra, esté libre o en la columna. */
    @Test fun songRingHasNoBar() {
        fun d(l: Layer, vararg more: Layer) = CustomWidget.draw(ctx, Kit.Size(320, 150, 640, 300), listOf(Layer("c", "cover", shape = "circle", x = 0.2f, y = 0.5f), *more) + l, null, false, sample = true)
        for (x in listOf(-1f, 0.7f)) { val b = d(Layer("p", "progress", form = "ring", x = x, y = if (x < 0) -1f else 0.5f)); assertTrue("Sin barra a la derecha", (300 until 640).all { i -> (0 until 300 step 2).all { Color.alpha(b.getPixel(i, it)) < 20 } }) }
    }

    /** Letra hasta 120: entra en el widget, con la hora del sistema. */
    @Test fun bigText() {
        for ((w, h) in listOf(320 to 150, 170 to 170)) for (l in listOf(Layer("t", "text", data = "time", size = 120, bold = true, align = "center"), Layer("t", "text", data = "time", size = 120, form = "dots", x = .5f, y = .5f), Layer("d", "text", data = "date", size = 120, x = .5f, y = .5f))) {
            val doc = listOf(Layer("glass", "glass"), l); Layers.save(ctx, doc); save(CustomWidget.draw(ctx, Kit.Size(w, h, w * 3, h * 3), doc, null, false), "grande-${l.data}-${l.form}-${l.free}-$w")
            if (l.data == "time") { val v = Kit.renderAt(ctx, CustomWidget::class.java, w, h)!!.apply(ctx, android.widget.FrameLayout(ctx)); val t = v.findViewById<android.widget.TextClock>(R.id.clock_text); assertNotNull("Se ve la hora", t)
                val d = ctx.resources.displayMetrics.density; assertTrue("La hora cabe: ${t.paint.measureText("88:88") / d} en $w", t.paint.measureText("88:88") / d <= w && t.textSize / d <= h && t.textSize / d > 40) }
        }
    }

    private fun views(v: View, o: MutableList<View> = ArrayList()): List<View> { o += v; if (v is ViewGroup) for (i in 0 until v.childCount) views(v.getChildAt(i), o); return o }
    private fun shot(v: View, name: String) { ShadowLooper.idleMainLooper(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(out, "forma-$name.png").outputStream().use { Bitmap.createScaledBitmap(b, v.width / 3, v.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun pickByLooking() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = a.window.decorView
        val id = MyWidgets.create(ctx, "custom", "Prueba", listOf(Layer("glass", "glass"), Layer("t", "text", data = "time", size = 34, bold = true, align = "center"), Layer("b", "text", data = "battery", size = 14, align = "center")))!!
        fun settle() { Thread.sleep(2500); ShadowLooper.idleMainLooper() }
        fun tap(d: String) { views(root).first { it.isClickable && it.contentDescription?.toString() == d }.performClick(); ShadowLooper.idleMainLooper() }
        fun see(d: String) { val s = views(root).filterIsInstance<android.widget.ScrollView>().first(); val v = views(root).first { it.contentDescription?.toString() == d }; val p = IntArray(2); v.getLocationInWindow(p); s.scrollTo(0, s.scrollY + p[1] - 900) }
        a.openDesign(id); a.layerSel = "b"; a.build(); settle(); see("Frasco"); shot(root, "elegir-bateria")
        tap("Frasco"); Layers.load(ctx, id).first { it.id == "b" }.let { assertEquals("ring", it.kind); assertEquals("vial", it.form); assertEquals("carga", it.color); assertTrue(it.free) }
        settle(); shot(root, "frasco-puesto")
        a.layerSel = "t"; a.build(); settle(); see("Puntos LED"); shot(root, "elegir-hora"); tap("Puntos LED"); assertEquals("dots", Layers.load(ctx, id).first { it.id == "t" }.form)
        see("Más grande"); repeat(40) { tap("Más grande") }; assertEquals("Llega a 120", 120, Layers.load(ctx, id).first { it.id == "t" }.size); settle(); a.goTab(0); a.openDesign(id); settle(); shot(root, "led-120")
    }
}
