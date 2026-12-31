package com.hossa.redoble

import android.app.PendingIntent
import android.content.Context
import android.graphics.RectF
import android.view.View
import android.widget.LinearLayout
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Hoy, en días contados desde 1970 (con el calendario del teléfono). */
internal fun todayNum(): Long = Instant.ofEpochMilli(Now.ms()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

/** Un hábito y los días en que se cumplió. */
data class Habit(val id: Int, val name: String, val color: String, val days: Set<Long>) {
    /** Días seguidos hasta hoy (si hoy falta, hasta ayer: la racha no se pierde hasta que acabe el día). */
    fun streak(today: Long): Int { var d = if (today in days) today else today - 1; var n = 0; while (d in days) { n++; d-- }; return n }
    fun best(): Int { var top = 0; var run = 0; var last = Long.MIN_VALUE; for (d in days.sorted()) { run = if (d == last + 1) run + 1 else 1; last = d; top = maxOf(top, run) }; return top }
}

/** «Hábitos»: se guardan solo en el teléfono (y en la copia completa). */
object Habits {
    const val MAX = 12
    const val NAME_MAX = 28
    const val ACTION = "com.hossa.glassbloom.HABIT_MARK"
    private const val KEEP = 800L   // días que se conservan
    /** Los colores que se leen bien en el mapa. */
    val COLORS = listOf("verde", "turquesa", "azul", "lila", "rosa", "rojo", "ambar")
    private fun sp(ctx: Context) = ctx.getSharedPreferences("habitos", Context.MODE_PRIVATE)

    private fun json(h: Habit) = JSONObject().put("id", h.id).put("name", h.name).put("color", h.color).put("days", JSONArray(h.days.sorted()))
    private fun parse(o: JSONObject): Habit? {
        val name = o.optString("name").trim().take(NAME_MAX); if (name.isBlank()) return null
        val a = o.optJSONArray("days") ?: JSONArray(); val t = todayNum()
        return Habit(o.optInt("id"), name, o.optString("color").takeIf { it in COLORS } ?: "verde", (0 until a.length()).map { a.optLong(it, -1) }.filter { it in t - KEEP..t }.toSet())
    }
    fun all(ctx: Context): List<Habit> = try { val a = JSONArray(sp(ctx).getString("list", "[]")); (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) } }
        catch (e: Exception) { ErrorLog.quiet(e, "Habits"); emptyList() }
    @Synchronized private fun write(ctx: Context, l: List<Habit>) { sp(ctx).edit().putString("list", JSONArray(l.map { json(it) }).toString()).commit() }

    @Synchronized fun create(ctx: Context, name: String, color: String? = null, days: Set<Long> = emptySet()): Habit? {
        val l = all(ctx); if (l.size >= MAX || name.isBlank()) return null
        val h = Habit((l.maxOfOrNull { it.id } ?: 0) + 1, name.trim().take(NAME_MAX), color ?: COLORS[l.size % COLORS.size], days); write(ctx, l + h); return h
    }
    @Synchronized fun change(ctx: Context, id: Int, f: (Habit) -> Habit) = write(ctx, all(ctx).map { if (it.id == id) f(it) else it })
    @Synchronized fun delete(ctx: Context, id: Int) = write(ctx, all(ctx).filter { it.id != id })
    /** Marca ese día, o lo desmarca si ya estaba (un toque por error se corrige con otro). */
    fun toggle(ctx: Context, id: Int, day: Long = todayNum()) = change(ctx, id) { it.copy(days = if (day in it.days) it.days - day else it.days + day) }

    fun export(ctx: Context) = JSONArray(all(ctx).map { json(it) })
    /** Suma los de una copia: si ya hay uno con ese nombre, se juntan los días. */
    fun import(ctx: Context, a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) }.forEach { h ->
        val mine = all(ctx).firstOrNull { it.name == h.name }
        if (mine != null) change(ctx, mine.id) { it.copy(days = it.days + h.days) } else create(ctx, h.name, h.color, h.days)
    }

    /** El de muestra, para las vistas previas cuando todavía no hay ninguno. */
    fun sample(ctx: Context): Habit { val t = todayNum(); return Habit(0, I18n.tr(ctx, "Leer"), "verde", (0L..190L).filter { it < 12 || (it * 7 + it / 5) % 10 < 6 }.map { t - it }.toSet()) }
}

/** Una fecha que se espera (o que ya pasó). */
data class Count(val id: Int, val name: String, val day: Long, val yearly: Boolean, val color: String, val photo: String) {
    /** El día que cuenta: el escrito o, si se repite cada año, el próximo. */
    fun next(today: Long): Long {
        if (!yearly) return day
        val d = LocalDate.ofEpochDay(day); val t = LocalDate.ofEpochDay(today); val y = d.withYear(t.year).toEpochDay()
        return if (y >= today) y else d.withYear(t.year + 1).toEpochDay()
    }
    fun left(today: Long): Long = next(today) - today
}

/** «Cuenta regresiva»: cumpleaños, viajes, conciertos… */
object Counts {
    const val MAX = 20
    const val NAME_MAX = 40
    private fun sp(ctx: Context) = ctx.getSharedPreferences("cuentas", Context.MODE_PRIVATE)
    private val IMG = Regex("img_[a-z0-9]{1,14}\\.jpg")
    private val DAYS = -40_000L..80_000L

    private fun json(c: Count) = JSONObject().put("id", c.id).put("name", c.name).put("day", c.day).put("yearly", c.yearly).put("color", c.color).put("photo", c.photo)
    private fun parse(o: JSONObject): Count? {
        val name = o.optString("name").trim().take(NAME_MAX); val day = o.optLong("day", Long.MIN_VALUE); if (name.isBlank() || day !in DAYS) return null
        return Count(o.optInt("id"), name, day, o.optBoolean("yearly"), o.optString("color").takeIf { it in Habits.COLORS } ?: "lila", o.optString("photo").takeIf { IMG.matches(it) }.orEmpty())
    }
    fun all(ctx: Context): List<Count> = try { val a = JSONArray(sp(ctx).getString("list", "[]")); (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) } }
        catch (e: Exception) { ErrorLog.quiet(e, "Counts"); emptyList() }
    /** La más próxima primero; las que ya pasaron, al final. */
    fun sorted(ctx: Context): List<Count> { val t = todayNum(); return all(ctx).sortedBy { it.left(t).let { n -> if (n >= 0) n else 1_000_000 - n } } }
    @Synchronized private fun write(ctx: Context, l: List<Count>) { sp(ctx).edit().putString("list", JSONArray(l.map { json(it) }).toString()).commit() }

    @Synchronized fun create(ctx: Context, name: String, day: Long, yearly: Boolean, color: String? = null, photo: String = ""): Count? {
        val l = all(ctx); if (l.size >= MAX || name.isBlank() || day !in DAYS) return null
        val c = Count((l.maxOfOrNull { it.id } ?: 0) + 1, name.trim().take(NAME_MAX), day, yearly, color ?: listOf("lila", "azul", "rosa", "turquesa", "ambar")[l.size % 5], photo); write(ctx, l + c); return c
    }
    @Synchronized fun change(ctx: Context, id: Int, f: (Count) -> Count) {
        val old = all(ctx).firstOrNull { it.id == id }?.photo.orEmpty(); write(ctx, all(ctx).map { if (it.id == id) f(it) else it }); drop(ctx, old)
    }
    @Synchronized fun delete(ctx: Context, id: Int) { val old = all(ctx).firstOrNull { it.id == id }?.photo.orEmpty(); write(ctx, all(ctx).filter { it.id != id }); drop(ctx, old) }
    fun photos(ctx: Context) = all(ctx).map { it.photo }.filter { it.isNotBlank() }
    private fun drop(ctx: Context, photo: String) { if (photo.isNotBlank() && photo !in photos(ctx) && !Layers.inUse(ctx, photo)) LayerImages.delete(ctx, photo) }

    fun export(ctx: Context) = JSONArray(all(ctx).map { json(it) })
    fun import(ctx: Context, a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) }.forEach { c ->
        if (all(ctx).none { it.name == c.name && it.day == c.day }) create(ctx, c.name, c.day, c.yearly, c.color, c.photo) }

    fun sample(ctx: Context) = Count(0, I18n.tr(ctx, "Mi viaje"), todayNum() + 24, false, "lila", "")
    /** «24» y «días», «¡Hoy!» o «hace 3 días», ya traducido: número y palabra. */
    fun words(ctx: Context, c: Count, today: Long): Pair<String, String> = c.left(today).let { n -> when {
        n == 0L -> I18n.tr(ctx, "¡Hoy!") to ""
        n == 1L -> "1" to I18n.tr(ctx, "día"); n > 0 -> "$n" to I18n.tr(ctx, "días")
        n == -1L -> "1" to I18n.tr(ctx, "día atrás"); else -> "${-n}" to I18n.tr(ctx, "días atrás") } }
    fun date(ctx: Context, c: Count, today: Long): String = LocalDate.ofEpochDay(c.next(today)).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM yyyy", I18n.locale(ctx))).replace(".", "")
}

/** Qué hábito o qué fecha muestra cada widget puesto. */
object Picks {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("elegidos", Context.MODE_PRIVATE)
    fun of(ctx: Context, kind: String, copy: Int): Int = sp(ctx).getInt("$kind@$copy", 0)
    fun set(ctx: Context, kind: String, copy: Int, item: Int) { sp(ctx).edit().putInt("$kind@$copy", item).commit() }
    /** El próximo widget de ese tipo que se ponga mostrará [item] (hasta 10 minutos). */
    fun expect(ctx: Context, kind: String, item: Int) { sp(ctx).edit().putInt("next@$kind", item).putLong("at@$kind", Now.ms()).commit() }

    /** Lo pedido para el próximo widget de ese tipo (0 = nada). */
    fun expected(ctx: Context, kind: String): Int = sp(ctx).let { p -> if (Now.ms() - p.getLong("at@$kind", 0) in 0..600_000L) p.getInt("next@$kind", 0) else 0 }
    fun clearExpected(ctx: Context, kind: String) { sp(ctx).edit().remove("next@$kind").commit() }

    /** Lo que muestra la copia [copy]. Una recién puesta toma lo pedido o, si no, lo primero que ninguna otra muestre. */
    @Synchronized fun resolve(ctx: Context, kind: String, copy: Int, items: List<Int>, placed: IntArray): Int? {
        if (items.isEmpty()) return null
        if (copy < 0) return items.first()
        of(ctx, kind, copy).takeIf { it in items }?.let { return it }
        val p = sp(ctx); val asked = p.getInt("next@$kind", 0).takeIf { it in items && Now.ms() - p.getLong("at@$kind", 0) in 0..600_000L }
        val used = placed.filter { it != copy }.map { of(ctx, kind, it) }.toSet()
        val pick = asked ?: items.firstOrNull { it !in used } ?: items.first()
        p.edit().remove("next@$kind").putInt("$kind@$copy", pick).commit(); return pick
    }
    fun forget(ctx: Context, kind: String, copy: Int) { sp(ctx).edit().remove("$kind@$copy").apply() }
    fun restored(ctx: Context, kind: String, old: IntArray, new: IntArray) {
        val v = old.map { of(ctx, kind, it) }; val e = sp(ctx).edit(); old.forEach { e.remove("$kind@$it") }
        v.forEachIndexed { i, n -> if (n != 0 && i < new.size) e.putInt("$kind@${new[i]}", n) }; e.commit()
    }
}

/** Zonas que se tocan sobre un dibujo, cada una en su sitio exacto (nunca más chicas que un dedo). */
internal fun RemoteViews.tapAt(ctx: Context, sz: Kit.Size, r: RectF, go: PendingIntent, desc: String, minDp: Float = 44f) {
    val min = minDp * sz.w / sz.wDp; val dx = ((min - r.width()) / 2).coerceAtLeast(0f); val dy = ((min - r.height()) / 2).coerceAtLeast(0f)
    val b = RectF(r).apply { inset(-dx, -dy) }
    addView(R.id.app_layer, RemoteViews(ctx.packageName, R.layout.custom_app).apply {
        CustomWidget.boxIn(ctx, this, R.id.app_box, sz, b); setContentDescription(R.id.app_icon, desc); setOnClickPendingIntent(R.id.app_icon, go) })
}

// ------------------------------------------------------------------ en la app

internal fun MainActivity.after(cls: Class<out CanvasWidget>, kind: String) { previewCache.remove(kind); val app = applicationContext; io.execute { Kit.update(app, cls) }; build() }

internal fun MainActivity.askName(title: String, value: String, max: Int, done: (String) -> Unit) = ui.askName(title, value, max, done)
internal fun Ui.askName(title: String, value: String, max: Int, done: (String) -> Unit) {
    val ui = this; val f = ui.edit().apply { setText(value); setSelection(text?.length ?: 0); textSize = 18f; isSingleLine = true; hint = I18n.tr(ui.ctx, "Nombre"); filters = arrayOf(android.text.InputFilter.LengthFilter(max)) }
    ui.sheet(title, content = ui.boxed(f, counter = max), actions = listOf("Listo" to { f.text.toString().trim().takeIf { it.isNotBlank() }?.let(done) }))
}
internal fun MainActivity.askColor(done: (String) -> Unit) = ui.sheet("Color", items = Habits.COLORS.map { Layers.COLORS.getValue(it) }, onItem = { done(Habits.COLORS[it]) })

/** Qué muestra cada widget puesto de este tipo. */
internal fun MainActivity.copiesRows(card: LinearLayout, kind: String, cls: Class<out CanvasWidget>, items: List<Pair<Int, String>>) {
    val ids = Kit.ids(this, cls); if (ids.isEmpty() || items.size < 2) return
    card.addView(ui.label("EN TU PANTALLA"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(14); bottomMargin = ui.dp(2) })
    ids.forEachIndexed { i, id ->
        val now = Picks.resolve(this, kind, id, items.map { it.first }, ids)
        card.addView(ui.actionRow(if (ids.size == 1) I18n.tr(this, "Muestra") else I18n.tr(this, "Widget {}").replace("{}", "${i + 1}"), R.drawable.ic_grid, items.firstOrNull { it.first == now }?.second).apply {
            setOnClickListener { ui.sheet("¿Qué muestra?", items = items.map { it.second }, onItem = { n -> Picks.set(this@copiesRows, kind, id, items[n].first); after(cls, kind) }) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    }
}

internal fun MainActivity.habitPlate(): View {
    val a = this; val card = ui.plateCard(); val list = Habits.all(this); val today = todayNum(); val cls = HabitWidget::class.java
    card.addView(ui.sectionTitle("Tus hábitos"))
    card.addView(ui.note(if (list.isEmpty()) "Crea uno y márcalo cada día, aquí o en el widget. Se guarda solo en tu teléfono." else "Toca un día para marcarlo o quitarlo. Se guarda solo en tu teléfono."))
    val f = java.time.format.DateTimeFormatter.ofPattern("EEEE d", I18n.locale(this))
    list.forEach { h ->
        val col = Layers.color(h.color, 0)
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL
                addView(ui.text(h.name, ui.condSemi, 18f, Ui.HEAD))
                addView(ui.text(I18n.tr(a, "Racha: {}").replace("{}", h.streak(today).toString()) + "  ·  " + I18n.tr(a, "Mejor: {}").replace("{}", h.best().toString()), ui.cond, 15f, Ui.DIM)) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ui.textButton("Opciones").apply { contentDescription = I18n.tr(a, "Opciones de {}").replace("{}", h.name); setOnClickListener {
                ui.sheet(h.name, items = listOf("Agregar a mi pantalla", "Cambiar nombre", "Cambiar color", "Borrar"), onItem = { n -> when (n) {
                    0 -> { Picks.expect(a, "habit", h.id); addWidget(cls) }
                    1 -> askName("Cambiar nombre", h.name, Habits.NAME_MAX) { t -> Habits.change(a, h.id) { it.copy(name = t) }; after(cls, "habit") }
                    2 -> askColor { c -> Habits.change(a, h.id) { it.copy(color = c) }; after(cls, "habit") }
                    else -> ui.sheet(I18n.tr(a, "¿Borrar «{}»?").replace("{}", h.name), "Se borran también los días que marcaste.", actions = listOf("Borrar" to { Habits.delete(a, h.id); after(cls, "habit") }))
                } })
            } }, LinearLayout.LayoutParams(-2, -2))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            for (d in today - 6..today) { val on = d in h.days; val date = LocalDate.ofEpochDay(d)
                addView(ui.text(date.format(java.time.format.DateTimeFormatter.ofPattern("EEEEE", I18n.locale(a))).uppercase(), ui.condSemi, 16f, if (on) 0xFF10141C.toInt() else Ui.HEAD).apply {
                    gravity = android.view.Gravity.CENTER; isClickable = true; isSelected = on
                    background = ui.rect(if (on) col else Ui.veil(0x14), 12f, if (d == today) ui.accentText else Ui.veil(0x22), if (d == today) 2f else 1f)
                    contentDescription = date.format(f) + ", " + I18n.tr(a, if (on) "Hecho" else "Sin marcar")
                    setOnClickListener { tick(); Habits.toggle(a, h.id, d); after(cls, "habit") }
                }, LinearLayout.LayoutParams(0, ui.dp(48), 1f).apply { if (d > today - 6) marginStart = ui.dp(6) }) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
    }
    fun add(name: String) { if (Habits.create(a, name) == null) toast("Ya tienes 12 hábitos. Borra alguno para crear otro.") else after(cls, "habit") }
    card.addView((if (list.isEmpty()) ui.primary("Crear un hábito") else ui.secondary("Crear otro hábito")).apply { setOnClickListener {
        val ideas = listOf("Leer", "Tomar agua", "Hacer ejercicio", "Meditar", "Practicar un instrumento", "Dormir temprano", "Estudiar").filter { n -> list.none { it.name == I18n.tr(a, n) } }
        ui.sheet("¿Qué hábito quieres seguir?", items = listOf("Escribir el mío") + ideas, onItem = { n -> if (n == 0) askName("Tu hábito", "", Habits.NAME_MAX) { add(it) } else add(I18n.tr(a, ideas[n - 1])) })
    } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    copiesRows(card, "habit", cls, list.map { it.id to it.name })
    return card
}

internal fun MainActivity.countPlate(): View {
    val a = this; val card = ui.plateCard(); val list = Counts.sorted(this); val today = todayNum(); val cls = CountWidget::class.java
    card.addView(ui.sectionTitle("Tus fechas"))
    card.addView(ui.note(if (list.isEmpty()) "Un cumpleaños, un viaje, un concierto… Puedes ponerle una foto tuya de fondo." else "Toca una fecha para cambiarla o ponerle una foto."))
    fun date(day: Long, done: (Long) -> Unit) { val d = LocalDate.ofEpochDay(day); val c = Now.cal().apply { set(d.year, d.monthValue - 1, d.dayOfMonth) }; pickDate(c) { y, m, dd -> done(LocalDate.of(y, m + 1, dd).toEpochDay()) } }
    list.forEach { c ->
        val (n, w) = Counts.words(this, c, today)
        card.addView(ui.actionRow(c.name, R.drawable.ic_calendar, "$n $w".trim() + "  ·  " + Counts.date(this, c, today)).apply { setOnClickListener {
            val items = ArrayList<Pair<String, () -> Unit>>()
            items += "Agregar a mi pantalla" to { Picks.expect(a, "count", c.id); addWidget(cls); Unit }
            items += "Cambiar nombre" to { askName("Cambiar nombre", c.name, Counts.NAME_MAX) { t -> Counts.change(a, c.id) { it.copy(name = t) }; after(cls, "count") } }
            items += "Cambiar fecha" to { date(c.next(today)) { d -> Counts.change(a, c.id) { it.copy(day = d) }; after(cls, "count") } }
            items += (if (c.yearly) "Dejar de repetir cada año" else "Repetir cada año") to { Counts.change(a, c.id) { it.copy(yearly = !it.yearly, day = if (it.yearly) it.next(today) else it.day) }; after(cls, "count") }
            items += (if (c.photo.isBlank()) "Poner una foto" else "Cambiar la foto") to { pickLayerImage { p -> Counts.change(a, c.id) { it.copy(photo = p) }; after(cls, "count") } }
            if (c.photo.isNotBlank()) items += "Quitar la foto" to { Counts.change(a, c.id) { it.copy(photo = "") }; after(cls, "count") }
            else items += "Cambiar color" to { askColor { k -> Counts.change(a, c.id) { it.copy(color = k) }; after(cls, "count") }; Unit }
            items += "Borrar" to { Counts.delete(a, c.id); after(cls, "count") }
            ui.sheet(c.name, items = items.map { it.first }, onItem = { items[it].second() })
        } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    }
    fun add(name: String, yearly: Boolean, day: Long? = null) {
        fun make(d: Long) { if (Counts.create(a, name, d, yearly) == null) toast("Ya tienes 20 fechas. Borra alguna para crear otra.") else after(cls, "count") }
        if (day != null) make(day) else date(today + 1) { make(it) }
    }
    card.addView((if (list.isEmpty()) ui.primary("Crear una cuenta regresiva") else ui.secondary("Crear otra")).apply { setOnClickListener {
        ui.sheet("¿Qué esperas?", items = listOf("Mi cumpleaños", "Mi viaje", "Un concierto", "Navidad", "Escribir otra cosa"), onItem = { n -> when (n) {
            0 -> add(I18n.tr(a, "Mi cumpleaños"), true); 1 -> add(I18n.tr(a, "Mi viaje"), false); 2 -> add(I18n.tr(a, "Un concierto"), false)
            3 -> add(I18n.tr(a, "Navidad"), true, LocalDate.of(LocalDate.ofEpochDay(today).year, 12, 25).toEpochDay())
            else -> askName("¿Qué esperas?", "", Counts.NAME_MAX) { add(it, false) } } })
    } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    copiesRows(card, "count", cls, list.map { it.id to it.name })
    return card
}
