package com.hossa.redoble

import android.content.Context
import java.util.Locale

/**
 * Idiomas: español (base), inglés y portugués.
 * Los textos se escriben en español en el código y se traducen al mostrarlos,
 * con el diccionario de assets/i18n.tsv (es · en · pt). Las frases con datos
 * usan {} como comodín (por ejemplo «Semana {} · {} min»).
 */
object I18n {
    @Volatile private var loaded = false
    private val exact = HashMap<String, Array<String>>()
    private val patterns = ArrayList<Pair<Regex, Array<String>>>()
    private val upper = HashMap<String, Array<String>>()

    /** "es", "en" o "pt". */
    /** Idioma elegido en Ajustes ("auto", "es", "en" o "pt"). La app lo conecta al arrancar (PrismaApp). */
    @Volatile var langPref: (Context) -> String = { "auto" }

    fun lang(ctx: Context): String {
        val pref = langPref(ctx)
        if (pref != "auto") return pref
        // Otros idiomas (hindi, indonesio, alemán…): inglés, que entiende más gente que el español
        return when (Locale.getDefault().language) { "es", "ca", "gl", "eu" -> "es"; "pt" -> "pt"; else -> "en" }  // catalán, gallego y euskera: español
    }

    fun locale(ctx: Context): Locale = when (lang(ctx)) {
        "en" -> Locale.US; "pt" -> Locale("pt", "BR"); else -> Locale("es", "CO")
    }

    private fun load(ctx: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                ctx.assets.open("i18n.tsv").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        if (line.isBlank() || line.startsWith("#")) return@forEach
                        val c = line.split('\t').map { it.replace("\\n", "\n") }
                        if (c.size < 3) return@forEach
                        val tr = arrayOf(c[1], c[2])
                        if (c[0].contains("{}")) {
                            val rx = c[0].split("{}").joinToString("(.+?)") { Regex.escape(it) }
                            patterns.add(Regex("^$rx$", RegexOption.DOT_MATCHES_ALL) to tr)
                        } else exact[c[0]] = tr
                    }
                }
            } catch (e: Exception) { ErrorLog.quiet(e, "I18n:47") }
            exact.forEach { (k, v) -> upper.putIfAbsent(k.uppercase(), v) }
            // Los patrones más largos primero («Tema {}, elegido» antes que «Tema {}»)
            patterns.sortByDescending { it.first.pattern.length }
            loaded = true
        }
    }

    /** Traduce un texto escrito en español; si no está en el diccionario, queda igual. */
    fun tr(ctx: Context, s: String): String {
        if (s.isEmpty()) return s
        val l = lang(ctx)
        if (l == "es") return s
        load(ctx)
        val i = if (l == "en") 0 else 1
        exact[s]?.let { return it[i] }
        // Mismo texto con o sin punto final (la clave puede no llevarlo)
        if (s.endsWith(".")) exact[s.dropLast(1)]?.let { return if (it[i].endsWith(".")) it[i] else it[i] + "." }
        else exact["$s."]?.let { return it[i].removeSuffix(".") }
        // Mayúsculas (títulos de sección)
        if (s == s.uppercase() && s != s.lowercase()) {
            upper[s]?.let { return it[i].uppercase() }
        }
        // Las frases con datos se buscan una vez y se recuerdan (también las que no se encuentran)
        val memo = if (i == 0) memoEn else memoPt
        memo[s]?.let { return it }
        var res = s
        for ((rx, t) in patterns) {
            val m = rx.matchEntire(s) ?: continue
            var out = t[i]
            // Los datos de la frase se traducen también si están en el diccionario
            m.groupValues.drop(1).forEach { g -> out = out.replaceFirst("{}", exact[g]?.get(i) ?: g) }
            res = out
            break
        }
        if (memo.size > 3000) memo.clear()
        memo[s] = res
        return res
    }
    private val memoEn = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val memoPt = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun tr(ctx: Context, s: CharSequence): CharSequence = if (s is String) tr(ctx, s) else s

    /** Traduce las descripciones para TalkBack de una pantalla entera. */
    fun translateTree(ctx: Context, v: android.view.View) {
        if (lang(ctx) == "es") return
        v.contentDescription?.let { d -> if (d is String) v.contentDescription = tr(ctx, d) }
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) translateTree(ctx, v.getChildAt(i))
    }

    /** Fecha larga con el formato del idioma ("d 'de' MMMM" → "MMMM d" en inglés). */
    fun dateFormat(ctx: Context, es: String): String = when (lang(ctx)) {
        "en" -> when (es) { "d 'de' MMMM" -> "MMMM d"; "EEEE, d 'de' MMMM" -> "EEEE, MMMM d"; "EEEE · d 'de' MMMM" -> "EEEE · MMMM d"; else -> es }
        else -> es
    }
}
