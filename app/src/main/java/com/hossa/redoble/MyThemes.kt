package com.hossa.redoble

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * «Mis temas»: el aspecto guardado con un nombre, para volver a él con un toque. Vive en su propio archivo.
 * Un tema no toca «Mi widget», las apps, la ciudad ni las reglas. Si usa una foto, guarda su propia copia.
 */
object MyThemes {
    const val MAX = 30
    const val NAME_MAX = 24
    private val ID = Regex("mio_[a-z0-9]{1,14}")
    private fun sp(ctx: Context) = ctx.getSharedPreferences("temas", Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.filesDir, "temas")
    fun picture(ctx: Context, id: String) = File(dir(ctx), "$id.jpg")
    fun photo(ctx: Context, id: String) = File(dir(ctx), "${id}_foto.jpg")

    private fun read(ctx: Context): List<JSONObject> = try {
        val a = JSONArray(sp(ctx).getString("list", "[]")); (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { valid(it) }
    } catch (e: Exception) { ErrorLog.quiet(e, "MyThemes.read"); emptyList() }
    private fun write(ctx: Context, list: List<JSONObject>) { sp(ctx).edit().putString("list", JSONArray(list).toString()).commit() }
    private fun valid(o: JSONObject) = ID.matches(o.optString("id")) && o.optString("name").isNotBlank() &&
        try { JSONObject(o.optString("code")).has("prefs") } catch (e: Exception) { false }

    /** Los temas propios, el más nuevo primero, listos para la pantalla Temas. */
    fun all(ctx: Context): List<Gallery.Look> = read(ctx).map { o ->
        val id = o.getString("id")
        Gallery.Look(id, o.getString("name").take(NAME_MAX), "Tu tema.", o.optInt("theme").coerceIn(0, Themes.ALL.size - 1), o.optString("scene"),
            o.optString("preset"), o.optInt("accent"), o.optString("skin"), own = o.optBoolean("own"), code = o.getString("code"),
            pic = picture(ctx, id).takeIf { it.exists() }, sign = o.optLong("photo"))
    }

    /** Guarda el aspecto de [ctx] (el de ahora, o el de un borrador). [pic]: cómo se ve su fondo, si no es una escena. Null si ya no caben más. */
    fun save(ctx: Context, name: String, pic: Bitmap? = null): String? {
        val list = read(ctx); if (list.size >= MAX || name.isBlank()) return null
        val id = "mio_" + Now.ms().toString(36) + list.size.toString(36)
        val o = JSONObject().put("id", id).put("name", name.trim().take(NAME_MAX)).put("code", Backup.themeJson(ctx))
            .put("theme", Prefs.theme(ctx)).put("accent", Prefs.accentIndex(ctx)).put("own", Prefs.ownAccent(ctx, Prefs.theme(ctx)))
            .put("scene", if (Prefs.wallStyle(ctx) == "anim") Prefs.liveScene(ctx) else "").put("preset", Prefs.preset(ctx)).put("skin", Prefs.playerSkin(ctx))
            .put("photo", photoSign(ctx))
        dir(ctx).mkdirs()
        val f = File(ctx.filesDir, "fondo.jpg")
        if (Prefs.wallStyle(ctx) == "photo" && f.exists()) f.copyTo(photo(ctx, id), overwrite = true)
        if (pic != null) picture(ctx, id).outputStream().use { pic.compress(Bitmap.CompressFormat.JPEG, 86, it) }
        write(ctx, listOf(o) + list)
        return id
    }

    fun rename(ctx: Context, id: String, name: String) {
        if (name.isBlank()) return
        write(ctx, read(ctx).onEach { if (it.getString("id") == id) it.put("name", name.trim().take(NAME_MAX)) })
    }

    fun delete(ctx: Context, id: String) {
        write(ctx, read(ctx).filter { it.getString("id") != id })
        picture(ctx, id).delete(); photo(ctx, id).delete()
    }

    /** Qué foto está puesta (0 si el fondo no es una foto): dos temas iguales con fotos distintas no se confunden. */
    fun photoSign(ctx: Context): Long = if (Prefs.wallStyle(ctx) == "photo") File(ctx.filesDir, "fondo.jpg").length() else 0L

    fun current(ctx: Context): Gallery.Look? {
        val mine = all(ctx); if (mine.isEmpty()) return null
        val now = Backup.themeJson(ctx); val ph = photoSign(ctx)
        return mine.firstOrNull { it.code == now && it.sign == ph }
    }

    /** Todos para una copia completa: las muestras van siempre; las fotos, hasta 3 MB en total. */
    fun export(ctx: Context): JSONObject? {
        val list = read(ctx); if (list.isEmpty()) return null
        val files = JSONObject(); var left = 3_000_000L
        for (o in list) for (f in listOf(picture(ctx, o.getString("id")), photo(ctx, o.getString("id")))) if (f.exists() && f.length() <= left) {
            left -= f.length(); files.put(f.name, Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
        }
        return JSONObject().put("list", JSONArray(list)).put("files", files)
    }

    /** Suma los temas de una copia a los que ya hay (los repetidos no se duplican). */
    fun import(ctx: Context, root: JSONObject) {
        val a = root.optJSONArray("list") ?: return
        val have = read(ctx); val ids = have.map { it.getString("id") }.toSet()
        val fresh = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { valid(it) && it.getString("id") !in ids }.distinctBy { it.getString("id") }.take(MAX - have.size)
        val files = root.optJSONObject("files"); dir(ctx).mkdirs()
        for (o in fresh) for (f in listOf(picture(ctx, o.getString("id")), photo(ctx, o.getString("id"))))
            files?.optString(f.name)?.takeIf { it.isNotBlank() }?.let { try { f.writeBytes(Base64.decode(it, Base64.NO_WRAP)) } catch (e: Exception) { ErrorLog.quiet(e, "MyThemes.import") } }
        write(ctx, have + fresh)
    }

    /** Los ajustes del aspecto en un archivo aparte: se puede armar un tema sin cambiar nada del teléfono. */
    class Draft(base: Context) : ContextWrapper(base) {
        init {
            val e = getSharedPreferences("redoble", Context.MODE_PRIVATE).edit().clear()
            for ((k, v) in base.getSharedPreferences("redoble", Context.MODE_PRIVATE).all) when (v) {
                is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); is Long -> e.putLong(k, v)
                is Float -> e.putFloat(k, v); is String -> e.putString(k, v); is Set<*> -> e.putStringSet(k, v.map { it.toString() }.toSet())
            }
            e.commit()
        }
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = super.getSharedPreferences(if (name == "redoble") "temas_borrador" else name, mode)
        override fun getApplicationContext(): Context = this
        fun close() { super.getSharedPreferences("temas_borrador", Context.MODE_PRIVATE).edit().clear().commit() }
    }

    /** Guarda [l] como tema propio sin aplicarlo. */
    fun saveDraft(ctx: Context, l: Gallery.Look, name: String): String? {
        val d = Draft(ctx)
        return try { Gallery.apply(d, l); save(d, name) } finally { d.close() }
    }
}
