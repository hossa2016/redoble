package com.hossa.redoble

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Todo texto visible que pasa por los ayudantes de la interfaz (notas, títulos, botones,
 * interruptores, hojas e I18n.tr) debe tener su fila en assets/i18n.tsv (inglés y portugués).
 * Lee el código fuente: atrapa los textos nuevos que se olvidan de traducir.
 */
class I18nCoverageTest {
    private val pat = Regex("""(?:I18n\.tr\([^,()]+,\s*|ui\.(?:note|sectionTitle|secondary|primary|label)\(|switchRow\(|ui\.sheet\()"((?:[^"\\$]|\\.)+)"""")
    private val ignore = setOf("−", "+", "ajustar", "{} h")

    @Test fun visibleTextsAreTranslated() {
        val root = listOf(File("src/main"), File("app/src/main")).first { it.exists() }
        // El diccionario vive en el módulo :core:i18n
        val tsv = listOf(File("../core/i18n/src/main/assets/i18n.tsv"), File("core/i18n/src/main/assets/i18n.tsv")).first { it.exists() }
        val keys = tsv.readLines()
            .map { it.split('\t') }.filter { it.size >= 3 && it[1].isNotBlank() && it[2].isNotBlank() }.map { it[0].replace("\\n", "\n") }.toHashSet()
        val missing = ArrayList<String>()
        File(root, "java/com/hossa/redoble").listFiles { f -> f.name.endsWith(".kt") }!!.forEach { f ->
            val s = f.readText()
            for (m in pat.findAll(s)) {
                val t = m.groupValues[1].replace("\\\"", "\"").replace("\\n", "\n")
                if (t in keys || t in ignore) continue
                // Frases partidas con «+» se arman en tiempo de ejecución: no se comparan aquí
                if (s.substring(m.range.last + 1).trimStart().startsWith("+")) continue
                missing += "${f.name}: ${t.take(80)}"
            }
        }
        assertTrue("Textos sin traducir en i18n.tsv:\n" + missing.joinToString("\n"), missing.isEmpty())
    }
}
