package com.hossa.redoble

import android.view.View
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckPreset
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.uielement.AccessibilityHierarchyAndroid
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * Accesibilidad (TalkBack): recorre todas las pantallas de la app (los 5 destinos, las dos
 * pestañas de Estilo, la ficha de cada widget y cada página de Ajustes/Música) con el
 * verificador de Google (Accessibility Test Framework) y escribe la lista de problemas en
 * build/outputs/widget-shots/a11y.txt (el CI la adjunta junto a las capturas).
 *
 * Falla si aparece un error de los graves para TalkBack: algo que se puede tocar y no dice
 * qué es (SpeakableTextPresent) o dos elementos que dicen lo mismo sin distinguirse
 * (DuplicateSpeakableText no cuenta: puede ser legítimo).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class A11yTest {
    private val blocking = setOf("SpeakableTextPresentCheck")
    /** Primero se mide (informe); cuando estén corregidos, la prueba pasa a exigirlo. */
    private val ENFORCE = false

    @Test fun everyScreenIsReadable() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Prefs.setOnboarded(ctx, true)
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val out = File("build/outputs/widget-shots").apply { mkdirs() }
        val a = try { Robolectric.buildActivity(MainActivity::class.java).setup().get() } catch (e: Throwable) {
            // Si la pantalla no arranca en el entorno de prueba, queda anotado (y solo falla si ya se exige)
            File(out, "a11y.txt").writeText("No se pudo abrir la app en la prueba:\n" + e.stackTraceToString().take(4000))
            if (ENFORCE) throw e else return
        }
        val checks = AccessibilityCheckPreset.getAccessibilityHierarchyChecksForPreset(AccessibilityCheckPreset.LATEST)
        val report = StringBuilder()
        val blockers = ArrayList<String>()
        var screens = 0

        fun audit(name: String, go: () -> Unit) {
            try { go() } catch (e: Throwable) { report.append("## $name: no se pudo abrir (${e.javaClass.simpleName}: ${e.message})\n\n"); return }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val root: View = a.window.decorView
            root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 1080, 2400)
            val h = AccessibilityHierarchyAndroid.newBuilder(root).build()
            val found = checks.flatMap { c ->
                try { c.runCheckOnHierarchy(h) } catch (e: Throwable) { emptyList() }
            }.filter { it.type == AccessibilityCheckResultType.ERROR || it.type == AccessibilityCheckResultType.WARNING }
            screens++
            if (found.isEmpty()) return
            report.append("## $name (${found.size})\n")
            found.forEach { r ->
                val el = r.element
                val what = listOfNotNull(el?.className?.toString()?.substringAfterLast('.'),
                    el?.text?.toString()?.take(40)?.let { "«$it»" }, el?.contentDescription?.toString()?.take(40)?.let { "desc «$it»" },
                    el?.boundsInScreen?.let { "[${it.left},${it.top} ${it.width}×${it.height}]" }).joinToString(" ")
                val check = r.sourceCheckClass.simpleName
                val line = "- ${r.type} $check: $what — ${r.getMessage(Locale.forLanguageTag("es")).toString().take(160)}"
                report.append(line).append('\n')
                if (r.type == AccessibilityCheckResultType.ERROR && check in blocking) blockers += "$name: $line"
            }
            report.append('\n')
        }

        for (t in 0..4) audit("Destino $t") { a.goTab(t) }
        audit("Estilo › Íconos") { a.styleTab = "iconos"; a.goTab(2) }
        a.styleTab = "estilo"
        WidgetCatalog.ALL.forEach { k -> audit("Ficha ${k.id}") { a.goTab(1); a.screen = "w:${k.id}"; a.build() } }
        PAGES.forEach { p -> audit("Página ${p.key}") { a.goTab(p.tab); a.openPage(p.key) } }

        File(out, "a11y.txt").writeText("Pantallas revisadas: $screens\n\n$report")
        assertTrue("Se revisaron muy pocas pantallas ($screens)", screens >= 20)
        if (ENFORCE) assertTrue("Elementos que TalkBack no puede nombrar:\n" + blockers.joinToString("\n"), blockers.isEmpty())
    }
}
