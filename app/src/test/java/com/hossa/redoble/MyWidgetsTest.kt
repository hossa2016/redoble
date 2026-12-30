package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** «Mis widgets», las apps propias de cada widget y «Apps destacadas». */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MyWidgetsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    private val apps = listOf("Música", "Mensajes", "Mapas", "Correo", "Cámara", "Notas", "Banco", "Fotos").mapIndexed { i, n -> "com.app$i" to n }
    private fun clean() { listOf("redoble", "mis_widgets", "appsets", "toques", "layers", "por_poner", "look").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() } }

    @Before fun before() {
        clean(); Prefs.setLang(ctx, "es")
        val s = shadowOf(ctx.packageManager)
        val shapes = listOf(0xFFE5484D, 0xFF30A46C, 0xFF3E63DD, 0xFFF5A623, 0xFF8E4EC6, 0xFFFFC53D, 0xFF12A594, 0xFFE93D82)
        apps.forEachIndexed { i, (p, n) ->
            s.installPackage(android.content.pm.PackageInfo().apply { packageName = p; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = p; name = n; nonLocalizedLabel = n } })
            val c = android.content.ComponentName(p, "$p.Main"); s.addActivityIfNotPresent(c)
            s.addIntentFilterForActivity(c, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER); addCategory(android.content.Intent.CATEGORY_DEFAULT) })
            s.setApplicationIcon(p, android.graphics.drawable.LayerDrawable(arrayOf(
                android.graphics.drawable.GradientDrawable().apply { setColor(shapes[i].toInt()); cornerRadius = 40f; setSize(144, 144) },
                android.graphics.drawable.InsetDrawable(android.graphics.drawable.GradientDrawable().apply { setColor(android.graphics.Color.WHITE); shape = i % 2; setSize(60, 60) }, 42))))
            ctx.getSharedPreferences("redoble", 0).edit().putString("app$i", p).commit()
        }
    }
    @After fun after() = clean()
    private val pk get() = apps.map { it.first }

    @Test fun eachCopyHasItsOwnApps() {
        assertNull("Lo que ya estaba puesto sigue con Mis apps", AppSets.own(ctx, "drops", 7)); assertEquals(pk.take(4), CustomWidget.myApps(ctx, 7).map { it.second })
        AppSets.save(ctx, "drops", AppSets.Set(listOf(pk[5], pk[6])), 7); AppSets.save(ctx, "custom", AppSets.Set(listOf(pk[7])), 7)
        assertEquals(listOf(pk[5], pk[6]), AppSets.own(ctx, "drops", 7)!!.apps); assertNull(AppSets.own(ctx, "drops", 8))
        assertEquals(listOf(pk[7]), CustomWidget.myApps(ctx, 7).map { it.second }); assertEquals(pk.take(4), CustomWidget.myApps(ctx, 8).map { it.second })
        AppSets.restored(ctx, intArrayOf(7, 8), intArrayOf(8, 9)); assertEquals(listOf(pk[5], pk[6]), AppSets.own(ctx, "drops", 8)!!.apps); assertNull(AppSets.own(ctx, "drops", 9))
        AppSets.forget(ctx, 8); assertNull(AppSets.own(ctx, "drops", 8))
        assertNull(AppSets.fromJson("basura")); assertEquals(listOf("a.b"), AppSets.fromJson("""{"apps":["a.b","../x y","a.b"],"layout":"raro"}""")!!.apps)
    }

    @Test fun designsArePlacedLinkedAndDeleted() {
        val doc = Layers.preset(6, 290, 140)
        val a = MyWidgets.create(ctx, "custom", "Reloj sala", doc)!!; assertTrue("Sin tocar no se guarda", MyWidgets.all(ctx).isEmpty())
        MyWidgets.touched(ctx, a); assertEquals(listOf("Reloj sala"), MyWidgets.all(ctx).map { it.name })
        val b = MyWidgets.create(ctx, "custom", "Reloj sala", Layers.preset(0, 290, 140))!!; assertEquals("Reloj sala 2", MyWidgets.get(ctx, b)!!.name)
        MyWidgets.purge(ctx); assertNull(MyWidgets.get(ctx, b)); assertNotNull(MyWidgets.get(ctx, a))
        // Solo la copia nueva y del mismo tipo queda unida
        MyWidgets.expect(ctx, a, intArrayOf(3)); MyWidgets.claim(ctx, "custom", 3); MyWidgets.claim(ctx, "drops", 4); MyWidgets.claim(ctx, "custom", -1)
        assertTrue(MyWidgets.copies(ctx, a).isEmpty())
        MyWidgets.claim(ctx, "custom", 5); MyWidgets.claim(ctx, "custom", 6); assertEquals(listOf(5), MyWidgets.copies(ctx, a))
        assertEquals(doc, Layers.load(ctx, 5)); assertEquals("La otra sigue igual", Layers.template(), Layers.load(ctx, 6))
        // Cambiar el diseño cambia su copia
        AppSets.save(ctx, "custom", AppSets.Set(listOf(pk[6])), a); assertEquals(listOf(pk[6]), CustomWidget.myApps(ctx, 5).map { it.second })
        val doc2 = Layers.preset(2, 290, 140); Layers.save(ctx, doc2, a); assertEquals(doc2, Layers.load(ctx, 5))
        // Al borrarlo, lo puesto no cambia
        MyWidgets.delete(ctx, a); assertTrue(MyWidgets.all(ctx).isEmpty()); assertEquals(doc2, Layers.load(ctx, 5)); assertEquals(listOf(pk[6]), CustomWidget.myApps(ctx, 5).map { it.second })
    }

    @Test fun designsTravelInTheFullCopy() {
        val id = MyWidgets.create(ctx, "star", "Trabajo", set = AppSets.Set(pk.take(3), "duo"), draft = false)!!
        MyWidgets.create(ctx, "custom", "Mío", Layers.preset(7, 290, 140), draft = false)
        val copy = Backup.toJson(ctx); clean(); Backup.apply(ctx, copy); Backup.apply(ctx, copy)
        assertEquals(setOf("Trabajo", "Mío"), MyWidgets.all(ctx).map { it.name }.toSet()); assertEquals(2, MyWidgets.all(ctx).size)
        val star = MyWidgets.all(ctx).first { it.kind == "star" }; assertEquals("duo", AppSets.own(ctx, "star", star.id)!!.layout); assertTrue(id <= -100)
        assertTrue("No viajan al compartir", !Backup.toJson(ctx, share = true).has("misWidgets"))
        repeat(40) { MyWidgets.create(ctx, "star", "x", draft = false) }; assertEquals(MyWidgets.MAX, MyWidgets.all(ctx).size)
    }

    private fun bind(id: Int, cls: Class<*>) { val m = android.appwidget.AppWidgetManager.getInstance(ctx); shadowOf(m).setAllowedToBindAppWidgets(true)
        assertTrue(m.bindAppWidgetIdIfAllowed(id, android.content.ComponentName(ctx, cls))) }

    /** La copia recuerda los widgets puestos y, al volver a ponerlos, llegan como estaban. */
    @Test fun placedWidgetsComeBack() {
        val d = MyWidgets.create(ctx, "star", "Trabajo", set = AppSets.Set(pk.take(3), "duo"), draft = false)!!
        bind(901, StarAppsWidget::class.java); MyWidgets.link(ctx, 901, d)
        val doc = Layers.preset(6, 290, 140); bind(902, CustomWidget::class.java); Layers.save(ctx, doc, 902)
        bind(903, AppsWidget::class.java); Prefs.setAw(ctx, 903, 1, "siempre", false, 5, 3); Prefs.setAwName(ctx, 903, "Música")
        bind(904, PixelWidget::class.java); WidgetLook.setOpacity(ctx, "pixel", 40, 904); bind(905, RockWidget::class.java)
        AppSets.save(ctx, "drops", AppSets.Set(listOf(pk[4], pk[6])))
        assertTrue("No se comparten", !Backup.toJson(ctx, share = true).let { it.has("puestos") || it.has("imagenes") || it.has("appsTipo") })
        val copy = org.json.JSONObject(Backup.toJson(ctx).toString())
        Backup.apply(ctx, copy); assertTrue("Con todo puesto no hay nada que poner", PlacedWidgets.pending(ctx).isEmpty())
        // En otro teléfono el número de cada copia es otro
        copy.getJSONObject("prefs").let { p -> p.keys().asSequence().toList().filter { it.startsWith("aw_903_") }.forEach { k -> p.put(k.replace("903", "77"), p.remove(k)) } }
        // Los mismos widgets, sin nada propio, no son los que tenía
        clean(); Backup.apply(ctx, copy); val l = PlacedWidgets.pending(ctx)
        assertEquals("El Completo ya está puesto igual", setOf("star", "custom", "apps", "pixel"), l.map { it.kind }.toSet())
        assertEquals(listOf(pk[4], pk[6]), AppSets.own(ctx, "drops")!!.apps); assertTrue("El número viejo no sirve", !Prefs.awExists(ctx, 77))
        fun put(kind: String, id: Int) { val i = PlacedWidgets.pending(ctx).first { it.kind == kind }; val cls = WidgetCatalog.byId(kind)!!.cls
            PlacedWidgets.expect(ctx, i.n, Kit.ids(ctx, cls)); assertTrue("Los de antes no cuentan", !PlacedWidgets.claim(ctx, cls, Kit.ids(ctx, cls)))
            assertTrue(!PlacedWidgets.claim(ctx, ClockWidget::class.java, intArrayOf(id))); assertTrue(PlacedWidgets.claim(ctx, cls, intArrayOf(id))) }
        put("star", 911); assertEquals("Trabajo", MyWidgets.get(ctx, MyWidgets.linkOf(ctx, 911)!!)!!.name); assertEquals("duo", AppSets.own(ctx, "star", 911)!!.layout)
        put("custom", 912); assertEquals(doc, Layers.load(ctx, 912))
        put("apps", 913); assertEquals(1, Prefs.awGroup(ctx, 913)); assertEquals(5, Prefs.awCols(ctx, 913)); assertEquals("Música", Prefs.awName(ctx, 913))
        assertEquals("Lo que falta también viaja", 1, PlacedWidgets.export(ctx).let { e -> (0 until e.length()).count { e.getJSONObject(it).let { o -> o.optString("kind") == "pixel" && o.has("a_") } } })
        put("pixel", 914); assertTrue(WidgetLook.custom(ctx, "pixel", 914)); assertTrue(PlacedWidgets.pending(ctx).isEmpty()); assertEquals(4, PlacedWidgets.total(ctx))
        // Basura y copias viejas
        PlacedWidgets.import(ctx, org.json.JSONArray("""[{"kind":"nada"},7,{"kind":"star","set":"x"}]""")); assertEquals(1, PlacedWidgets.pending(ctx).size)
        PlacedWidgets.importImages(ctx, org.json.JSONObject().put("../fuera.jpg", "AAAA").put("img_ok1.jpg", "AAAA"))
        assertTrue(!File(ctx.filesDir, "fuera.jpg").exists() && File(ctx.filesDir, "layers/img_ok1.jpg").exists())
    }

    @Test fun putBackScreen() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true)
        val star = AppSets.toJson(AppSets.Set(pk.take(7), "mosaic")); val doc = Layers.toJson(Layers.preset(6, 290, 140))
        PlacedWidgets.import(ctx, org.json.JSONArray().put(org.json.JSONObject().put("kind", "full").put("cols", 4).put("rows", 4))
            .put(org.json.JSONObject().put("kind", "star").put("design", "Trabajo").put("set", star)).put(org.json.JSONObject().put("kind", "custom").put("doc", doc)).put(org.json.JSONObject().put("kind", "vial").put("cols", 2)))
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = a.window.decorView
        fun settle() { Thread.sleep(2500); ShadowLooper.idleMainLooper() }
        a.goTab(0); settle(); shot(root, "volver-inicio")
        all(root).first { (it as? android.widget.TextView)?.text?.toString() == "Ver cuáles" }.performClick(); assertEquals("volver", a.screen); settle(); shot(root, "volver")
        val b = all(root).first { it.contentDescription?.toString() == "Agregar Trabajo" }; b.performClick()
        assertTrue("Queda esperando el suyo", PlacedWidgets.claim(ctx, StarAppsWidget::class.java, intArrayOf(77))); assertEquals("mosaic", AppSets.own(ctx, "star", 77)!!.layout)
        a.build(); settle(); shot(root, "volver-2"); assertTrue(all(root).none { it.contentDescription?.toString() == "Agregar Trabajo" })
        PlacedWidgets.pending(ctx).forEach { i -> PlacedWidgets.expect(ctx, i.n, intArrayOf()); PlacedWidgets.claim(ctx, WidgetCatalog.byId(i.kind)!!.cls, intArrayOf(80 + i.n)) }
        a.build(); ShadowLooper.idleMainLooper(); shot(root, "volver-listo"); a.goBack(); ShadowLooper.idleMainLooper(); assertTrue(all(root).none { it.tag == "volver" })
    }

    /** Ningún lugar se sale, se monta sobre otro ni queda muy chico para el dedo. */
    @Test fun starPlacesAreTappable() {
        for (l in AppSets.LAYOUTS.keys) for ((w, h) in listOf(250f to 110f, 290f to 140f, 170f to 170f, 350f to 320f)) {
            val m = 0.075f * minOf(w, h); val r = RectF(m, m, w - m, h - m); val ps = StarAppsWidget.places(l, r, 6f)
            assertEquals("$l", StarAppsWidget.sizes(l).size, ps.size)
            ps.forEachIndexed { i, a -> assertTrue("$l $w×$h se sale: $a", a.left >= r.left - .5f && a.top >= r.top - .5f && a.right <= r.right + .5f && a.bottom <= r.bottom + .5f)
                assertTrue("$l $w×$h chico: ${a.width()}×${a.height()}", minOf(a.width(), a.height()) >= (if (w < 200) 30 else 34))
                for (j in i + 1 until ps.size) assertTrue("$l se montan", !RectF.intersects(a, ps[j])) }
            assertTrue("La primera es la más grande", ps.drop(1).all { it.width() * it.height() <= ps[0].width() * ps[0].height() + 1 })
        }
        AppSets.tapped(ctx, pk[3]); AppSets.tapped(ctx, pk[3]); AppSets.tapped(ctx, pk[1])
        assertEquals(listOf(pk[3], pk[1], pk[0]), AppSets.ordered(ctx, AppSets.Set(listOf(pk[0], pk[1], pk[3]), auto = true)))
        assertEquals(listOf(pk[0], pk[1], pk[3]), AppSets.ordered(ctx, AppSets.Set(listOf(pk[0], pk[1], pk[3]))))
    }

    private fun all(v: View, o: MutableList<View> = ArrayList()): List<View> { o += v; if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), o); return o }
    private fun shot(v: View, name: String) {
        ShadowLooper.idleMainLooper()
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(out, "mio-$name.png").outputStream().use { Bitmap.createScaledBitmap(b, v.width / 3, v.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A color, solo las grandes o sin color: se nota en el dibujo y se guarda con el widget. */
    @Test fun iconsWithOrWithoutColor() {
        val sz = Kit.Size(320, 150, 960, 450)
        fun colorful(b: Bitmap): Int { val h = FloatArray(3); var n = 0
            for (y in 0 until b.height step 4) for (x in b.width / 2 until b.width step 4) { val p = b.getPixel(x, y); if (android.graphics.Color.alpha(p) > 200) { android.graphics.Color.colorToHSV(p, h); if (h[1] > 0.45f && h[2] > 0.4f) n++ } }; return n }
        val star = AppSets.ICONS.keys.associateWith { StarAppsWidget.draw(ctx, sz, pk.take(5), "hero", icons = it).also { b -> save(b, "iconos-$it") } }
        assertTrue("A color", colorful(star["color"]!!) > 200); assertTrue("Las pequeñas sin color", colorful(star["mix"]!!) < 40); assertTrue("Sin color", colorful(star["mono"]!!) < 40)
        val dz = Kit.Size(320, 80, 960, 240)
        assertTrue(colorful(DropsDockWidget.picture(ctx, dz, pk).also { save(it, "gotas-color") }) > 200); assertTrue(colorful(DropsDockWidget.picture(ctx, dz, pk, true).also { save(it, "gotas-mono") }) < 40)
        assertEquals("mono", AppSets.fromJson(AppSets.toJson(AppSets.Set(pk.take(2), icons = "mono")))!!.icons); assertEquals("Lo guardado antes sale a color", "color", AppSets.fromJson("""{"apps":["a.b"]}""")!!.icons)
    }
    private fun save(b: Bitmap, name: String) { val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(0xFF39424F.toInt()); drawBitmap(b, 0f, 0f, null) }
        File(out, "mio-$name.png").outputStream().use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun starWidgetOpensEachApp() {
        for (l in AppSets.LAYOUTS.keys) for ((w, h) in listOf(320 to 150, 170 to 170)) {
            AppSets.save(ctx, "star", AppSets.Set(pk.take(7), l))
            val host = FrameLayout(ctx); val v = Kit.renderAt(ctx, StarAppsWidget::class.java, w, h)!!.apply(ctx, host)
            val d = ctx.resources.displayMetrics.density; val pw = (w * d).toInt(); val ph = (h * d).toInt()
            host.background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF23324F.toInt(), 0xFF4A3A63.toInt(), 0xFF1C2A3C.toInt()))
            host.addView(v, FrameLayout.LayoutParams(pw, ph))
            host.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); host.layout(0, 0, pw, ph)
            val taps = all(v).filter { it.id == R.id.app_icon }
            assertEquals(StarAppsWidget.sizes(l).size, taps.size); assertTrue(taps.all { it.hasOnClickListeners() && !it.contentDescription.isNullOrBlank() })
            shot(host, "destacadas-$l-$w")
        }
        val a = Robolectric.buildActivity(OpenApp::class.java, android.content.Intent().putExtra("pkg", pk[2])).create().get()
        assertEquals(pk[2], shadowOf(a).nextStartedActivity.component?.packageName ?: shadowOf(a).nextStartedActivity?.`package`); assertTrue(a.isFinishing)
        Robolectric.buildActivity(OpenApp::class.java, android.content.Intent().putExtra("pkg", "no.existe")).create().get().let { assertTrue(it.isFinishing) }
    }

    /** Un bloqueo queda anotado con lo que hacía la app. */
    @Test fun stallIsWrittenDown() {
        ErrorLog.file(ctx).delete(); Stall.note(ctx, 3200, Thread.currentThread().stackTrace)
        val t = ErrorLog.file(ctx).readText(); assertTrue(t, "trabado 3200 ms" in t && "stallIsWrittenDown" in t); ErrorLog.file(ctx).delete()
    }

    /** Cuánto tarda en armarse cada pantalla (queda en las capturas del CI, para comparar entre versiones). */
    @Test fun buildTimes() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val sb = StringBuilder()
        fun time(n: String, f: () -> Unit) { val ts = (0 until 3).map { a.goTab(0); ShadowLooper.idleMainLooper(); val t = System.nanoTime(); f(); (System.nanoTime() - t) / 1_000_000 }; sb.append("$n: $ts ms\n") }
        for (t in 0..4) time("pestaña $t") { a.goTab(t) }
        time("elegir widget") { a.openNewWidget() }; time("crear tema") { a.openMaker() }; time("mi widget") { a.openFicha("custom") }; time("destacadas") { a.openFicha("star") }
        a.styleTab = "fondo"; time("fondos") { a.goTab(2) }
        File(out, "tiempos.txt").writeText(sb.toString())
    }

    @Test fun screens() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = a.window.decorView
        fun has(v: View, d: String) = v.contentDescription?.toString()?.startsWith(d) == true || (v as? android.widget.TextView)?.text?.toString() == d
        fun click(r: View, d: String) { all(r).first { it.isClickable && has(it, d) }.performClick(); ShadowLooper.idleMainLooper() }
        fun settle() { Thread.sleep(2500); ShadowLooper.idleMainLooper() }
        fun scroll(y: Int) = all(root).filterIsInstance<android.widget.ScrollView>().first().scrollTo(0, y)
        a.goTab(0); ShadowLooper.idleMainLooper(); click(root, "Un widget"); assertEquals("nuevo", a.screen); settle(); shot(root, "elegir")
        scroll(2300); shot(root, "elegir-2"); scroll(100000); shot(root, "elegir-3")
        click(root, "Mosaico"); assertTrue(a.screen.startsWith("d:")); settle(); shot(root, "diseno-mosaico")
        val id = a.lookCopy; assertEquals("mosaic", AppSets.own(ctx, "star", id)!!.layout)
        // La pequeña pasa a grande y la grande toma su lugar
        val list = AppSets.own(ctx, "star", id)!!.apps
        click(root, apps.first { it.first == list[3] }.second); val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        click(sheet, "Grande"); assertEquals(list[3], AppSets.own(ctx, "star", id)!!.apps[0]); assertEquals(list[0], AppSets.own(ctx, "star", id)!!.apps[3])
        assertEquals("Al cambiarlo queda guardado", listOf("Mosaico"), MyWidgets.all(ctx).map { it.name })
        scroll(100000); shot(root, "diseno-abajo")
        // Elegir varias de una vez
        click(root, "Elegir las apps"); val pick = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView; ShadowLooper.idleMainLooper(); shot(pick, "elegir-apps")
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss()
        a.goBack(); ShadowLooper.idleMainLooper(); settle(); assertEquals("nuevo", a.screen); shot(root, "mis-widgets")
        click(root, "Reloj de agujas"); settle(); shot(root, "diseno-reloj"); val draft = a.lookCopy
        a.goBack(); ShadowLooper.idleMainLooper(); assertNull("Sin cambios no se guarda", MyWidgets.get(ctx, draft))
        a.openFicha("star"); settle(); shot(root, "ficha-destacadas"); a.openFicha("drops"); settle(); shot(root, "ficha-gotas")
    }
}
