package com.hossa.redoble

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Aspectos de la app: el texto se lee en los cuatro, la elección anterior se respeta y las pantallas nuevas abren. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rCO-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppLookTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }

    @Test fun textReadsEverywhere() {
        val bad = ArrayList<String>()
        for (l in AppLook.entries) {
            val b = Bitmap.createBitmap(206, 446, Bitmap.Config.ARGB_8888)
            l.backdrop().apply { setBounds(0, 0, b.width, b.height); draw(Canvas(b)) }
            var head = 99.0; var muted = 99.0; var onPlate = 99.0
            for (y in 0 until b.height step 3) for (x in 0 until b.width step 2) {
                val c = b.getPixel(x, y)
                head = minOf(head, ColorUtils.calculateContrast(l.head, c)); muted = minOf(muted, ColorUtils.calculateContrast(l.muted, c))
                val plate = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(l.top, l.plateAlpha), c)
                onPlate = minOf(onPlate, ColorUtils.calculateContrast(l.dim, plate))
            }
            if (head < 6) bad += "${l.id}: títulos sobre el fondo ${"%.1f".format(head)}"
            if (muted < 4.5) bad += "${l.id}: ayuda sobre el fondo ${"%.1f".format(muted)}"
            if (onPlate < 4.5) bad += "${l.id}: texto tenue sobre tarjeta ${"%.1f".format(onPlate)}"
            listOf(l.top, l.bottom, l.well, l.pressed).forEach { p ->
                if (ColorUtils.calculateContrast(l.muted, p) < 4.5) bad += "${l.id}: ayuda sobre #${Integer.toHexString(p)}"
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun keepsTheOldChoice() {
        val p = ctx.getSharedPreferences("redoble", 0)
        assertEquals("oscuro", Prefs.appLook(ctx))
        p.edit().putString("uiMode", "light").commit(); assertEquals(AppLook.CLARO, AppLook.current(ctx))
        p.edit().putString("uiMode", "system").commit(); assertTrue(Prefs.appLookAuto(ctx))
        Prefs.setAppLook(ctx, "negro", false); assertEquals(AppLook.NEGRO, AppLook.current(ctx)); assertTrue(!Prefs.appLookAuto(ctx))
        Prefs.setAppLook(ctx, "claro", true); assertEquals("negro", Prefs.appLookDark(ctx))
        p.edit().clear().commit()
    }

    private fun shot(a: MainActivity, name: String) {
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val root = a.window.decorView
        val full = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(full))
        val small = Bitmap.createScaledBitmap(full, root.width / 3, root.height / 3, true)
        File(out, "aspecto-$name.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun open(): MainActivity {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        return Robolectric.buildActivity(MainActivity::class.java).setup().get()
    }

    @Test fun screensInEveryLook() {
        Prefs.setOnboarded(ctx, false)
        val a = open()
        shot(a, "0-primera-vez")
        fun all(v: View): List<View> = listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
        fun text(t: String) = all(a.window.decorView).filterIsInstance<android.widget.TextView>().first { it.text.toString() == t }
        assertEquals("cafe", a.onbLook); all(a.window.decorView).filterIsInstance<SnapRow>().first().go(1); assertEquals("fortaleza", a.onbLook); text(I18n.tr(ctx, "Quiero este")).performClick()
        assertEquals("r_fortaleza", Prefs.liveScene(ctx)); assertEquals(1, a.onbStep); shot(a, "0-primera-vez-poner"); text(I18n.tr(ctx, "Siguiente")).performClick(); shot(a, "0-primera-vez-listo")
        a.finishOnboarding(); assertTrue(Prefs.onboarded(ctx)); assertTrue("Al principio, solo lo principal", simpleHome(ctx)); shot(a, "0-inicio-sencillo"); text(I18n.tr(ctx, "Ver todo")).performClick(); assertTrue(!simpleHome(ctx)); shot(a, "0-inicio-completo")
        for (l in AppLook.entries) {
            Prefs.setAppLook(ctx, l.id, l.light)
            a.goTab(0); shot(a, "${l.id}-inicio")
            a.themeSel = when (l) { AppLook.NEGRO -> "garaje"; AppLook.OSCURO -> "liquido"; AppLook.COLORIDO -> "oceano"; else -> "tren" }
            a.styleTab = "estilo"; a.goTab(2); shot(a, "${l.id}-temas")
            a.styleTab = "acento"; org.robolectric.shadows.ShadowLooper.idleMainLooper(); shot(a, "${l.id}-acento")
            a.goTab(4); a.openPage("apariencia"); shot(a, "${l.id}-apariencia")
            a.openPage("carga"); shot(a, "${l.id}-carga")
            assertEquals(l, Ui.look)
        }
    }

    @Test fun themeSwitchesByHand() {
        Prefs.setOnboarded(ctx, true); val a = open()
        a.themeSel = "garaje"; a.styleTab = "estilo"; a.goTab(2)
        fun find(v: android.view.View, d: String): android.view.View? = if (v.contentDescription?.toString()?.startsWith(d) == true && v.isClickable) v else
            (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), d) } }
        find(a.window.decorView, "Tema Fogata")!!.performClick(); assertEquals("fogata", a.themeSel)
        a.applyLook(Gallery.ALL.first { it.id == "fogata" })
        assertEquals("fogata", Gallery.current(ctx)?.id); assertEquals("r_fogata", Prefs.liveScene(ctx))
    }

    /** Todos los temas, uno por uno. */
    @Test fun everyTheme() {
        Prefs.setOnboarded(ctx, true); val a = open(); a.styleTab = "estilo"
        for (l in Gallery.ALL) { a.themeSel = l.id; a.goTab(2); shot(a, "tema-${l.id}") }
        a.applyLook(Gallery.find("lila")!!); assertEquals(Prefs.ACCENTS.last(), Themes.saved(ctx).accent(ctx))
    }

    @Test fun bigFontFits() {
        RuntimeEnvironment.setFontScale(1.5f)
        Prefs.setOnboarded(ctx, true); val a = open()
        a.themeSel = "neon_pixel"; a.styleTab = "estilo"; a.goTab(2); shot(a, "letra-grande-temas")
        a.goTab(4); a.openPage("apariencia"); shot(a, "letra-grande-apariencia")
        a.goTab(4); a.openPage("carga"); shot(a, "letra-grande-carga")
        RuntimeEnvironment.setFontScale(1f)
    }

    /** Pantalla Fondos: abre en Cristal con animados y fijos, cambia de grupo y pasa al siguiente. */
    @Test fun wallsScreen() {
        Prefs.setOnboarded(ctx, true); val a = open()
        a.styleTab = "fondo"; a.goTab(2); shot(a, "fondos-cristal")
        val crystal = a.wallsIn("cristal")
        assertEquals(17 + Stills.ALL.size, crystal.size); assertEquals("acanalado", a.wallSel)
        for (k in listOf("gotas", "seda_lila", "f_facetas_hielo", "f_facetas_lila")) { a.wallSel = k; a.goTab(2); Thread.sleep(700); shot(a, "fondos-$k") }
        Prefs.setAccentIndex(ctx, Prefs.NAMES.indexOf("Lila")); a.wallSel = "seda_lila"; a.goTab(2); assertEquals("El lila se respeta", Prefs.ACCENTS.last(), a.ui.accent); shot(a, "lila-fondos")
        a.styleTab = "acento"; a.goTab(2); shot(a, "lila-acento"); a.styleTab = "fondo"; Prefs.setAccentIndex(ctx, 0)
        Prefs.setSceneFilter(ctx, "fuego"); a.wallSel = null; a.goTab(2); shot(a, "fondos-fuego"); assertTrue(a.wallSel in a.wallsIn("fuego").map { it.key })
        for (g in listOf("animales", "lugares", "musica", "naturaleza")) { Prefs.setSceneFilter(ctx, g); a.wallSel = null; a.goTab(2); Thread.sleep(500); shot(a, "fondos-$g"); assertTrue("$g empieza por uno realista", a.wallSel!!.startsWith("r_")) }
        Prefs.setSceneFilter(ctx, "fav"); a.wallSel = null; a.goTab(2); shot(a, "fondos-vacio")
        Prefs.toggleFavScene(ctx, "f_anillos_noche"); assertEquals(listOf("f_anillos_noche"), a.wallsIn("fav").map { it.key })
        Prefs.setAppLook(ctx, "claro", true); Prefs.setSceneFilter(ctx, "cristal"); a.wallSel = "pliegues"; a.goTab(2); shot(a, "fondos-claro")
        RuntimeEnvironment.setFontScale(1f)
    }

    /** Los fijos llenan la pantalla que se les pida y, elegidos, son el fondo de las vistas previas. */
    @Test fun stillsRender() {
        for (s in Stills.ALL) { val b = Stills.render(ctx, s, 610, 1356)!!; assertEquals(610, b.width); assertEquals(1356, b.height) }
        // Un animado puesto quieto: sin su cuadro (otro teléfono) usa la miniatura, y nunca se confunde con otro
        val q = Stills.find("v_r_leon"); assertEquals("León", q.name); assertEquals(610, Stills.render(ctx, q, 610, 1356)!!.width)
        Prefs.setWallStyle(ctx, "cristal"); Prefs.setStillWall(ctx, "facetas_hielo")
        assertEquals(200, Themes.styledWallpaper(ctx, Themes.ALL[0], 200, 440).width)
        Backup.applyCode(ctx, Backup.shareCode(ctx).also { Prefs.setStillWall(ctx, "") }); assertEquals("facetas_hielo", Prefs.stillWall(ctx))
        Prefs.setWallStyle(ctx, "orig")
    }
}
