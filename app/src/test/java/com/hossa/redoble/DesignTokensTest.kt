package com.hossa.redoble

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * El código de la app usa solo los tokens de [Tokens]: espacios de la escala en márgenes y rellenos,
 * duraciones con nombre y tamaños de letra de la escala en `ui.text`. Una línea con «// medida»
 * es una medida de un componente (no un espacio) y no se revisa.
 */
class DesignTokensTest {
    private val files = File("src/main/java/com/hossa/redoble").listFiles { f -> f.name.endsWith(".kt") }!!.toList()
    private val margin = Regex("""(?:topMargin|bottomMargin|marginStart|marginEnd|leftMargin|rightMargin)\s*=\s*(?:ui\.)?dp\((\d+)\)""")
    private val padding = Regex("""(?:setPadding|setMargins)\(((?:[^()]|\([^()]*\))*)\)""")
    private val dp = Regex("""dp\((\d+)\)""")
    private val text = Regex("""ui\.text\([^;]*?, ui\.[a-zA-Z]+, (\d+(?:\.\d+)?)f""")
    private val duration = Regex("""setDuration\((\d+)L?\)""")

    @Test fun onlyTokens() {
        val bad = ArrayList<String>()
        for (f in files) f.readLines().forEachIndexed { i, l ->
            if ("// medida" in l) return@forEachIndexed
            val at = "${f.name}:${i + 1}"
            val spaces = margin.findAll(l).map { it.groupValues[1].toInt() } +
                padding.findAll(l).flatMap { m -> dp.findAll(m.groupValues[1]).map { it.groupValues[1].toInt() } }
            spaces.filter { it !in Tokens.SPACE }.forEach { bad += "$at: espacio de $it dp fuera de la escala" }
            text.findAll(l).map { it.groupValues[1].toFloat() }.filter { it !in Tokens.TEXT_SP }.forEach { bad += "$at: letra de $it sp fuera de la escala" }
            duration.findAll(l).forEach { bad += "$at: duración ${it.groupValues[1]} ms sin token (usa Tokens.Motion)" }
        }
        assertTrue("Valores fuera de los tokens:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
