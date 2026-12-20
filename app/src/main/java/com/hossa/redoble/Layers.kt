package com.hossa.redoble

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * «Mi widget»: un widget descrito como una lista de capas en vez de un diseño fijo en el código.
 * Cada capa tiene un tipo y sus ajustes; la lista se guarda como JSON (por copia del widget,
 * igual que el aspecto), así se puede copiar, compartir y volver a la plantilla.
 *
 * Tipos: glass (vidrio de fondo), cover (carátula), text (un dato o un texto propio),
 * progress (barra de la canción), buttons (anterior/pausa/siguiente) y drop (gota).
 */
data class Layer(
    val id: String,
    val kind: String,
    var visible: Boolean = true,
    var data: String = "",          // text: song, artist, time, date, battery, weather, free
    var text: String = "",          // text con data = free
    var size: Int = 14,             // text: tamaño en un widget 4×2 (se escala); drop: diámetro
    var bold: Boolean = false,
    var color: String = "white",    // text: white, ice, cover · progress: cover, ice
    var level: Int = 1,             // glass: 0 Sutil, 1 Marcado, 2 Extremo
    var shape: String = "round",    // cover: round, circle
    var style: String = "pills",    // buttons: pills, icons
)

object Layers {
    val DATA = listOf("song", "artist", "time", "date", "battery", "weather", "free")
    /** Nombre visible de cada dato (se traduce al mostrarlo). */
    val DATA_NAME = mapOf("song" to "Canción", "artist" to "Artista", "time" to "Hora", "date" to "Fecha",
        "battery" to "Batería", "weather" to "Clima", "free" to "Texto propio")
    val KIND_NAME = mapOf("glass" to "Vidrio", "cover" to "Carátula", "text" to "Texto", "progress" to "Barra de progreso",
        "buttons" to "Botones", "drop" to "Gota")
    /** Los tipos que solo pueden estar una vez (los textos pueden repetirse). */
    val SINGLE = setOf("glass", "cover", "progress", "buttons", "drop")
    const val MAX_LAYERS = 14

    /** La plantilla: el reproductor de vidrio, capa por capa. */
    fun template(): MutableList<Layer> = mutableListOf(
        Layer("glass", "glass", level = 1),
        Layer("cover", "cover"),
        Layer("title", "text", data = "song", size = 17, bold = true),
        Layer("artist", "text", data = "artist", size = 13, color = "ice"),
        Layer("progress", "progress", color = "cover"),
        Layer("buttons", "buttons"),
        Layer("drop", "drop", size = 14),
    )

    fun name(ctx: Context, l: Layer): String = I18n.tr(ctx, if (l.kind == "text") DATA_NAME[l.data] ?: "Texto" else KIND_NAME[l.kind] ?: l.kind)

    // ------------------------------------------------------------------ JSON

    fun toJson(list: List<Layer>): String = JSONArray().apply {
        list.forEach { l ->
            put(JSONObject().put("id", l.id).put("kind", l.kind).put("visible", l.visible).put("data", l.data).put("text", l.text)
                .put("size", l.size).put("bold", l.bold).put("color", l.color).put("level", l.level).put("shape", l.shape).put("style", l.style))
        }
    }.toString()

    /** Lee una lista; descarta lo que no entiende y limita valores (puede venir de un código compartido). */
    fun fromJson(s: String?): MutableList<Layer>? {
        if (s.isNullOrBlank()) return null
        return try {
            val a = JSONArray(s); val out = mutableListOf<Layer>(); val seen = HashSet<String>()
            for (i in 0 until minOf(a.length(), MAX_LAYERS)) {
                val o = a.optJSONObject(i) ?: continue
                val kind = o.optString("kind")
                if (kind !in KIND_NAME) continue
                if (kind in SINGLE && out.any { it.kind == kind }) continue
                val id = o.optString("id").take(24).ifBlank { "l$i" }
                if (!seen.add(id)) continue
                out += Layer(id, kind, o.optBoolean("visible", true),
                    o.optString("data").takeIf { it in DATA } ?: if (kind == "text") "free" else "",
                    o.optString("text").take(40), o.optInt("size", 14).coerceIn(6, 40), o.optBoolean("bold"),
                    o.optString("color", "white").takeIf { it in setOf("white", "ice", "cover") } ?: "white",
                    o.optInt("level", 1).coerceIn(0, 2),
                    o.optString("shape", "round").takeIf { it in setOf("round", "circle") } ?: "round",
                    o.optString("style", "pills").takeIf { it in setOf("pills", "icons") } ?: "pills")
            }
            out
        } catch (e: Exception) { null }
    }

    // ------------------------------------------------------------------ Guardado (por copia)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("layers", Context.MODE_PRIVATE)

    /** Las capas de la copia [copy] (si tiene las suyas), si no las de todas, si no la plantilla. */
    fun load(ctx: Context, copy: Int? = null): MutableList<Layer> {
        val p = sp(ctx)
        if (copy != null && copy >= 0) fromJson(p.getString("doc@$copy", null))?.let { return it }
        return fromJson(p.getString("doc", null)) ?: template()
    }
    fun save(ctx: Context, list: List<Layer>, copy: Int? = null) =
        sp(ctx).edit().putString(if (copy != null && copy >= 0) "doc@$copy" else "doc", toJson(list)).apply()
    fun custom(ctx: Context, copy: Int? = null) = sp(ctx).contains(if (copy != null && copy >= 0) "doc@$copy" else "doc")
    fun reset(ctx: Context, copy: Int? = null) = sp(ctx).edit().remove(if (copy != null && copy >= 0) "doc@$copy" else "doc").apply()
    fun forget(ctx: Context, id: Int) = sp(ctx).edit().remove("doc@$id").apply()

    /** ¿Alguna copia muestra este dato? (para redibujar solo cuando hace falta) */
    fun shows(ctx: Context, data: String, ids: IntArray): Boolean =
        (ids.map { load(ctx, it) } + listOf(load(ctx))).any { doc -> doc.any { it.visible && it.kind == "text" && it.data == data } }

    /** El texto que muestra una capa de texto ahora. */
    fun value(ctx: Context, l: Layer, track: Pair<String, String>?): String = when (l.data) {
        "song" -> track?.first ?: I18n.tr(ctx, "Nada sonando")
        "artist" -> track?.second ?: I18n.tr(ctx, "Toca para abrir tu música")
        "time" -> Kit.hm(ctx)
        "date" -> java.text.SimpleDateFormat("EEEE d", java.util.Locale.forLanguageTag(I18n.lang(ctx))).format(java.util.Date())
            .replaceFirstChar { it.uppercase() }
        "battery" -> "${BatteryMonitor.level(ctx)} %"
        "weather" -> if (Prefs.weatherAt(ctx) > 0L) "${Prefs.weatherTemp(ctx)}°" + Prefs.weatherDesc(ctx).takeIf { it.isNotBlank() }?.let { " · ${I18n.tr(ctx, it)}" }.orEmpty()
            else I18n.tr(ctx, "Sin clima")
        else -> l.text.ifBlank { I18n.tr(ctx, "Buen día") }
    }
}
