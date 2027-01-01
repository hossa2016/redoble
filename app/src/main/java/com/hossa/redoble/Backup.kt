package com.hossa.redoble

import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Aplicación: guarda un registro local de los cierres inesperados (no se envía a ningún servidor). */
class PrismaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorLog.app = applicationContext
        Edition.ownCars = BuildConfig.OWN_CARS                // los autos que solo van en el APK de prueba
        LiquidGlass.levelIndex = { Prefs.glassLevel(it) }   // el motor de vidrio vive en :core:common
        GlassTint.start(this)                               // color del vidrio según el fondo
        I18n.langPref = { Prefs.lang(it) }                  // las traducciones viven en :core:i18n
        // Lo que suena vive en :feature:media; la app le dice cuál es su servicio y qué redibujar
        NowPlaying.listener = MediaListener::class.java
        NowPlaying.onArtLoaded = { NowPlaying.refresh(it) }
        // Un solo lugar reacciona a la música: los widgets (agrupados y sin redibujar con la
        // pantalla apagada), el Escenario Vivo y el registro de canciones
        PrismaProvider.onArrive = { c, cls, ids -> PlacedWidgets.claim(c, cls, ids) }   // «Vuelve a poner tus widgets»
        val app = this
        NowPlaying.state.drop(1).onEach {
            WidgetUpdates.requestUpdate(app, 600, playerOnly = true)
            Stage.changed(app)
            TourLog.changed(app)
        }.launchIn(kotlinx.coroutines.MainScope())
        Plus.paywallOn = BuildConfig.PLUS_PAYWALL           // el cobro vive en :core:billing
        VideoStore.dropRetired(this)
        Catalog.loadCached(this)                            // escenas del catálogo de internet ya aceptadas
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { ErrorLog.write(this, e) } catch (x: Throwable) { }
            prev?.uncaughtException(t, e)
        }
    }
}


/**
 * Copia de los ajustes en un archivo JSON (con la foto del fondo), para cambiar de
 * teléfono o volver a una configuración. También sirve para compartir un «setup»
 * sin datos personales ([share] = true: sin ciudad, coordenadas, foto ni nombres).
 */
object Backup {
    private const val PREFS = "redoble"
    /** Lo único que viaja en un setup compartido: aspecto y diseño (nada personal, ni apps, ni historial). */
    private val SHARE_TYPES: Map<String, String> = mapOf(
        "theme" to "i", "accent" to "i", "systemAccent" to "b", "iconMode" to "i", "dim" to "i", "wpMode" to "i",
        "wpPos" to "i", "wpZoom" to "i", "perRow" to "i", "preset" to "s", "appsCount" to "i", "wallStyle" to "s", "stillWall" to "s",
        "wallColor" to "i", "widgetStyle" to "s", "widgetColor" to "i", "playerTop" to "b", "liveScene" to "s",
        "themeFonts" to "b", "themeClock" to "b", "coverColor" to "b", "playerLarge" to "b", "playerSkin" to "s",
        "workshopFont" to "s", "liveStage" to "b", "stageScene" to "s", "coverAll" to "b", "poster" to "b",
        "rockVoice" to "b", "amp11" to "b", "ruleRain" to "b", "ruleNight" to "b", "ruleHeadphones" to "b", "tempF" to "b",
        "ordenBloques" to "s", "ordenCabecera" to "s", "bgAccent" to "i",
        "ruleWeekend" to "b", "ruleGig" to "b", "ruleCalm" to "b", "ownAccentIds" to "s",
    ) + Prefs.ELEMENTS.associate { "el_$it" to "b" } +
        Prefs.EDIT_PARTS.flatMap { listOf("es_$it" to "f", "ec_$it" to "i", "ef_$it" to "s") }
    private val SHAREABLE = SHARE_TYPES.keys
    /** Lo que guarda un tema propio: el aspecto. Ni las reglas automáticas, ni los grados, ni «Mi widget». */
    private val THEME_KEYS = SHAREABLE.filterNot { it.startsWith("rule") || it == "tempF" }.toSet()
    /** Nunca viajan en una copia (ni se restauran): claves y estados propios de este teléfono. */
    val PRIVATE = setOf("autoToken", "automation", "livePaused", "lastDraw", "recentThemes")

    fun toJson(ctx: Context, share: Boolean = false): JSONObject {
        val all = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
        val prefs = JSONObject()
        for ((k, v) in all.toSortedMap()) {
            if (share && k !in SHAREABLE) continue
            if (k in PRIVATE) continue
            val o = JSONObject()
            when (v) {
                is Boolean -> o.put("t", "b").put("v", v)
                is Int -> o.put("t", "i").put("v", v)
                is Long -> o.put("t", "l").put("v", v)
                is Float -> o.put("t", "f").put("v", v.toDouble())
                is String -> o.put("t", "s").put("v", v)
                is Set<*> -> o.put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> continue
            }
            prefs.put(k, o)
        }
        val root = JSONObject().put("app", "prisma-widgets").put("version", 1)
            .put("appVersion", BuildConfig.VERSION_NAME).put("prefs", prefs)
        // Aspecto de cada tipo de widget (opacidad y esquinas): vive en otro archivo. Va siempre, aunque esté
        // vacío, para que «Deshacer» también quite un aspecto que llegó con un código
        root.put("looks", JSONObject().apply { WidgetLook.exportTypes(ctx).forEach { (k, v) -> put(k, v) } })
        // Las capas de «Mi widget» (las de todas las copias; vacío = la plantilla)
        root.put("layers", if (Layers.custom(ctx)) Layers.toJson(Layers.load(ctx)) else "")
        if (!share) {
            val photo = File(ctx.filesDir, "fondo.jpg")
            if (photo.exists() && photo.length() < 8_000_000) root.put("photo", Base64.encodeToString(photo.readBytes(), Base64.NO_WRAP))
            MyThemes.export(ctx)?.let { root.put("misTemas", it) }
            MyWidgets.export(ctx)?.let { root.put("misWidgets", it) }
            // Las apps de cada tipo de widget, los que están puestos y las fotos de sus diseños
            root.put("appsTipo", AppSets.exportKinds(ctx)).put("puestos", PlacedWidgets.export(ctx)).put("imagenes", PlacedWidgets.images(ctx))
                .put("habitos", Habits.export(ctx)).put("fechas", Counts.export(ctx)).put("marcos", Frames.export(ctx)).put("notas", Memos.export(ctx)).put("carpetas", Folders.export(ctx))
        }
        return root
    }

    fun export(ctx: Context, uri: Uri) {
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(toJson(ctx).toString().toByteArray()) }
            ?: throw java.io.IOException("No se pudo escribir")
    }

    /** Aplica una copia; devuelve cuántos ajustes se restauraron. */
    fun apply(ctx: Context, root: JSONObject, only: Set<String>? = null): Int {
        if (root.optString("app") != "prisma-widgets") throw IllegalArgumentException("No es una copia de Glassbloom")
        val prefs = root.getJSONObject("prefs")
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = sp.all
        val ed = sp.edit()
        var n = 0
        val typeOf = mapOf("b" to Boolean::class, "i" to Int::class, "l" to Long::class, "f" to Float::class, "s" to String::class)
        val appCopies = Kit.ids(ctx, AppsWidget::class.java)
        for (k in prefs.keys()) {
            if (only != null && k !in only) continue
            // El grupo de cada copia de «Apps» va con su número: solo sirve si esa copia sigue puesta
            if (k.startsWith("aw_") && k.split("_").getOrNull(1)?.toIntOrNull() !in appCopies.toList()) continue
            if (k in PRIVATE) continue
            val o = prefs.optJSONObject(k) ?: continue
            // Un valor con otro tipo que el guardado cerraría la app al leerlo: se ignora
            val cur = current[k]
            val t = o.optString("t")
            // Setups compartidos: cada clave solo con su tipo conocido
            if (only != null && SHARE_TYPES[k] != t) continue
            if (cur != null && t != "set" && typeOf[t] != null && cur::class != typeOf[t]) continue
            if (t == "set" && cur != null && cur !is Set<*>) continue
            if (cur is Set<*> && t != "set") continue
            when (t) {
                "b" -> ed.putBoolean(k, o.getBoolean("v"))
                "i" -> ed.putInt(k, o.getInt("v"))
                "l" -> ed.putLong(k, o.getLong("v"))
                "f" -> ed.putFloat(k, o.getDouble("v").toFloat())
                "s" -> ed.putString(k, o.getString("v"))
                "set" -> { val a = o.getJSONArray("v"); ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                else -> continue
            }
            n++
        }
        ed.apply()
        // Aspecto de los widgets: si el código o la copia lo trae, reemplaza al actual (los códigos viejos no lo traen)
        root.optJSONObject("looks")?.let { lo ->
            WidgetLook.importTypes(ctx, lo.keys().asSequence().associateWith { lo.optInt(it, -1) }.filterValues { it >= 0 }, replace = true)
            n += lo.length()
        }
        if (root.has("layers")) {
            val doc = Layers.fromJson(root.optString("layers"))
            if (doc != null && doc.isNotEmpty()) Layers.save(ctx, doc) else Layers.reset(ctx)
        }
        if (only == null) root.optString("photo").takeIf { it.isNotBlank() }?.let {
            File(ctx.filesDir, "fondo.jpg").writeBytes(Base64.decode(it, Base64.NO_WRAP))
        }
        if (only == null) root.optJSONArray("misWidgets")?.let { MyWidgets.import(ctx, it) }
        if (only == null) root.optJSONObject("imagenes")?.let { PlacedWidgets.importImages(ctx, it) }
        if (only == null) root.optJSONObject("appsTipo")?.let { AppSets.importKinds(ctx, it) }
        if (only == null) root.optJSONArray("habitos")?.let { Habits.import(ctx, it) }
        if (only == null) root.optJSONArray("fechas")?.let { Counts.import(ctx, it) }
        if (only == null) root.optJSONArray("marcos")?.let { Frames.import(ctx, it) }
        if (only == null) root.optJSONArray("notas")?.let { Memos.import(ctx, it) }
        if (only == null) root.optJSONObject("carpetas")?.let { Folders.import(ctx, it) }
        if (only == null) root.optJSONArray("puestos")?.let { PlacedWidgets.import(ctx, it) }
        if (only == null) root.optJSONObject("misTemas")?.let { MyThemes.import(ctx, it) }
        return n
    }

    fun import(ctx: Context, uri: Uri): Int {
        // Máximo 24 MB (una copia normal pesa mucho menos)
        val text = ctx.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var total = 0
            while (true) { val r = input.read(buf); if (r < 0) break; total += r
                if (total > 24 * 1024 * 1024) throw java.io.IOException("Archivo muy grande"); bytes.write(buf, 0, r) }
            bytes.toString("UTF-8")
        } ?: throw java.io.IOException("No se pudo leer")
        return apply(ctx, JSONObject(text))
    }

    /** Código corto para compartir un setup (sin datos personales): texto en Base64 comprimido. */
    fun shareCode(ctx: Context): String {
        return pack(toJson(ctx, share = true).toString())
    }

    /** Un código de diseño dentro de cualquier texto. Los de antes empezaban por PRISMA: y siguen sirviendo. */
    val CODE = Regex("(?:GLASSBLOOM|PRISMA):[A-Za-z0-9_\\-=+/]+")

    /** Un JSON de aspecto como código GLASSBLOOM: para compartir. */
    fun pack(json: String): String {
        val bytes = json.toByteArray()
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(bos).use { it.write(bytes) }
        return "GLASSBLOOM:" + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP or Base64.URL_SAFE)
    }

    fun applyCode(ctx: Context, code: String): Int {
        val raw = code.trim().removePrefix("GLASSBLOOM:").removePrefix("PRISMA:")
        val gz = Base64.decode(raw, Base64.NO_WRAP or Base64.URL_SAFE)
        val text = java.util.zip.GZIPInputStream(gz.inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }
        return apply(ctx, JSONObject(text), SHAREABLE)
    }

    /** El aspecto de ahora como tema (mismo formato que un diseño compartido, pero sin «Mi widget»). Igual aspecto = mismo texto. */
    fun themeJson(ctx: Context): String {
        val all = toJson(ctx, share = true).getJSONObject("prefs")
        val prefs = JSONObject(); all.keys().asSequence().filter { it in THEME_KEYS }.sorted().forEach { prefs.put(it, all.get(it)) }
        val looks = JSONObject(); WidgetLook.exportTypes(ctx).toSortedMap().forEach { (k, v) -> looks.put(k, v) }
        return JSONObject().put("app", "prisma-widgets").put("version", 1).put("prefs", prefs).put("looks", looks).toString()
    }

    /** Pone un tema guardado con [themeJson]: lo que el tema no trae vuelve a lo de fábrica; lo demás no se toca. */
    fun applyTheme(ctx: Context, json: String) {
        val root = JSONObject(json); root.remove("layers"); root.getJSONObject("prefs")
        val e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        THEME_KEYS.forEach { e.remove(it) }
        e.commit()
        apply(ctx, root, THEME_KEYS)
    }

    /** Vuelve el aspecto a una foto tomada con [shareCode] (para «Deshacer cambios»). */
    fun restoreStyle(ctx: Context, code: String): Int {
        val e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        SHAREABLE.forEach { e.remove(it) }
        e.commit()
        return applyCode(ctx, code)
    }
}
