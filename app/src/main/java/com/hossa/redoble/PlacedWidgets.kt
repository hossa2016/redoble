package com.hossa.redoble

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

/**
 * Los widgets puestos viajan en la copia completa: cuáles eran, su tamaño, su diseño, sus apps y su aspecto. Android no deja
 * que una app los ponga sola, así que al restaurar quedan en una lista («Vuelve a poner tus widgets») y se agregan uno por uno, ya armados.
 */
object PlacedWidgets {
    private const val MAX = 40
    class Item(val n: Int, val json: JSONObject) {
        val kind: String get() = json.optString("kind")
        val design: String get() = json.optString("design")
        val doc: List<Layer>? get() = Layers.fromJson(json.optString("doc"))?.takeIf { it.isNotEmpty() }
        val set: AppSets.Set? get() = AppSets.fromJson(json.optString("set"))
        val cols: Int get() = json.optInt("cols", 4).coerceIn(1, 8)
        val rows: Int get() = json.optInt("rows", 2).coerceIn(1, 8)
        val name: String get() = design.ifBlank { json.optString("item") }.ifBlank { json.optJSONObject("grupo")?.optString("name").orEmpty() }
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("por_poner", Context.MODE_PRIVATE)

    // ---- En la copia

    /** Lo de una copia puesta. El tamaño va en casillas aproximadas (4 a lo ancho), que es como lo muestra el inicio. */
    private fun describe(ctx: Context, k: WidgetCatalog.Kind, id: Int): JSONObject {
        val (w, h) = Widgets.sizeDp(ctx, AppWidgetManager.getInstance(ctx), id); val c = ctx.resources.configuration
        val o = JSONObject().put("kind", k.id)
            .put("cols", (w * 4f / c.screenWidthDp.coerceAtLeast(1)).roundToInt().coerceIn(1, 4))
            .put("rows", (h * 6f / (c.screenHeightDp * 0.78f).coerceAtLeast(1f)).roundToInt().coerceIn(1, 6))
        if (k.id in MyWidgets.KINDS) {
            val d = MyWidgets.linkOf(ctx, id)
            d?.let { MyWidgets.get(ctx, it) }?.let { o.put("design", it.name) }
            if (k.id == "custom") (if (Layers.custom(ctx, id)) id else d)?.let { o.put("doc", Layers.toJson(Layers.load(ctx, it))) }
            if (d != null || AppSets.hasOwn(ctx, k.id, id)) AppSets.own(ctx, k.id, id)?.let { o.put("set", AppSets.toJson(it)) }
        }
        if (k.id == "habit") Habits.all(ctx).firstOrNull { it.id == Picks.of(ctx, "habit", id) }?.let { o.put("item", it.name) }
        if (k.id == "count") Counts.all(ctx).firstOrNull { it.id == Picks.of(ctx, "count", id) }?.let { o.put("item", it.name) }
        if (k.id == "photo") Frames.all(ctx).firstOrNull { it.id == Picks.of(ctx, "photo", id) }?.let { o.put("item", it.photo) }
        if (k.id == "notes") Memos.all(ctx).firstOrNull { it.id == Picks.of(ctx, "notes", id) }?.let { o.put("item", it.title) }
        if (k.id == "folders") Folders.all(ctx).let { l -> val names = Folders.slots(ctx, id).map { n -> l.firstOrNull { it.id == n }?.name.orEmpty() }; if (names.any { it.isNotBlank() }) o.put("item", names.first { it.isNotBlank() }).put("items", JSONArray(names)) }
        if (k.id in WidgetLook.KINDS) WidgetLook.ownOf(ctx, k.id, id).forEach { (p, v) -> o.put(p, v) }
        if (k.id == "apps" && Prefs.awExists(ctx, id)) o.put("grupo", JSONObject().put("group", Prefs.awGroup(ctx, id)).put("names", Prefs.awNames(ctx, id))
            .put("auto", Prefs.awAuto(ctx, id)).put("cols", Prefs.awCols(ctx, id)).put("rows", Prefs.awRows(ctx, id)).put("name", Prefs.awName(ctx, id) ?: ""))
        return o
    }
    /** Dos iguales aunque tengan otro tamaño. */
    private fun same(o: JSONObject) = JSONObject(o.toString()).apply { remove("cols"); remove("rows") }.toString()

    private fun placedNow(ctx: Context): List<JSONObject> = WidgetCatalog.ALL.flatMap { k -> Kit.ids(ctx, k.cls).map { describe(ctx, k, it) } }

    /** Los puestos más los que todavía faltan por poner de una copia anterior. */
    fun export(ctx: Context): JSONArray = JSONArray((placedNow(ctx) + pending(ctx).map { it.json }).take(MAX))

    /** Deja por poner los de la copia que no estén ya, iguales, en la pantalla. */
    fun import(ctx: Context, a: JSONArray) {
        val here = placedNow(ctx).map { same(it) }.toMutableList()
        val l = (0 until minOf(a.length(), MAX)).mapNotNull { a.optJSONObject(it) }.filter { WidgetCatalog.byId(it.optString("kind")) != null }.filterNot { here.remove(same(it)) }
        sp(ctx).edit().putString("list", JSONArray(l).toString()).putString("done", "").putInt("total", l.size).remove("expect").commit()
    }

    /** Las fotos usadas en «Mi widget» y en los diseños (hasta 8 MB). */
    fun images(ctx: Context): JSONObject {
        val o = JSONObject(); var left = 8_000_000L
        (Layers.images(ctx) + Counts.photos(ctx) + Frames.photos(ctx) + pending(ctx).flatMap { imagesOf(it) }).toSet().forEach { n ->
            val f = File(File(ctx.filesDir, "layers"), n)
            if (IMG.matches(n) && f.isFile && f.length() in 1..left) { left -= f.length(); o.put(n, Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)) }
        }
        return o
    }
    fun importImages(ctx: Context, o: JSONObject) {
        val dir = File(ctx.filesDir, "layers").apply { mkdirs() }
        for (n in o.keys()) try {
            val f = File(dir, n); if (!IMG.matches(n) || f.exists()) continue
            val b = Base64.decode(o.getString(n), Base64.NO_WRAP); if (b.size in 1..3_000_000) f.writeBytes(b)
        } catch (e: Exception) { ErrorLog.quiet(e, "PlacedWidgets.images") }
    }
    private val IMG = Regex("[A-Za-z0-9_]{1,40}\\.jpg")
    private fun imagesOf(i: Item) = i.doc.orEmpty().map { it.photo }.filter { it.isNotBlank() }

    // ---- Por poner

    fun total(ctx: Context) = sp(ctx).getInt("total", 0)
    private fun done(ctx: Context) = sp(ctx).getString("done", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toSet()
    fun pending(ctx: Context): List<Item> = try {
        val a = JSONArray(sp(ctx).getString("list", "[]")); val d = done(ctx)
        (0 until a.length()).filter { it !in d }.mapNotNull { n -> a.optJSONObject(n)?.let { Item(n, it) } }
    } catch (e: Exception) { ErrorLog.quiet(e, "PlacedWidgets"); emptyList() }
    fun clear(ctx: Context) {
        val imgs = pending(ctx).flatMap { imagesOf(it) }
        sp(ctx).edit().clear().commit()
        imgs.forEach { if (!Layers.inUse(ctx, it)) LayerImages.delete(ctx, it) }
    }

    /** Se va a poner el [n]: la próxima copia nueva de su tipo será esa (hasta 10 minutos). */
    fun expect(ctx: Context, n: Int, before: IntArray) = sp(ctx).edit().putString("expect",
        JSONObject().put("n", n).put("at", Now.ms()).put("before", JSONArray(before.toList())).toString()).commit()
    fun expecting(ctx: Context) = try { Now.ms() - JSONObject(sp(ctx).getString("expect", null) ?: "{}").optLong("at") in 0..600_000L } catch (e: Exception) { false }
    fun clearExpected(ctx: Context) { sp(ctx).edit().remove("expect").commit() }

    /** Llegó un widget nuevo al inicio: si es el que se esperaba, se arma como estaba y sale de la lista. */
    @Synchronized fun claim(ctx: Context, cls: Class<*>, ids: IntArray): Boolean {
        val e = sp(ctx).getString("expect", null)?.let { try { JSONObject(it) } catch (x: Exception) { null } } ?: return false
        if (Now.ms() - e.optLong("at") !in 0..600_000L) { clearExpected(ctx); return false }
        val i = pending(ctx).firstOrNull { it.n == e.optInt("n", -1) } ?: return false
        if (WidgetCatalog.byId(i.kind)?.cls != cls) return false
        val before = e.optJSONArray("before") ?: JSONArray(); val old = (0 until before.length()).map { before.optInt(it) }
        val id = ids.firstOrNull { it >= 0 && it !in old } ?: return false
        val o = i.json
        val d = if (i.design.isBlank()) null else MyWidgets.all(ctx).firstOrNull { it.kind == i.kind && it.name == i.design }
        if (d != null) MyWidgets.link(ctx, id, d.id)
        else { i.doc?.let { if (i.kind == "custom") Layers.save(ctx, it, id) }; i.set?.let { if (i.kind in MyWidgets.KINDS) AppSets.save(ctx, i.kind, it, id) } }
        if (i.kind in WidgetLook.KINDS) WidgetLook.setOwn(ctx, i.kind, id, o.optInt("a_", -1), o.optInt("r_", -1))
        val item = o.optString("item")
        if (i.kind == "habit") Habits.all(ctx).firstOrNull { it.name == item }?.let { Picks.set(ctx, "habit", id, it.id) }
        if (i.kind == "count") Counts.all(ctx).firstOrNull { it.name == item }?.let { Picks.set(ctx, "count", id, it.id) }
        if (i.kind == "photo") Frames.all(ctx).firstOrNull { it.photo == item }?.let { Picks.set(ctx, "photo", id, it.id) }
        if (i.kind == "notes") Memos.all(ctx).firstOrNull { it.title == item }?.let { Picks.set(ctx, "notes", id, it.id) }
        if (i.kind == "folders") Folders.all(ctx).let { l -> val a = o.optJSONArray("items"); if (a == null) l.firstOrNull { it.name == item }?.let { Picks.set(ctx, "folders", id, it.id) } else Folders.setSlots(ctx, id, (0 until minOf(a.length(), 16)).map { n -> l.firstOrNull { it.name == a.optString(n) }?.id ?: 0 }) }
        if (i.kind == "apps") o.optJSONObject("grupo")?.let { g ->
            Prefs.setAw(ctx, id, g.optInt("group"), g.optString("names", "auto"), g.optBoolean("auto", true), g.optInt("cols", 4), g.optInt("rows", 2)); Prefs.setAwName(ctx, id, g.optString("name")) }
        sp(ctx).edit().putString("done", (done(ctx) + i.n).joinToString(",")).remove("expect").commit()
        return true
    }
}

/** En Inicio, mientras falten: «Vuelve a poner tus widgets». */
internal fun MainActivity.putBackCard(): View? {
    val n = PlacedWidgets.pending(this).size; if (n == 0) return null
    return ui.plateCard().apply {
        tag = "volver"
        addView(ui.text("Vuelve a poner tus widgets", ui.condSemi, 19f, Ui.HEAD).apply { isAccessibilityHeading = true })
        addView(ui.text(I18n.tr(this@putBackCard, "Faltan {} de los que tenías. Se agregan ya armados.").replace("{}", n.toString()), ui.cond, 15f, Ui.DIM).apply { setPadding(0, ui.dp(4), 0, ui.dp(10)) })
        addView(ui.primary("Ver cuáles").apply { setOnClickListener { openPutBack() } })
    }
}

internal fun MainActivity.openPutBack() { pushNav(); screen = "volver"; build(); scroll?.post { scroll?.scrollTo(0, 0) } }

/** La lista de los que tenías, cada uno con su dibujo y su botón. */
internal fun MainActivity.putBackView(col: LinearLayout) {
    val a = this; val list = PlacedWidgets.pending(this); val total = PlacedWidgets.total(this)
    col.addView(backHeader("Vuelve a poner tus widgets", backLabel()))
    fun note(t: String) = col.addView(ui.bodyText(t, Ui.MUTED, 16f), LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(10)) })
    if (list.isEmpty()) {
        note("Ya están todos. Acomódalos en tu pantalla de inicio como te gusten.")
        col.addView(ui.primary("Listo").apply { setOnClickListener { goBack() } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(10)) })
        return
    }
    note("Android no deja que la app los ponga sola. Toca «Agregar» en cada uno: llega con su diseño y sus apps, y tú lo acomodas y lo estiras.")
    if (total > list.size) col.addView(ui.text(I18n.tr(this, "Puestos: {}").replace("{}", "${total - list.size} / $total"), ui.condSemi, 16f, Ui.HEAD),
        LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(20), 0, ui.dp(20), ui.dp(10)) })
    list.forEach { i ->
        val k = WidgetCatalog.byId(i.kind) ?: return@forEach
        val name = i.name.ifBlank { I18n.tr(a, k.name) }
        col.addView(ui.plateCard().apply {
            addView(if (i.kind in MyWidgets.KINDS) designPicture(i) else widgetPreview(k, 110))
            addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(LinearLayout(a).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(ui.text(name, ui.condSemi, 18f, Ui.HEAD).apply { maxLines = 1; ui.fitText(this, 18, 13) })
                    addView(ui.text((if (i.name.isNotBlank()) I18n.tr(a, k.name) + " · " else "") + I18n.tr(a, "{} aprox.").replace("{}", "${i.cols}×${i.rows}"), ui.cond, 15f, Ui.DIM))
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = ui.dp(10) })
                addView(ui.primary("Agregar").apply {
                    contentDescription = I18n.tr(a, "Agregar") + " " + name
                    setOnClickListener { tick(); MyWidgets.clearExpected(a); PlacedWidgets.expect(a, i.n, Kit.ids(a, k.cls)); addWidget(k.cls) }
                }, LinearLayout.LayoutParams(-2, -2))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
        })
    }
    col.addView(ui.textButton("Quitar esta lista").apply { setOnClickListener {
        ui.sheet("¿Quitar esta lista?", "Los widgets que ya pusiste se quedan. Para volver a verla, restaura tu copia otra vez.",
            actions = listOf("Quitar" to { PlacedWidgets.clear(a); goBack() }))
    } }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(10)) })
}
