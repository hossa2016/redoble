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

    /** El desenfoque del fondo con una GPU de verdad: dentro del cristal las rayas se funden; fuera quedan intactas. */
    @Test fun frostBlursOnlyInsideTheGlass() {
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
            val f = FrostGl()
            assertTrue("Los programas no compilaron", f.init()); assertTrue("Destino incompleto", f.size(w, h))
            stripes(w, h)
            f.draw(listOf(FrostZone(100f, 150f, 500f, 450f, 60f)), 1f, 0f, 2f, stripes)
            assertTrue("Error de GL", GLES20.glGetError() == GLES20.GL_NO_ERROR)
            val px = java.nio.ByteBuffer.allocateDirect(w * h * 4); GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px)
            fun at(x: Int, yTop: Int) = px.get(((h - 1 - yTop) * w + x) * 4).toInt() and 0xFF
            fun contrast(x: Int, from: Int, to: Int) = (from..to).map { at(x, it) }.let { it.max() - it.min() }
            assertTrue("Dentro: contraste ${contrast(300, 230, 370)}", contrast(300, 230, 370) < 150)
            assertTrue("Fuera (abajo): contraste ${contrast(300, 560, 700)}", contrast(300, 560, 700) > 240)
            assertTrue("Fuera (al lado): contraste ${contrast(50, 230, 370)}", contrast(50, 230, 370) > 240)
            // La esquina del rectángulo queda fuera de la curva: sin tocar
            assertTrue("Esquina: ${at(103, 153)}", at(103, 153) < 10 || at(103, 153) > 245)
        } finally {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(dpy, s); EGL14.eglDestroyContext(dpy, c)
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
