package com.hossa.redoble

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/** El editor de «Mi widget» de verdad: tocar una capa abre sus ajustes, «Libre» muestra el panel y el punto se mueve. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayersUiTest {
    private fun all(v: View, out: MutableList<View> = ArrayList()): List<View> {
        out += v; if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), out); return out
    }
    private fun texts(a: MainActivity) = all(a.window.decorView).filterIsInstance<TextView>().map { it.text.toString() }

    @Test fun selectLayerThenFreePosition() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.setOnboarded(ctx, true)
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        Layers.reset(ctx)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        a.goTab(1); a.screen = "w:custom"; a.build(); ShadowLooper.idleMainLooper()
        val log = StringBuilder()
        // Tocar la fila «Canción» (su parte con descripción «Canción, …»)
        val row = all(a.window.decorView).firstOrNull { it.contentDescription?.toString()?.startsWith("Song") == true || it.contentDescription?.toString()?.startsWith("Canción") == true }
        log.append("fila: ${row?.contentDescription}\n")
        assertNotNull("Existe la fila de la canción", row)
        // Un toque de verdad en la pantalla, en el centro de la fila (no performClick)
        val loc = IntArray(2); row!!.getLocationInWindow(loc)
        val cx = loc[0] + row.width / 2f; val cy = loc[1] + row.height / 2f
        log.append("toque en $cx,$cy (fila ${row.width}x${row.height}, visible=${row.isShown})\n")
        val sc = all(a.window.decorView).firstOrNull { it is android.widget.ScrollView }
        if (sc != null && (cy < 0 || cy > a.window.decorView.height - 300)) { sc.scrollTo(0, (sc.scrollY + cy - 800).toInt()); ShadowLooper.idleMainLooper() }
        row.getLocationInWindow(loc)
        val tx = loc[0] + row.width / 2f; val ty = loc[1] + row.height / 2f
        log.append("toque final en $tx,$ty\n")
        val t0 = android.os.SystemClock.uptimeMillis()
        a.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, tx, ty, 0))
        a.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 60, MotionEvent.ACTION_UP, tx, ty, 0))
        ShadowLooper.idleMainLooper()
        val t1 = texts(a); log.append("tras tocar: ${t1.filter { it.isNotBlank() }.joinToString(" | ")}\n")
        File("build/outputs/widget-shots").mkdirs(); File("build/outputs/widget-shots/layers-ui.txt").writeText(log.toString())
        assertTrue("Aparece POSICIÓN al tocar la capa", t1.any { it.equals("POSICIÓN", true) || it.equals("POSITION", true) })
        // Elegir «Libre»
        val libre = all(a.window.decorView).filterIsInstance<TextView>().first { it.text.toString() in setOf("Libre", "Free") }
        libre.performClick(); ShadowLooper.idleMainLooper()
        assertTrue("Quedó libre", Layers.load(ctx).first { it.id == "title" }.free)
        val pad = all(a.window.decorView).first { it.javaClass.simpleName == "PosPad" }
        log.append("pad: ${pad.width}x${pad.height} shown=${pad.isShown}\n")
        File("build/outputs/widget-shots/layers-ui.txt").writeText(log.toString())
        assertTrue("El panel tiene tamaño", pad.width > 0 && pad.height > 0)
        val t = android.os.SystemClock.uptimeMillis()
        pad.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, pad.width * 0.2f, pad.height * 0.8f, 0))
        pad.dispatchTouchEvent(MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_MOVE, pad.width * 0.15f, pad.height * 0.85f, 0))
        pad.dispatchTouchEvent(MotionEvent.obtain(t, t + 100, MotionEvent.ACTION_UP, pad.width * 0.15f, pad.height * 0.85f, 0))
        ShadowLooper.idleMainLooper()
        val l = Layers.load(ctx).first { it.id == "title" }
        log.append("x=${l.x} y=${l.y}\n"); File("build/outputs/widget-shots/layers-ui.txt").writeText(log.toString())
        assertTrue("El punto movió la capa", l.x < 0.3f && l.y > 0.7f)
    }
}
