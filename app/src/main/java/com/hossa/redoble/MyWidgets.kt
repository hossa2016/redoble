package com.hossa.redoble

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Las apps de un widget: las suyas (por copia o por diseño), las del tipo, o ninguna (y entonces usa «Mis apps»).
 * El orden manda: en «Apps destacadas» las primeras ocupan los lugares grandes.
 */
object AppSets {
    data class Set(val apps: List<String>, val layout: String = "hero", val auto: Boolean = false, val icons: String = "color")
    /** El color de los íconos: todos a color, solo los grandes, o todos blancos. */
    val ICONS = linkedMapOf("color" to "A color", "mix" to "Solo grandes", "mono" to "Sin color")
    val LAYOUTS = linkedMapOf("hero" to "Una protagonista", "duo" to "Dos grandes", "mosaic" to "Mosaico")
    /** Cuántas apps caben en cada tipo de widget. */
    fun max(kind: String) = when (kind) { "drops" -> Prefs.GROUP_SLOTS; "star" -> 7; else -> 4 }
    private val PKG = Regex("[A-Za-z0-9_.]{1,200}")
    private fun sp(ctx: Context) = ctx.getSharedPreferences("appsets", Context.MODE_PRIVATE)
    private fun key(kind: String, id: Int?) = if (Layers.keyed(id)) "$kind@$id" else kind

    fun toJson(s: Set): String = JSONObject().put("apps", JSONArray(s.apps)).put("layout", s.layout).put("auto", s.auto).put("icons", s.icons).toString()
    fun fromJson(t: String?): Set? = try {
        if (t.isNullOrBlank()) null else JSONObject(t).let { o ->
            val a = o.optJSONArray("apps") ?: JSONArray()
            Set((0 until a.length()).map { a.optString(it) }.filter { PKG.matches(it) }.distinct().take(Prefs.GROUP_SLOTS),
                o.optString("layout").takeIf { it in LAYOUTS } ?: "hero", o.optBoolean("auto"),
                o.optString("icons").takeIf { it in ICONS } ?: "color") }
    } catch (e: Exception) { null }

    /** Lo propio de la copia o diseño [id]; si no, lo de su diseño; si no, lo del tipo; null = «Mis apps». */
    fun own(ctx: Context, kind: String, id: Int? = null): Set? {
        val p = sp(ctx)
        if (Layers.keyed(id)) {
            fromJson(p.getString("$kind@$id", null))?.let { return it }
            MyWidgets.linkOf(ctx, id!!)?.let { d -> return fromJson(p.getString("$kind@$d", null)) }
        }
        return fromJson(p.getString(kind, null))
    }
    fun load(ctx: Context, kind: String, id: Int? = null): Set = own(ctx, kind, id) ?: Set(mine(ctx).take(max(kind)))
    fun save(ctx: Context, kind: String, s: Set, id: Int? = null) = sp(ctx).edit().putString(key(kind, id), toJson(s)).apply()
    fun reset(ctx: Context, kind: String, id: Int? = null) = sp(ctx).edit().remove(key(kind, id)).apply()

    fun hasOwn(ctx: Context, kind: String, id: Int) = sp(ctx).contains("$kind@$id")
    /** Las de cada tipo de widget (sin las de cada copia), para la copia completa. */
    fun exportKinds(ctx: Context) = JSONObject().apply { MyWidgets.KINDS.forEach { k -> sp(ctx).getString(k, null)?.let { put(k, it) } } }
    fun importKinds(ctx: Context, o: JSONObject) = MyWidgets.KINDS.forEach { k -> fromJson(o.optString(k))?.let { save(ctx, k, it) } }

    /** «Mis apps» que siguen instaladas. */
    private fun mine(ctx: Context) = (0 until Prefs.usedSlots(ctx)).map { Prefs.app(ctx, it) }.filter { it.isNotBlank() }.distinct()
    fun installed(ctx: Context, pkg: String) = pkg.isNotBlank() && ctx.packageManager.getLaunchIntentForPackage(pkg) != null

    fun forget(ctx: Context, id: Int) {
        val e = sp(ctx).edit(); sp(ctx).all.keys.filter { it.endsWith("@$id") }.forEach { e.remove(it) }; e.apply()
    }
    fun restored(ctx: Context, old: IntArray, new: IntArray) {
        val p = sp(ctx); val e = p.edit(); val moved = ArrayList<Pair<String, String>>()
        for (i in old.indices) p.all.keys.filter { it.endsWith("@${old[i]}") }.forEach { k ->
            if (i < new.size) moved += "${k.substringBefore('@')}@${new[i]}" to (p.getString(k, "") ?: ""); e.remove(k) }
        moved.forEach { (k, v) -> e.putString(k, v) }; e.apply()
    }

    // Cuántas veces se abrió cada app desde «Apps destacadas» (solo se cuenta aquí, en el teléfono)
    private fun taps(ctx: Context) = ctx.getSharedPreferences("toques", Context.MODE_PRIVATE)
    fun tapped(ctx: Context, pkg: String) = taps(ctx).edit().putInt(pkg, taps(ctx).getInt(pkg, 0) + 1).apply()
    /** Las apps en el orden en que se muestran: con «automático», las más abiertas primero. */
    fun ordered(ctx: Context, s: Set): List<String> = if (s.auto) s.apps.sortedByDescending { taps(ctx).getInt(it, 0) } else s.apps
}

/**
 * «Mis widgets»: diseños guardados con su nombre. Cada uno tiene un número negativo (desde -100) y sus capas y apps se
 * guardan con ese número, igual que las de una copia. Una copia puesta desde un diseño queda unida a él: si el diseño cambia, ella también.
 */
object MyWidgets {
    const val MAX = 30
    const val NAME_MAX = 24
    /** Los widgets que se pueden diseñar. */
    val KINDS = setOf("custom", "drops", "star")
    class Design(val id: Int, val name: String, val kind: String, val draft: Boolean)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("mis_widgets", Context.MODE_PRIVATE)
    fun isDesign(id: Int?) = id != null && id <= -100

    private fun every(ctx: Context): List<Design> = try {
        val a = JSONArray(sp(ctx).getString("list", "[]"))
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Design(it.optInt("id"), it.optString("name").take(NAME_MAX), it.optString("kind"), it.optBoolean("draft")) }
            .filter { isDesign(it.id) && it.kind in KINDS && it.name.isNotBlank() }
    } catch (e: Exception) { ErrorLog.quiet(e, "MyWidgets"); emptyList() }
    private fun write(ctx: Context, l: List<Design>) = sp(ctx).edit().putString("list", JSONArray(l.map {
        JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind).put("draft", it.draft) }).toString()).commit()

    /** Los guardados (los que se acaban de abrir y nadie tocó todavía no cuentan). */
    fun all(ctx: Context) = every(ctx).filter { !it.draft }
    fun get(ctx: Context, id: Int) = every(ctx).firstOrNull { it.id == id }

    fun freeName(ctx: Context, base: String): String {
        val used = every(ctx).map { it.name }.toSet(); val b = base.take(NAME_MAX - 3)
        return if (b !in used) b else generateSequence(2) { it + 1 }.map { "$b $it" }.first { it !in used }
    }

    /** Un diseño nuevo. Queda como borrador hasta que se cambie, se nombre o se ponga. Null si ya no caben más. */
    fun create(ctx: Context, kind: String, name: String, doc: List<Layer>? = null, set: AppSets.Set? = null, draft: Boolean = true): Int? {
        purge(ctx)
        val l = every(ctx); if (l.size >= MAX) return null
        val id = sp(ctx).getInt("next", -100); sp(ctx).edit().putInt("next", id - 1).commit()
        if (doc != null) Layers.save(ctx, doc, id)
        if (set != null) AppSets.save(ctx, kind, set, id)
        write(ctx, listOf(Design(id, freeName(ctx, name), kind, draft)) + l)
        return id
    }
    private fun change(ctx: Context, id: Int, f: (Design) -> Design) = write(ctx, every(ctx).map { if (it.id == id) f(it) else it })
    /** Se cambió algo suyo: deja de ser borrador. */
    fun touched(ctx: Context, id: Int?) { if (isDesign(id) && get(ctx, id!!)?.draft == true) change(ctx, id) { Design(it.id, it.name, it.kind, false) } }
    fun rename(ctx: Context, id: Int, name: String) { if (name.isNotBlank()) change(ctx, id) { Design(it.id, name.trim().take(NAME_MAX), it.kind, false) } }

    /** Borra un diseño. Las copias puestas se quedan como están (pasan a tener lo suyo propio). */
    fun delete(ctx: Context, id: Int) {
        val d = get(ctx, id) ?: return
        for (c in copies(ctx, id)) {
            if (d.kind == "custom") Layers.save(ctx, Layers.load(ctx, id), c)
            AppSets.own(ctx, d.kind, id)?.let { AppSets.save(ctx, d.kind, it, c) }
            sp(ctx).edit().remove("link@$c").commit()
        }
        write(ctx, every(ctx).filter { it.id != id })
        if (expected(ctx)?.first == id) clearExpected(ctx)
        Layers.forget(ctx, id); AppSets.forget(ctx, id)
    }
    /** Quita los borradores que nadie usó. */
    fun purge(ctx: Context) = every(ctx).filter { it.draft && copies(ctx, it.id).isEmpty() && expected(ctx)?.first != it.id }.forEach { delete(ctx, it.id) }

    // ---- Copias unidas a un diseño

    fun linkOf(ctx: Context, copy: Int): Int? = if (copy < 0) null else sp(ctx).getInt("link@$copy", 0).takeIf { isDesign(it) }
    fun copies(ctx: Context, id: Int): List<Int> = sp(ctx).all.filter { (k, v) -> k.startsWith("link@") && v == id }.keys.mapNotNull { it.substringAfter('@').toIntOrNull() }

    /** Se va a poner una copia del diseño [id]: la próxima copia nueva de su tipo será suya (hasta 10 minutos). */
    fun expect(ctx: Context, id: Int, before: IntArray) { touched(ctx, id)
        sp(ctx).edit().putString("expect", JSONObject().put("id", id).put("at", Now.ms()).put("before", JSONArray(before.toList())).toString()).commit() }
    fun clearExpected(ctx: Context) { sp(ctx).edit().remove("expect").commit() }
    private fun expected(ctx: Context): Pair<Int, List<Int>>? = try {
        sp(ctx).getString("expect", null)?.let { JSONObject(it) }?.takeIf { Now.ms() - it.getLong("at") in 0..600_000L }?.let { o ->
            val a = o.getJSONArray("before"); o.getInt("id") to (0 until a.length()).map { a.getInt(it) } }
    } catch (e: Exception) { null }

    /** Al dibujar una copia: si es la que se esperaba, queda unida a su diseño. */
    @Synchronized fun claim(ctx: Context, kind: String, copy: Int) {
        if (copy < 0 || !sp(ctx).contains("expect")) return
        val (id, before) = expected(ctx) ?: return
        if (copy in before || linkOf(ctx, copy) != null || get(ctx, id)?.kind != kind) return
        sp(ctx).edit().putInt("link@$copy", id).remove("expect").commit()
    }
    fun link(ctx: Context, copy: Int, id: Int) { if (copy >= 0 && isDesign(id)) sp(ctx).edit().putInt("link@$copy", id).commit() }
    fun forgetCopy(ctx: Context, copy: Int) { sp(ctx).edit().remove("link@$copy").apply() }
    fun restored(ctx: Context, old: IntArray, new: IntArray) {
        val e = sp(ctx).edit(); val links = old.map { linkOf(ctx, it) }
        old.forEach { e.remove("link@$it") }
        links.forEachIndexed { i, d -> if (d != null && i < new.size) e.putInt("link@${new[i]}", d) }
        e.commit()
    }

    // ---- Copia completa

    fun export(ctx: Context): JSONArray? = all(ctx).takeIf { it.isNotEmpty() }?.let { l -> JSONArray(l.map { d ->
        JSONObject().put("name", d.name).put("kind", d.kind).put("doc", if (d.kind == "custom") Layers.toJson(Layers.load(ctx, d.id)) else "")
            .put("set", AppSets.own(ctx, d.kind, d.id)?.let { AppSets.toJson(it) } ?: "") }) }
    /** Suma los de una copia; los que ya están iguales no se repiten. */
    fun import(ctx: Context, a: JSONArray) {
        val have = export(ctx)?.let { h -> (0 until h.length()).map { h.getJSONObject(it).toString() }.toSet() }.orEmpty()
        for (i in a.length() - 1 downTo 0) {
            val o = a.optJSONObject(i) ?: continue
            if (o.toString() in have || o.optString("kind") !in KINDS || o.optString("name").isBlank()) continue
            create(ctx, o.getString("kind"), o.getString("name"), Layers.fromJson(o.optString("doc")), AppSets.fromJson(o.optString("set")), draft = false)
        }
    }
}
