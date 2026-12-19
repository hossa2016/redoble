package com.hossa.redoble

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
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { ErrorLog.write(this, e) } catch (x: Throwable) { }
            prev?.uncaughtException(t, e)
        }
    }
}

/** Registro de errores en el teléfono; el usuario decide si lo comparte. */
object ErrorLog {
    private const val MAX = 40_000
    fun file(ctx: Context) = File(ctx.filesDir, "errores.txt")

    @Synchronized
    fun write(ctx: Context, e: Throwable, note: String = "cierre") {
        val f = file(ctx)
        val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
        val head = "=== ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} · $note · " +
            "Prisma ${BuildConfig.VERSION_NAME} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n"
        val old = if (f.exists()) f.readText() else ""
        f.writeText((old + head + sw.toString().take(6000) + "\n").takeLast(MAX))
    }

    /** Para los errores que la app atrapa y sigue funcionando. */
    private val lastSoft = HashMap<String, Long>()
    fun soft(ctx: Context, e: Throwable, where: String) {
        // El mismo error, como mucho una vez cada 10 min: el registro no se llena con repeticiones
        val key = where + "|" + e.javaClass.name
        val now = System.currentTimeMillis()
        synchronized(lastSoft) { if (now - (lastSoft[key] ?: 0L) < 10 * 60_000L) return; lastSoft[key] = now }
        try { write(ctx, e, where) } catch (x: Throwable) { }
    }

    /** Contexto de la app, para registrar desde lugares sin Context a mano. */
    @Volatile var app: Context? = null
    /** Error atrapado donde antes se ignoraba en silencio: queda en el registro (con el mismo límite). */
    fun quiet(e: Throwable, where: String) { app?.let { soft(it, e, where) } }

    fun has(ctx: Context) = file(ctx).let { it.exists() && it.length() > 0 }
    fun clear(ctx: Context) { file(ctx).delete() }

    /** Abre «Compartir» con el texto del registro. */
    fun share(ctx: Context) {
        val text = file(ctx).takeIf { it.exists() }?.readText() ?: return
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Prisma Widgets · informe de errores")
            putExtra(Intent.EXTRA_TEXT, text)
        }, "Enviar informe de errores").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
        "wpPos" to "i", "wpZoom" to "i", "perRow" to "i", "preset" to "s", "appsCount" to "i", "wallStyle" to "s",
        "wallColor" to "i", "widgetStyle" to "s", "widgetColor" to "i", "playerTop" to "b", "liveScene" to "s",
        "themeFonts" to "b", "themeClock" to "b", "coverColor" to "b", "playerLarge" to "b", "playerSkin" to "s",
        "workshopFont" to "s", "liveStage" to "b", "stageScene" to "s", "coverAll" to "b", "poster" to "b",
        "rockVoice" to "b", "amp11" to "b", "ruleRain" to "b", "ruleNight" to "b", "ruleHeadphones" to "b", "tempF" to "b",
        "ordenBloques" to "s", "ordenCabecera" to "s", "bgAccent" to "i",
        "ruleWeekend" to "b", "ruleGig" to "b", "ruleCalm" to "b", "ownAccentIds" to "s",
    ) + Prefs.ELEMENTS.associate { "el_$it" to "b" } +
        Prefs.EDIT_PARTS.flatMap { listOf("es_$it" to "f", "ec_$it" to "i", "ef_$it" to "s") }
    private val SHAREABLE = SHARE_TYPES.keys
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
        if (!share) {
            val photo = File(ctx.filesDir, "fondo.jpg")
            if (photo.exists() && photo.length() < 8_000_000) root.put("photo", Base64.encodeToString(photo.readBytes(), Base64.NO_WRAP))
        }
        return root
    }

    fun export(ctx: Context, uri: Uri) {
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(toJson(ctx).toString().toByteArray()) }
            ?: throw java.io.IOException("No se pudo escribir")
    }

    /** Aplica una copia; devuelve cuántos ajustes se restauraron. */
    fun apply(ctx: Context, root: JSONObject, only: Set<String>? = null): Int {
        if (root.optString("app") != "prisma-widgets") throw IllegalArgumentException("No es una copia de Prisma")
        val prefs = root.getJSONObject("prefs")
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = sp.all
        val ed = sp.edit()
        var n = 0
        val typeOf = mapOf("b" to Boolean::class, "i" to Int::class, "l" to Long::class, "f" to Float::class, "s" to String::class)
        for (k in prefs.keys()) {
            if (only != null && k !in only) continue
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
        if (only == null) root.optString("photo").takeIf { it.isNotBlank() }?.let {
            File(ctx.filesDir, "fondo.jpg").writeBytes(Base64.decode(it, Base64.NO_WRAP))
        }
        return n
    }

    fun import(ctx: Context, uri: Uri): Int {
        // Máximo 15 MB (una copia normal pesa mucho menos)
        val text = ctx.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var total = 0
            while (true) { val r = input.read(buf); if (r < 0) break; total += r
                if (total > 15 * 1024 * 1024) throw java.io.IOException("Archivo muy grande"); bytes.write(buf, 0, r) }
            bytes.toString("UTF-8")
        } ?: throw java.io.IOException("No se pudo leer")
        return apply(ctx, JSONObject(text))
    }

    /** Código corto para compartir un setup (sin datos personales): texto en Base64 comprimido. */
    fun shareCode(ctx: Context): String {
        val bytes = toJson(ctx, share = true).toString().toByteArray()
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(bos).use { it.write(bytes) }
        return "PRISMA:" + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP or Base64.URL_SAFE)
    }

    fun applyCode(ctx: Context, code: String): Int {
        val raw = code.trim().removePrefix("PRISMA:")
        val gz = Base64.decode(raw, Base64.NO_WRAP or Base64.URL_SAFE)
        val text = java.util.zip.GZIPInputStream(gz.inputStream()).use { it.readBytes().toString(Charsets.UTF_8) }
        return apply(ctx, JSONObject(text), SHAREABLE)
    }

    /** Vuelve el aspecto a una foto tomada con [shareCode] (para «Deshacer cambios»). */
    fun restoreStyle(ctx: Context, code: String): Int {
        val e = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        SHAREABLE.forEach { e.remove(it) }
        e.commit()
        return applyCode(ctx, code)
    }
}
