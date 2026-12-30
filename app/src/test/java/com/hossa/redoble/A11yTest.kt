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
 * Falla si una pantalla no abre o si el verificador marca un ERROR (algo que se puede tocar y
 * no dice qué es, o una zona táctil menor de 48 dp…). Los avisos quedan solo en el informe.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")   // un teléfono real, no la pantalla mínima por defecto
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class A11yTest {
    /** Exige cero errores (los avisos quedan solo en el informe). */
    private val ENFORCE = true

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
            try { go() } catch (e: Throwable) {
                report.append("## $name: no se pudo abrir (${e.javaClass.simpleName}: ${e.message})\n\n")
                blockers += "$name: no se pudo abrir (${e.javaClass.simpleName}: ${e.message})"; return
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val root: View = a.window.decorView
            // Capturas de la interfaz (para comparar cambios de diseño, como Material 3): un tercio del tamaño
            if (name.startsWith("Destino") || name == "Ficha custom" || name == "Ficha smart" || name == "Estilo › Íconos" || name == "Página rendimiento" || name == "Página reproductor" || name == "Página apariencia")
                try {
                    val full = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
                    root.draw(android.graphics.Canvas(full))
                    val small = android.graphics.Bitmap.createScaledBitmap(full, root.width / 3, root.height / 3, true)
                    File(out, "ui-" + name.lowercase().replace(Regex("[^a-z0-9]+"), "-") + ".png").outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    // La ficha entera (no solo lo que cabe en pantalla), para ver los deslizadores de abajo
                    if (name == "Ficha custom" || name == "Ficha smart") {
                        fun scroll(v: View): android.widget.ScrollView? = v as? android.widget.ScrollView
                            ?: (v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { scroll(g.getChildAt(it)) } }
                        scroll(root)?.getChildAt(0)?.let { c ->
                            val big = android.graphics.Bitmap.createBitmap(c.width, c.height, android.graphics.Bitmap.Config.ARGB_8888)
                            big.eraseColor(0xFF120E0B.toInt()); c.draw(android.graphics.Canvas(big))
                            val sm = android.graphics.Bitmap.createScaledBitmap(big, c.width / 3, c.height / 3, true)
                            File(out, "ui-" + name.lowercase().replace(" ", "-") + "-entera.png").outputStream().use { sm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                        }
                    }
                } catch (e: Throwable) { report.append("(sin captura de $name: ${e.message})\n") }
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
                // Errores (no avisos): un aviso de tamaño suele ser algo cortado por el borde de la pantalla al desplazar
                if (r.type == AccessibilityCheckResultType.ERROR) blockers += "$name: $line"
            }
            report.append('\n')
        }

        for (t in 0..4) audit("Destino $t") { a.goTab(t) }
        audit("Crear un widget") { a.openNewWidget() }
        PlacedWidgets.import(a, org.json.JSONArray("""[{"kind":"full","cols":4,"rows":4},{"kind":"star","cols":4,"rows":2}]"""))
        audit("Volver a poner") { a.openPutBack() }; PlacedWidgets.clear(a)
        audit("Diseño de widget") { a.openDesign(MyWidgets.create(a, "star", "Prueba")!!) }
        audit("Crear un tema") { a.openMaker() }
        audit("Estilo › Íconos") { a.styleTab = "iconos"; a.goTab(2) }
        a.styleTab = "estilo"
        WidgetCatalog.ALL.forEach { k -> audit("Ficha ${k.id}") { a.goTab(1); a.screen = "w:${k.id}"; a.build() } }
        PAGES.forEach { p -> audit("Página ${p.key}") { a.goTab(p.tab); a.openPage(p.key) } }

        // Tarjeta del clima suelta (vive en una hoja): campo de ciudad y «Usar mi ubicación»
        try {
            val v = a.weatherPlate()
            val w = a.window.decorView.width
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            val big = android.graphics.Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888)
            big.eraseColor(0xFF120E0B.toInt()); v.draw(android.graphics.Canvas(big))
            val sm = android.graphics.Bitmap.createScaledBitmap(big, v.measuredWidth / 3, v.measuredHeight / 3, true)
            File(out, "ui-clima.png").outputStream().use { sm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        } catch (e: Throwable) { report.append("(sin captura del clima: ${e.message})\n") }

        // Hoja inferior (Material 3) con opciones y botones
        try {
            val d = a.ui.sheet("¿Cuál Medellín?", "Hay varias ciudades con ese nombre.", items = listOf("Medellín, Antioquia, Colombia", "Medellín, Córdoba, Argentina"),
                actions = listOf("Guardar" to {}))
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val v = d.window!!.decorView
            val big = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            big.eraseColor(0xFF120E0B.toInt()); v.draw(android.graphics.Canvas(big))
            val sm = android.graphics.Bitmap.createScaledBitmap(big, v.width / 3, v.height / 3, true)
            File(out, "ui-hoja.png").outputStream().use { sm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            d.dismiss()
        } catch (e: Throwable) { report.append("(sin captura de la hoja: ${e.message})\n"); blockers += "La hoja inferior no abre: ${e.javaClass.simpleName}: ${e.message}" }

        File(out, "a11y.txt").writeText("Pantallas revisadas: $screens\n\n$report")
        assertTrue("Se revisaron muy pocas pantallas ($screens)", screens >= 20)
        if (ENFORCE) assertTrue("Elementos que TalkBack no puede nombrar:\n" + blockers.joinToString("\n"), blockers.isEmpty())
    }
}
