package com.hossa.redoble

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
