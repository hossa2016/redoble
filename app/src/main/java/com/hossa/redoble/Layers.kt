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
 * progress (barra de la canción), buttons (anterior/pausa/siguiente), drop (gota), analog (reloj de agujas),
 * ring (anillo de batería), apps (accesos a tus apps), shape (forma de color) e image (una foto
 * propia: de fondo o en lugar de la carátula; el archivo queda en el teléfono, ver [LayerImages]).
 */
data class Layer(
    val id: String,
    val kind: String,
    var visible: Boolean = true,
    var data: String = "",          // text: song, artist, time, date, battery, weather, free
    var text: String = "",          // text con data = free · image: nombre del archivo
    var size: Int = 14,             // text: tamaño en un widget 4×2 (se escala); drop: diámetro
    var bold: Boolean = false,
    var color: String = "white",    // text: white, ice, cover · progress: cover, ice
    var level: Int = 1,             // glass: 0 Sutil, 1 Marcado, 2 Extremo · image: oscurecer 0 poco, 1 medio, 2 mucho
    var shape: String = "round",    // cover: round, circle · image: back (fondo), cover (en lugar de la carátula)
    var style: String = "pills",    // buttons: pills, icons
    var align: String = "auto",     // text: auto (según el tamaño), left, center, right
    var x: Float = -1f,             // posición libre (centro, fracción del ancho 0..1); -1 = automática
    var y: Float = -1f,             // ídem del alto
    var form: String = "",          // cómo se dibuja su dato (ver LayerForms); vacío = la de siempre
) {
    val free get() = x >= 0f && y >= 0f
    /** El archivo de imagen propia que usa, si usa alguno. */
    val photo get() = if (kind == "image" || kind == "ring" && form == "photo") text else ""
}

object Layers {
    val DATA = listOf("song", "artist", "time", "date", "battery", "weather", "event", "free")
    /** Nombre visible de cada dato (se traduce al mostrarlo). */
    val DATA_NAME = mapOf("song" to "Canción", "artist" to "Artista", "time" to "Hora", "date" to "Fecha",
        "battery" to "Batería", "weather" to "Clima", "event" to "Próximo evento", "free" to "Texto propio")
    val KIND_NAME = mapOf("glass" to "Vidrio", "cover" to "Carátula", "text" to "Texto", "progress" to "Barra de progreso",
        "buttons" to "Botones", "drop" to "Gota", "image" to "Imagen propia",
        "analog" to "Reloj de agujas", "ring" to "Anillo de batería", "apps" to "Mis apps", "shape" to "Forma de color", "sky" to "Clima", "cal" to "Fecha")
    /** Los tipos que solo pueden estar una vez (los textos pueden repetirse). */
    val SINGLE = setOf("glass", "cover", "progress", "buttons", "drop", "image", "apps")
    private val IMG_NAME = Regex("^img_[a-z0-9]{1,14}\\.jpg$")
    const val MAX_LAYERS = 14
    const val TEXT_MAX = 120
    val ALIGNS = listOf("auto", "left", "center", "right")
    /** Las capas que se pueden poner en una posición libre (botones y vidrio tienen su sitio fijo). */
    val MOVABLE = setOf("text", "cover", "progress", "drop", "analog", "ring", "apps", "shape", "sky", "cal")
    /** Las que no tienen sitio en la columna: siempre van donde se pongan. */
    val ALWAYS_FREE = setOf("analog", "ring", "apps", "shape", "sky", "cal")
    /** Las que se miden en porcentaje del lado corto del widget (no en tamaño de letra). */
    val BIG = setOf("analog", "ring", "shape", "sky", "cal")
    /** Colores que se pueden elegir (además del de la carátula). */
    val COLORS = linkedMapOf("white" to "Blanco", "ice" to "Hielo", "cover" to "Carátula", "lila" to "Lila", "azul" to "Azul", "turquesa" to "Turquesa",
        "verde" to "Verde", "ambar" to "Ámbar", "rojo" to "Rojo", "rosa" to "Rosa")
    fun color(name: String, cover: Int): Int = when (name) {
        "ice" -> 0xFFB9D4EC.toInt(); "cover" -> androidx.core.graphics.ColorUtils.blendARGB(cover, android.graphics.Color.WHITE, 0.25f)
        "lila" -> 0xFFB79CFF.toInt(); "azul" -> 0xFF5AA9FF.toInt(); "turquesa" -> 0xFF48D6C8.toInt(); "verde" -> 0xFF6FE08A.toInt()
        "ambar" -> 0xFFFFB84D.toInt(); "rojo" -> 0xFFFF6B5E.toInt(); "rosa" -> 0xFFFF8FB4.toInt(); else -> android.graphics.Color.WHITE
    }
    val SHAPES = linkedMapOf("circle" to "Círculo", "round" to "Redondeada", "pill" to "Píldora", "halo" to "Aro", "heart" to "Corazón", "star" to "Estrella")
    private fun pos(v: Double): Float = if (v.isNaN() || v < 0.0) -1f else v.coerceIn(0.0, 1.0).toFloat()

    /** Mueve la capa de [from] a [to] (para arrastrar en la lista). */
    fun move(list: List<Layer>, from: Int, to: Int): MutableList<Layer> = list.toMutableList().apply {
        if (from in indices) add(to.coerceIn(0, size - 1), removeAt(from))
    }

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

    /**
     * Plantillas: los diseños de los widgets de siempre, armados con capas, para partir de uno
     * y cambiarlo a gusto. La primera es la plantilla base.
     */
    val PRESETS: List<Pair<String, () -> MutableList<Layer>>> = listOf(
        "Reproductor de cristal" to { template() },
        "Reproductor mínimo" to { mutableListOf(
            Layer("glass", "glass", level = 0), Layer("cover", "cover"),
            Layer("title", "text", data = "song", size = 16, bold = true),
            Layer("artist", "text", data = "artist", size = 12, color = "ice"),
            Layer("buttons", "buttons", style = "icons")) },
        "Reloj" to { mutableListOf(
            Layer("glass", "glass", level = 1),
            Layer("time", "text", data = "time", size = 40, bold = true, align = "center"),
            Layer("date", "text", data = "date", size = 14, color = "ice", align = "center"),
            Layer("drop", "drop", size = 14)) },
        "Reloj y música" to { mutableListOf(
            Layer("glass", "glass", level = 1), Layer("cover", "cover", shape = "circle"),
            Layer("time", "text", data = "time", size = 26, bold = true),
            Layer("title", "text", data = "song", size = 14, bold = true),
            Layer("artist", "text", data = "artist", size = 12, color = "ice"),
            Layer("buttons", "buttons", style = "icons")) },
        "Estado del día" to { mutableListOf(
            Layer("glass", "glass", level = 1),
            Layer("time", "text", data = "time", size = 28, bold = true),
            Layer("date", "text", data = "date", size = 13, color = "ice"),
            Layer("weather", "text", data = "weather", size = 13),
            Layer("battery", "text", data = "battery", size = 13, color = "ice"),
            Layer("drop", "drop", size = 12)) },
        "Saludo" to { mutableListOf(
            Layer("glass", "glass", level = 1),
            Layer("hello", "text", data = "free", text = "", size = 24, bold = true, align = "center"),
            Layer("date", "text", data = "date", size = 13, color = "ice", align = "center"),
            Layer("weather", "text", data = "weather", size = 13, color = "cover", align = "center")) },
        "Reloj de agujas" to { mutableListOf(
            Layer("glass", "glass", level = 1),
            Layer("analog", "analog", size = 80, color = "ice", x = 0.25f, y = 0.5f),
            Layer("date", "text", data = "date", size = 18, bold = true, align = "center", x = 0.73f, y = 0.3f),
            Layer("weather", "text", data = "weather", size = 13, color = "ice", align = "center", x = 0.73f, y = 0.52f),
            Layer("battery", "text", data = "battery", size = 13, color = "ice", align = "center", x = 0.73f, y = 0.72f)) },
        "Panel del día" to { mutableListOf(
            Layer("glass", "glass", level = 1),
            Layer("time", "text", data = "time", size = 38, bold = true, align = "center", x = 0.3f, y = 0.3f),
            Layer("date", "text", data = "date", size = 14, color = "ice", align = "center", x = 0.3f, y = 0.56f),
            Layer("ring", "ring", size = 56, color = "verde", x = 0.8f, y = 0.38f),
            Layer("event", "text", data = "event", size = 13, align = "center", x = 0.5f, y = 0.83f)) },
        "Mis apps" to { mutableListOf(
            Layer("glass", "glass", level = 0),
            Layer("time", "text", data = "time", size = 30, bold = true, align = "center", x = 0.5f, y = 0.24f),
            Layer("date", "text", data = "date", size = 13, color = "ice", align = "center", x = 0.5f, y = 0.45f),
            Layer("apps", "apps", size = 34, x = 0.5f, y = 0.74f)) },
        "Océano" to { mutableListOf(
            Layer("glass", "glass", level = 0),
            Layer("s1", "shape", shape = "circle", color = "azul", size = 90, level = 1, x = 0.86f, y = 0.24f),
            Layer("s2", "shape", shape = "circle", color = "turquesa", size = 46, level = 1, x = 0.66f, y = 0.82f),
            Layer("time", "text", data = "time", size = 40, bold = true, align = "center", x = 0.31f, y = 0.36f),
            Layer("weather", "text", data = "weather", size = 14, color = "ice", align = "center", x = 0.31f, y = 0.68f)) },
        "Noche lila" to { mutableListOf(
            Layer("glass", "glass", level = 0),
            Layer("s1", "shape", shape = "circle", color = "lila", size = 100, level = 1, x = 0.14f, y = 0.3f),
            Layer("s2", "shape", shape = "halo", color = "rosa", size = 60, level = 2, x = 0.88f, y = 0.72f),
            Layer("time", "text", data = "time", size = 40, bold = true, align = "center", x = 0.5f, y = 0.4f),
            Layer("date", "text", data = "date", size = 14, color = "lila", align = "center", x = 0.5f, y = 0.7f)) },
        "Agenda y música" to { mutableListOf(
            Layer("glass", "glass", level = 1),
            Layer("s1", "shape", shape = "pill", color = "ambar", size = 44, level = 0, x = 0.5f, y = 0.24f),
            Layer("event", "text", data = "event", size = 16, bold = true, align = "center", x = 0.5f, y = 0.24f),
            Layer("title", "text", data = "song", size = 14, bold = true, align = "center", x = 0.5f, y = 0.57f),
            Layer("buttons", "buttons", style = "icons")) },
    )

    /** Lo que cambia en una plantilla cuando el widget es cuadrado o alto: capa → (x, y, tamaño); null la oculta. */
    private val SQUARE: Map<String, Map<String, Triple<Float, Float, Int>?>> = mapOf(
        "Reloj de agujas" to mapOf("analog" to Triple(0.5f, 0.37f, 62), "date" to Triple(0.5f, 0.79f, 16), "weather" to Triple(0.5f, 0.91f, 12), "battery" to null),
        "Panel del día" to mapOf("time" to Triple(0.5f, 0.17f, 28), "date" to Triple(0.5f, 0.33f, 13), "ring" to Triple(0.5f, 0.6f, 38), "event" to Triple(0.5f, 0.9f, 12)),
        "Océano" to mapOf("s2" to Triple(0.2f, 0.88f, 34), "time" to Triple(0.5f, 0.42f, 40), "weather" to Triple(0.5f, 0.64f, 14)),
        "Noche lila" to mapOf("s2" to Triple(0.86f, 0.86f, 36)),
        "Agenda y música" to mapOf("s1" to Triple(0.5f, 0.2f, 27), "event" to Triple(0.5f, 0.2f, 13), "title" to Triple(0.5f, 0.52f, 14)))
    /** La plantilla [i] acomodada a un widget de ese tamaño. */
    fun preset(i: Int, wDp: Int, hDp: Int): MutableList<Layer> {
        val (name, make) = PRESETS[i]; val doc = make()
        val to = SQUARE[name]?.takeIf { wDp < hDp * 1.35f } ?: return doc
        for (l in doc) if (l.id in to) { val p = to[l.id]; if (p == null) l.visible = false else { l.x = p.first; l.y = p.second; l.size = p.third } }
        return doc
    }

    fun name(ctx: Context, l: Layer): String = I18n.tr(ctx, if (l.kind == "text") DATA_NAME[l.data] ?: "Texto" else if (l.kind == "ring") "Batería" else KIND_NAME[l.kind] ?: l.kind)

    // ------------------------------------------------------------------ JSON

    fun toJson(list: List<Layer>): String = JSONArray().apply {
        list.forEach { l ->
            put(JSONObject().put("id", l.id).put("kind", l.kind).put("visible", l.visible).put("data", l.data).put("text", l.text)
                .put("size", l.size).put("bold", l.bold).put("color", l.color).put("level", l.level).put("shape", l.shape).put("style", l.style).put("align", l.align).put("x", l.x.toDouble()).put("y", l.y.toDouble())
                .apply { if (l.form.isNotBlank()) put("form", l.form) })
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
                val img = kind == "image"
                val form = o.optString("form").takeIf { it in LayerForms.VALID[kind].orEmpty() }.orEmpty()
                out += Layer(id, kind, o.optBoolean("visible", true),
                    o.optString("data").takeIf { it in DATA } ?: if (kind == "text") "free" else "",
                    // Una imagen solo puede nombrar un archivo propio de la carpeta (nada de rutas)
                    o.optString("text").take(40).let { if (img || form == "photo") it.takeIf { n -> IMG_NAME.matches(n) } ?: "" else it },
                    if (kind in BIG) o.optInt("size", 60).coerceIn(15, 160) else o.optInt("size", 14).coerceIn(6, when (kind) { "apps" -> 60; "text" -> TEXT_MAX; else -> 40 }), o.optBoolean("bold"),
                    o.optString("color", "white").takeIf { it in COLORS || kind == "ring" && it == LayerForms.CHARGE } ?: "white",
                    o.optInt("level", 1).coerceIn(0, 2),
                    if (img) o.optString("shape").takeIf { it in setOf("back", "cover") } ?: "back"
                    else if (kind == "shape") o.optString("shape").takeIf { it in SHAPES } ?: "circle"
                    else o.optString("shape", "round").takeIf { it in setOf("round", "circle") } ?: "round",
                    o.optString("style", "pills").takeIf { it in setOf("pills", "icons") } ?: "pills",
                    o.optString("align", "auto").takeIf { it in ALIGNS } ?: "auto",
                    pos(o.optDouble("x", if (kind in ALWAYS_FREE) 0.5 else -1.0)), pos(o.optDouble("y", if (kind in ALWAYS_FREE) 0.5 else -1.0)), form)
                    .let { if (kind in ALWAYS_FREE && !it.free) it.copy(x = 0.5f, y = 0.5f) else it }
            }
            out
        } catch (e: Exception) { null }
    }

    // ------------------------------------------------------------------ Guardado (por copia)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("layers", Context.MODE_PRIVATE)

    /** ¿Este número tiene sus propias capas? Las copias puestas (0 o más) y los diseños de «Mis widgets» (-100 o menos). */
    fun keyed(copy: Int?) = copy != null && (copy >= 0 || MyWidgets.isDesign(copy))

    /** Las capas de la copia [copy] (si tiene las suyas), si no las de todas, si no la plantilla. */
    fun load(ctx: Context, copy: Int? = null): MutableList<Layer> {
        val p = sp(ctx)
        if (keyed(copy)) {
            fromJson(p.getString("doc@$copy", null))?.let { return it }
            MyWidgets.linkOf(ctx, copy!!)?.let { d -> fromJson(p.getString("doc@$d", null))?.let { return it } }
        }
        return fromJson(p.getString("doc", null)) ?: template()
    }
    fun save(ctx: Context, list: List<Layer>, copy: Int? = null) =
        sp(ctx).edit().putString(if (keyed(copy)) "doc@$copy" else "doc", toJson(list)).apply()
    fun custom(ctx: Context, copy: Int? = null) = sp(ctx).contains(if (keyed(copy)) "doc@$copy" else "doc")
    fun reset(ctx: Context, copy: Int? = null) = sp(ctx).edit().remove(if (keyed(copy)) "doc@$copy" else "doc").apply()
    /** Tras restaurar en otro teléfono, Android da números nuevos a las copias: se leen todas y luego se escriben. */
    fun restored(ctx: Context, old: IntArray, new: IntArray) {
        val p = sp(ctx); val e = p.edit()
        val docs = old.indices.filter { it < new.size }.mapNotNull { i -> p.getString("doc@${old[i]}", null)?.let { new[i] to it } }
        old.forEach { e.remove("doc@$it") }
        docs.forEach { (id, d) -> e.putString("doc@$id", d) }
        e.apply()
    }
    fun forget(ctx: Context, id: Int) {
        // Su imagen propia se borra si ninguna otra lista la usa
        val mine = fromJson(sp(ctx).getString("doc@$id", null))?.map { it.photo }.orEmpty()
        sp(ctx).edit().remove("doc@$id").apply()
        mine.forEach { if (it.isNotBlank() && !inUse(ctx, it)) LayerImages.delete(ctx, it) }
    }
    /** Todas las fotos que usan las listas guardadas. */
    fun images(ctx: Context): List<String> = sp(ctx).all.values.filterIsInstance<String>().flatMap { fromJson(it).orEmpty() }.map { it.photo }.filter { it.isNotBlank() }.distinct()
    /** ¿Alguna lista guardada usa este archivo de imagen? */
    fun inUse(ctx: Context, name: String): Boolean = name in Counts.photos(ctx) || name in Frames.photos(ctx) || sp(ctx).all.values.any { v ->
        v is String && fromJson(v)?.any { it.photo == name } == true }

    /** ¿Alguna copia muestra este dato? (para redibujar solo cuando hace falta) */
    fun shows(ctx: Context, data: String, ids: IntArray): Boolean =
        (ids.map { load(ctx, it) } + listOf(load(ctx))).any { doc -> doc.any { it.visible && LayerForms.data(it) == data } }

    /** El texto que muestra una capa de texto ahora. */
    fun value(ctx: Context, l: Layer, track: Pair<String, String>?): String = when (l.data) {
        "song" -> track?.first ?: Player.idleText(ctx).first
        "artist" -> track?.second ?: Player.idleText(ctx).second
        "time" -> Kit.hm(ctx)
        "date" -> java.text.SimpleDateFormat("EEEE d", java.util.Locale.forLanguageTag(I18n.lang(ctx))).format(Now.date())
            .replaceFirstChar { it.uppercase() }
        "battery" -> BatteryMonitor.level(ctx).let { if (it < 0) "— %" else "$it %" }
        "weather" -> if (Prefs.weatherFresh(ctx)) "${Prefs.weatherTemp(ctx)}°" + Prefs.weatherDesc(ctx).takeIf { it.isNotBlank() }?.let { " · ${I18n.tr(ctx, it)}" }.orEmpty()
            else I18n.tr(ctx, "Sin clima")
        "event" -> if (!Extras.hasCalendar(ctx)) I18n.tr(ctx, "Sin permiso de la agenda") else Extras.nextEvent(ctx).ifBlank { I18n.tr(ctx, "Sin eventos pronto") }
        else -> l.text.ifBlank { I18n.tr(ctx, "Buen día") }
    }
}

/**
 * Imágenes propias de «Mi widget»: una copia reducida (lado mayor 720 px, JPEG) en la carpeta privada
 * de la app. No viajan en el código para compartir (pesarían demasiado); si falta el archivo, la capa
 * simplemente no se dibuja.
 */
object LayerImages {
    private const val MAX = 720
    private val cache = android.util.LruCache<String, android.graphics.Bitmap>(3)
    private fun dir(ctx: Context) = java.io.File(ctx.filesDir, "layers").apply { mkdirs() }

    fun load(ctx: Context, name: String): android.graphics.Bitmap? {
        if (name.isBlank()) return null
        cache.get(name)?.takeIf { !it.isRecycled }?.let { return it }
        val f = java.io.File(dir(ctx), name); if (!f.isFile) return null
        return try { android.graphics.BitmapFactory.decodeFile(f.path)?.also { cache.put(name, it) } }
        catch (e: Exception) { ErrorLog.quiet(e, "LayerImages.load"); null }
    }

    /** Copia la imagen elegida; devuelve el nombre del archivo nuevo, o null si no se pudo leer. */
    fun save(ctx: Context, uri: android.net.Uri): String? = try {
        val cr = ctx.contentResolver
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX) sample *= 2
        val raw = cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
        if (raw == null) null else {
            val k = minOf(1f, MAX.toFloat() / maxOf(raw.width, raw.height))
            val b = if (k < 1f) android.graphics.Bitmap.createScaledBitmap(raw, (raw.width * k).toInt().coerceAtLeast(1), (raw.height * k).toInt().coerceAtLeast(1), true) else raw
            val name = "img_" + Now.ms().toString(36)
            java.io.File(dir(ctx), "$name.jpg").outputStream().use {
                // Con fondo transparente se guarda como PNG (la silueta se conserva); el nombre es solo un nombre
                if (b.hasAlpha() && clear(b)) b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) else b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
            "$name.jpg"
        }
    } catch (e: Exception) { ErrorLog.quiet(e, "LayerImages.save"); null }

    /** ¿Tiene de verdad partes transparentes? */
    private fun clear(b: android.graphics.Bitmap): Boolean {
        for (y in 0 until b.height step maxOf(1, b.height / 40)) for (x in 0 until b.width step maxOf(1, b.width / 40)) if (android.graphics.Color.alpha(b.getPixel(x, y)) < 128) return true
        return false
    }

    fun delete(ctx: Context, name: String) {
        if (name.isBlank() || name.contains('/')) return
        cache.remove(name); java.io.File(dir(ctx), name).delete()
    }
}
