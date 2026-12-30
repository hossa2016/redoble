package com.hossa.redoble

import android.graphics.Bitmap
import android.graphics.Canvas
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
            if (head < 7) bad += "${l.id}: títulos sobre el fondo ${"%.1f".format(head)}"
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
        a.onbStep = 1; a.build(); shot(a, "0-primera-vez-temas")
        Prefs.setOnboarded(ctx, true)
        for (l in AppLook.entries) {
            Prefs.setAppLook(ctx, l.id, l.light)
            a.goTab(0); shot(a, "${l.id}-inicio")
            a.themeSel = when (l) { AppLook.NEGRO -> "garaje"; AppLook.OSCURO -> "liquido"; AppLook.COLORIDO -> "glaciar"; else -> "gala" }
            a.styleTab = "estilo"; a.goTab(2); shot(a, "${l.id}-temas")
            a.styleTab = "acento"; org.robolectric.shadows.ShadowLooper.idleMainLooper(); shot(a, "${l.id}-acento")
            a.goTab(4); a.openPage("apariencia"); shot(a, "${l.id}-apariencia")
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
        assertEquals("fogata", Gallery.current(ctx)?.id); assertEquals("fogata", Prefs.liveScene(ctx))
    }

    @Test fun bigFontFits() {
        RuntimeEnvironment.setFontScale(1.5f)
        Prefs.setOnboarded(ctx, true); val a = open()
        a.themeSel = "lluvia"; a.styleTab = "estilo"; a.goTab(2); shot(a, "letra-grande-temas")
        a.goTab(4); a.openPage("apariencia"); shot(a, "letra-grande-apariencia")
        RuntimeEnvironment.setFontScale(1f)
    }
}
