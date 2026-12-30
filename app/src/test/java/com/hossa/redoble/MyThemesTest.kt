package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** «Mis temas», «Crear un tema» y las piezas nuevas de «Mi widget». */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MyThemesTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    private fun clean() {
        ctx.getSharedPreferences("redoble", 0).edit().clear().commit(); ctx.getSharedPreferences("temas", 0).edit().clear().commit()
        File(ctx.filesDir, "temas").deleteRecursively(); File(ctx.filesDir, "fondo.jpg").delete(); Layers.reset(ctx)
    }
    @Before fun before() = clean()
    @After fun after() = clean()
    private fun prefs() = ctx.getSharedPreferences("redoble", 0).all.filterKeys { it !in setOf("recentThemes", "rulePause") }.toSortedMap().toString()

    @Test fun saveApplyUndoRenameDelete() {
        val doc = Layers.template().apply { add(Layer("x9", "text", data = "battery")) }; Layers.save(ctx, doc)
        Gallery.apply(ctx, Gallery.find("fogata")!!); Prefs.setIconMode(ctx, 4); ctx.getSharedPreferences("redoble", 0).edit().putBoolean("ruleRain", true).putString("city", "Bogotá").commit()
        val id = MyThemes.save(ctx, "  Noche de rock  ")!!
        assertEquals("Noche de rock", MyThemes.all(ctx).single().name); assertEquals(id, Gallery.current(ctx)?.id)
        assertEquals("El mío va primero", id, Gallery.looks(ctx).first().id)
        // Cambiar a otro y volver: idéntico; lo que no es aspecto no se toca
        Gallery.apply(ctx, Gallery.find("oceano")!!); assertEquals("oceano", Gallery.current(ctx)?.id)
        ctx.getSharedPreferences("redoble", 0).edit().putBoolean("ruleRain", false).commit()
        val before = prefs()
        val undo = Gallery.apply(ctx, MyThemes.all(ctx).single())
        assertEquals(id, Gallery.current(ctx)?.id); assertEquals("r_fogata", Prefs.liveScene(ctx)); assertEquals(4, Prefs.iconMode(ctx))
        assertEquals("Bogotá", Prefs.city(ctx)); assertTrue("Las reglas son aparte", !Prefs.ruleRain(ctx)); assertEquals("Mi widget no cambia", doc, Layers.load(ctx))
        undo(); assertEquals(before, prefs())
        MyThemes.rename(ctx, id, "Otro"); assertEquals("Otro", MyThemes.all(ctx).single().name)
        MyThemes.rename(ctx, id, " "); assertEquals("Otro", MyThemes.all(ctx).single().name)
        // Compartido, llega a otro teléfono sin cambiarle «Mi widget»
        val code = Backup.pack(MyThemes.all(ctx).single().code!!)
        Backup.applyCode(ctx, code); assertEquals("r_fogata", Prefs.liveScene(ctx)); assertEquals(doc, Layers.load(ctx))
        MyThemes.delete(ctx, id); assertTrue(MyThemes.all(ctx).isEmpty())
    }

    @Test fun draftDoesNotTouchThePhone() {
        Gallery.apply(ctx, Gallery.find("tren")!!); val before = prefs()
        val id = MyThemes.saveDraft(ctx, Gallery.find("fogata")!!.copy(accent = 11, own = true, icons = 3), "Lila y fuego")!!
        assertEquals(before, prefs()); assertEquals("tren", Gallery.current(ctx)?.id)
        val l = MyThemes.all(ctx).single(); assertEquals("r_fogata", l.scene); assertEquals(11, l.accent); assertTrue(l.own)
        Gallery.apply(ctx, l); assertEquals(id, Gallery.current(ctx)?.id); assertEquals(Prefs.ACCENTS[11], Themes.saved(ctx).accent(ctx))
    }

    /** Cada tema con foto guarda la suya, y «Deshacer» devuelve la de antes. */
    @Test fun photosTravelWithTheTheme() {
        val f = File(ctx.filesDir, "fondo.jpg"); Prefs.setWallStyle(ctx, "photo")
        f.writeText("foto uno"); val a = MyThemes.save(ctx, "Uno")!!
        f.writeText("la foto dos"); val b = MyThemes.save(ctx, "Dos")!!
        assertEquals(b, Gallery.current(ctx)?.id)
        val undo = Gallery.apply(ctx, MyThemes.all(ctx).first { it.id == a })
        assertEquals("foto uno", f.readText()); assertEquals(a, Gallery.current(ctx)?.id)
        undo(); assertEquals("la foto dos", f.readText())
        // La copia completa los lleva y no los duplica
        val copy = Backup.toJson(ctx); clean(); Backup.apply(ctx, copy); Backup.apply(ctx, copy)
        assertEquals(listOf("Dos", "Uno"), MyThemes.all(ctx).map { it.name }); assertEquals("foto uno", MyThemes.photo(ctx, a).readText())
    }

    @Test fun badThemesAreIgnoredAndThereIsALimit() {
        MyThemes.import(ctx, org.json.JSONObject("""{"list":[{"id":"../../x","name":"a","code":"{\"prefs\":{}}"},{"id":"mio_a","name":"b","code":"no"},{"id":"mio_b","name":"c","code":"{\"prefs\":{}}"}]}"""))
        assertEquals(listOf("mio_b"), MyThemes.all(ctx).map { it.id })
        repeat(40) { MyThemes.save(ctx, "t$it") }
        assertEquals(MyThemes.MAX, MyThemes.all(ctx).size); assertNull(MyThemes.save(ctx, "uno más"))
        assertEquals("ids sin repetir", MyThemes.MAX, MyThemes.all(ctx).map { it.id }.toSet().size)
    }

    private fun all(v: View, o: MutableList<View> = ArrayList()): List<View> { o += v; if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), o); return o }
    private fun shot(v: View, name: String) {
        ShadowLooper.idleMainLooper()
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(out, "crear-$name.png").outputStream().use { Bitmap.createScaledBitmap(b, v.width / 3, v.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun createScreens() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true); Prefs.setLang(ctx, "es")
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = a.window.decorView
        fun click(d: String) { all(root).first { it.isClickable && it.isShown && (it.contentDescription?.toString() == d || (it as? android.widget.TextView)?.text?.toString() == d) }.performClick(); ShadowLooper.idleMainLooper() }
        a.goTab(0); ShadowLooper.idleMainLooper(); shot(root, "inicio")
        click("Un tema"); assertEquals("crear", a.screen); shot(root, "tema")
        val before = prefs()
        a.draftLook = a.draftLook!!.copy(scene = "r_leon"); a.build(); ShadowLooper.idleMainLooper()
        click("Lila"); assertEquals(11, a.draftLook!!.accent); click("Neón"); shot(root, "tema-cambiado")
        val sc = all(root).filterIsInstance<android.widget.ScrollView>().first(); sc.scrollTo(0, 100000); shot(root, "tema-abajo")
        assertEquals("Armarlo no cambia nada", before, prefs())
        a.saveMaker("Mi león lila", use = true); ShadowLooper.idleMainLooper()
        assertEquals("r_leon", Prefs.liveScene(ctx)); assertEquals("main", a.screen); assertEquals("Mi león lila", Gallery.current(ctx)?.name); shot(root, "mis-temas")
        // El fondo fijo guarda su muestra
        Prefs.setWallStyle(ctx, "cristal"); Prefs.setStillWall(ctx, "facetas_lila")
        a.themeSel = MyThemes.save(ctx, "Quieto", a.stillWallpaper(450, 1000)); a.goTab(2); shot(root, "mis-temas-fijo")
        assertNotNull(MyThemes.all(ctx).first().pic)
        a.goTab(0); a.openFicha("custom"); ShadowLooper.idleMainLooper(); shot(root, "ficha-mi-widget")
        click("Elegir una plantilla"); Thread.sleep(2500); ShadowLooper.idleMainLooper()
        val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView; shot(sheet, "plantillas")
        all(sheet).first { it.contentDescription?.toString() == "Reloj de agujas" }.performClick(); ShadowLooper.idleMainLooper()
        assertTrue(Layers.load(ctx).any { it.kind == "analog" }); shot(root, "ficha-plantilla")
        a.layerSel = "analog"; a.build(); ShadowLooper.idleMainLooper()
        all(root).filterIsInstance<android.widget.ScrollView>().first().scrollTo(0, 2600); shot(root, "ficha-capa")
        click("Deshacer"); assertTrue("Vuelve lo de antes", Layers.load(ctx).none { it.kind == "analog" })
    }

    /** Las plantillas nuevas, como quedan en el inicio (con las agujas y las apps del sistema). */
    @Test fun newPieces() {
        val s = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        listOf("com.a", "com.b", "com.c", "com.d").forEachIndexed { i, p ->
            s.installPackage(android.content.pm.PackageInfo().apply { packageName = p; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = p; name = "App $i" } })
            val c = android.content.ComponentName(p, "$p.Main"); s.addActivityIfNotPresent(c)
            s.addIntentFilterForActivity(c, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER); addCategory(android.content.Intent.CATEGORY_DEFAULT) })
            s.setApplicationIcon(p, android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Prefs.ACCENTS[i]); setSize(144, 144) })
            ctx.getSharedPreferences("redoble", 0).edit().putString("app$i", p).commit()
        }
        Prefs.setLang(ctx, "es"); @Suppress("DEPRECATION") ctx.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra("level", 80).putExtra("scale", 100))
        for ((n, preset) in Layers.PRESETS.withIndex()) for ((w, h) in listOf(320 to 150, 170 to 170)) {
            val name = preset.first; val doc = Layers.preset(n, w, h); assertEquals("$name se guarda igual", doc, Layers.fromJson(Layers.toJson(doc)))
            Layers.save(ctx, doc)
            val host = FrameLayout(ctx); val v = Kit.renderAt(ctx, CustomWidget::class.java, w, h)!!.apply(ctx, host)
            val d = ctx.resources.displayMetrics.density; val pw = (w * d).toInt(); val ph = (h * d).toInt()
            host.background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF23324F.toInt(), 0xFF4A3A63.toInt(), 0xFF1C2A3C.toInt()))
            v.findViewById<android.widget.TextClock>(R.id.clock_text)?.apply { format12Hour = null; format24Hour = null; text = "10:08" }
            host.addView(v, FrameLayout.LayoutParams(pw, ph))
            host.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); host.layout(0, 0, pw, ph)
            shot(host, "plantilla-${name.lowercase().replace(' ', '_')}-$w")
            if (name == "Reloj de agujas") assertNotNull("Las agujas son del sistema", v.findViewById(R.id.hands))
            if (name == "Mis apps") {
                val icons = all(v).filter { it.id == R.id.app_icon }; assertEquals(4, icons.size)
                for (i in icons) { assertTrue("Se puede tocar", i.hasOnClickListeners() && !i.contentDescription.isNullOrBlank())
                    assertTrue("Tamaño para el dedo: ${i.width / d}", i.width / d >= 36) }
            }
        }
        assertTrue("El anillo cuenta como batería", run { Layers.save(ctx, mutableListOf(Layer("glass", "glass"), Layer("r", "ring", size = 50, x = .5f, y = .5f))); Layers.shows(ctx, "battery", intArrayOf(5)) })
    }

    @Test fun shapesAreCleaned() {
        val doc = Layers.fromJson("""[{"id":"a","kind":"shape","shape":"bomba","color":"lila","size":900},{"id":"b","kind":"shape","shape":"heart"},{"id":"c","kind":"analog"},{"id":"d","kind":"analog"}]""")!!
        assertEquals("Puede haber dos relojes", 4, doc.size); assertEquals("circle", doc[0].shape); assertEquals(160, doc[0].size); assertEquals("lila", doc[0].color)
        assertTrue("Siempre tienen lugar", doc.all { it.free })
    }
}
