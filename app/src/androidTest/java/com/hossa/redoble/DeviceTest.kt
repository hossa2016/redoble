package com.hossa.redoble

import android.opengl.EGL14
import android.opengl.GLES20
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas en un Android de verdad (emulador del CI), lo que Robolectric no reproduce:
 * - el launcher infla los widgets con el filtro real de RemoteViews (un View no permitido falla aquí);
 * - la app abre y su pantalla principal no tiene errores de accesibilidad.
 */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun everyWidgetInflatesLikeTheLauncher() {
        val bad = ArrayList<String>()
        val jobs = Kit.NEW.map { cls -> cls.simpleName to { Kit.renderAt(ctx, cls, 250, 110) } } +
            WidgetCatalog.ALL.map { k -> "ficha-${k.id}" to { Kit.previewAt(ctx, k.id, 350, 320) } }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            for ((name, render) in jobs) try {
                val rv = render() ?: continue
                val host = FrameLayout(ctx)
                host.addView(rv.apply(ctx, host))
            } catch (e: Throwable) { bad += "$name: ${e.javaClass.simpleName}: ${e.message}" }
        }
        assertTrue("Widgets que el launcher no podría inflar:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** Las animaciones de carga compilan en una GPU de verdad, se mueven, y con más batería hay más luz. */
    @Test fun chargingAnimationsDraw() {
        val w = 180; val h = 400; val egl = ChargeEgl(null, w, h); assertTrue("Sin GL en el emulador", egl.ok)
        try {
            val px = java.nio.ByteBuffer.allocateDirect(w * h * 4); val bad = ArrayList<String>()
            fun sum(): Long { px.clear(); GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px); var s = 0L; for (i in 0 until w * h) s += (px.get(i * 4).toInt() and 255) + (px.get(i * 4 + 1).toInt() and 255) + (px.get(i * 4 + 2).toInt() and 255); return s / (w * h) }
            for (st in Charge.ALL) {
                val p = ChargeProgram(ctx, st.id); if (!p.init()) { bad += "${st.id} no compiló"; continue }
                p.draw(w, h, 9f, 0.1f, 1f, st.color); val low = sum(); p.draw(w, h, 9f, 0.95f, 1f, st.color); val high = sum()
                if (GLES20.glGetError() != GLES20.GL_NO_ERROR) bad += "${st.id}: error de GL"
                if (low < 3 || high <= low) bad += "${st.id}: luz $low → $high"
            }
            // La capa del fondo de bloqueo: a medias deja ver lo de atrás; entera, lo tapa y lleva el número
            val layer = ChargeLayer(ctx, Charge.ALL[0]); if (!layer.init()) bad += "capa no compiló" else {
                fun over(k: Float): Long { GLES20.glClearColor(1f, 1f, 1f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); layer.draw(w, h, 9f, 0.6f, Charge.ALL[0].color, k); return sum() }
                val half = over(0.5f); val whole = over(1f); val before = IntArray(w * h) { px.getInt(it * 4) }
                layer.words(Charge.words(ctx, Charge.ALL[0], 60, w, h)); over(1f); val moved = (0 until w * h).filter { px.getInt(it * 4) != before[it] }
                // El número cae en el centro y el tiempo que falta, debajo: en GL la fila 0 es la de abajo
                val rows = moved.map { it / w }; val low = rows.count { it in h / 2 - (0.80f * w).toInt()..h / 2 - (0.64f * w).toInt() }; val mid = rows.count { it in h / 2 - w / 10..h / 2 + w / 8 }
                if (GLES20.glGetError() != GLES20.GL_NO_ERROR || half < whole + 150 || mid < 150 || low < 60) bad += "capa: $half, $whole, número $mid, abajo $low, total ${moved.size}"
            }
            val p = ChargeProgram(ctx, "pulso"); if (!p.init()) bad += "pulso no compiló" else {
                p.image(Charge.badge(ctx, 63), 0.40f, 0.125f); GLES20.glClearColor(0f, 0f, 0f, 1f)
                fun at(t: Float): Long { GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT); p.draw(w, h, t, 0f, 1f, Charge.ALL[0].color, over = true); return sum() }
                val mid = at(1f); val end = at(4.2f); if (mid < 15 || end > 2) bad += "pulso: $mid, al final $end"
            }
            assertTrue(bad.joinToString("\n"), bad.isEmpty())
        } finally { egl.release() }
    }

    /** «Suavizar el fondo» con una GPU de verdad: más intensidad, menos contraste, parejo en toda la pantalla y sin cambiar el brillo. */
    @Test fun softenBlursTheWholeWallpaper() {
        val w = 600; val h = 900
        val dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val ver = IntArray(2); EGL14.eglInitialize(dpy, ver, 0, ver, 1)
        val cfg = arrayOfNulls<android.opengl.EGLConfig>(1)
        EGL14.eglChooseConfig(dpy, intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_NONE), 0, cfg, 0, 1, IntArray(1), 0)
        val c = EGL14.eglCreateContext(dpy, cfg[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        val s = EGL14.eglCreatePbufferSurface(dpy, cfg[0], intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
        assertTrue("Sin GL en el emulador", EGL14.eglMakeCurrent(dpy, s, s, c))
        try {
            // Rayas horizontales blancas y negras, de 1/30 del alto
            val stripes: (Int, Int) -> Unit = { pw, ph ->
                GLES20.glViewport(0, 0, pw, ph); GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
                GLES20.glClearColor(0f, 0f, 0f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
                GLES20.glEnable(GLES20.GL_SCISSOR_TEST); GLES20.glClearColor(1f, 1f, 1f, 1f)
                for (i in 0 until 30 step 2) { GLES20.glScissor(0, ph * i / 30, pw, ph / 30); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT) }
                GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
            }
            val f = SoftenGl()
            assertTrue("Los programas no compilaron", f.init()); assertTrue("Destino incompleto", f.size(w, h))
            val px = java.nio.ByteBuffer.allocateDirect(w * h * 4)
            fun at(x: Int, yTop: Int) = px.get(((h - 1 - yTop) * w + x) * 4).toInt() and 0xFF
            fun shot(level: Int, k: Float) { stripes(w, h); f.draw(level, k, stripes); px.clear(); GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px) }
            fun contrast(x: Int, from: Int, to: Int) = (from..to).map { at(x, it) }.let { it.max() - it.min() }
            shot(Soften.OFF, 1f); assertTrue("Nítido: ${contrast(300, 300, 440)}", contrast(300, 300, 440) > 240)
            val seen = listOf(Soften.LOW, Soften.MID, Soften.HIGH).map { l ->
                shot(l, 1f)
                assertTrue("Error de GL", GLES20.glGetError() == GLES20.GL_NO_ERROR)
                val mean = (300 until 420).map { at(300, it) }.average()   // dos rayas blancas y dos negras
                assertTrue("Brillo con $l: $mean", mean in 115.0..140.0)
                assertTrue("Parejo de lado a lado con $l", kotlin.math.abs(contrast(5, 300, 440) - contrast(300, 300, 440)) < 12)
                contrast(300, 300, 440)
            }
            assertTrue("Contrastes: $seen", seen[0] < 245 && seen[1] < seen[0] - 20 && seen[2] < seen[1] && seen[2] < 90)
            shot(Soften.HIGH, 0.5f); val half = contrast(300, 300, 440)
            assertTrue("A medias: $half", half in 90..220)
        } finally {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(dpy, s); EGL14.eglDestroyContext(dpy, c)
        }
    }

    /** Un fondo realista se baja de internet, su huella coincide y Android lo puede reproducir. */
    @Test fun realisticSceneDownloadsAndPlays() {
        for (id in listOf("r_leon", "r_lluviacafe")) {
            val s = VideoScenes.find(id); assertTrue(s.id == id)
            val done = java.util.concurrent.CountDownLatch(1); var ok = false
            VideoStore.fetch(ctx, s, done = { ok = it; done.countDown() })
            assertTrue("$id: tardó demasiado", done.await(120, java.util.concurrent.TimeUnit.SECONDS))
            assertTrue("$id no se pudo bajar", ok && VideoStore.ready(ctx, s))
            val r = android.media.MediaMetadataRetriever()
            r.setDataSource(ctx, VideoStore.uri(ctx, s.base)!!)
            assertTrue("$id sin cuadros", r.getFrameAtTime(2_000_000L) != null); r.release()
            // Y se puede poner quieto, a buen tamaño
            val b = Stills.load(ctx, Stills.quiet(ctx, s), 1080); assertTrue("$id quieto: ${b?.width}", b != null && b.width >= 900)
        }
    }

    @Test fun mainScreenOpensWithoutAccessibilityErrors() {
        Prefs.setOnboarded(ctx, true)
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            sc.onActivity { a ->
                val root: View = a.window.decorView
                assertTrue("La pantalla quedó vacía", (root as android.view.ViewGroup).childCount > 0)
                val h = AccessibilityHierarchyAndroid.newBuilder(root).build()
                val errors = AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(AccessibilityCheckPreset.LATEST)
                    .flatMap { c -> try { c.runCheckOnHierarchy(h) } catch (e: Throwable) { emptyList() } }
                    .filter { it.type == AccessibilityCheckResultType.ERROR }
                assertTrue("Errores de accesibilidad:\n" + errors.joinToString("\n") { "${it.sourceCheckClass.simpleName}: ${it.element?.className}" }, errors.isEmpty())
            }
        }
    }
}
