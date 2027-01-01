package com.hossa.redoble

import android.content.Context
import android.provider.CalendarContract
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.util.TimeZone

// ------------------------------------------------------------------ Calendario del mes

object MonthCal {
    const val ACTION = "com.hossa.glassbloom.MONTH_MOVE"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("elegidos", Context.MODE_PRIVATE)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("redoble", Context.MODE_PRIVATE)

    /** ¿La semana empieza el lunes? Si no se eligió, lo que diga la región del teléfono. */
    fun monday(ctx: Context): Boolean = prefs(ctx).let { if (it.contains("weekMonday")) it.getBoolean("weekMonday", true) else java.time.temporal.WeekFields.of(java.util.Locale.getDefault()).firstDayOfWeek != java.time.DayOfWeek.SUNDAY }
    fun setMonday(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("weekMonday", on).apply()

    /** El mes que muestra una copia: el de hoy, o el que se buscó con las flechas (al día siguiente vuelve solo). */
    fun shown(ctx: Context, copy: Int, today: Long): YearMonth {
        val now = YearMonth.from(LocalDate.ofEpochDay(today)); val v = sp(ctx).getString("mes@$copy", null)?.split("|") ?: return now
        return if (v.size == 2 && v[1].toLongOrNull() == today) now.plusMonths((v[0].toLongOrNull() ?: 0L).coerceIn(-600, 600)) else now
    }
    fun move(ctx: Context, copy: Int, by: Int) {
        val t = todayNum(); val now = YearMonth.from(LocalDate.ofEpochDay(t)); val s = shown(ctx, copy, t)
        val off = (s.year - now.year) * 12L + s.monthValue - now.monthValue + by
        sp(ctx).edit().putString("mes@$copy", "$off|$t").commit()
    }
    fun forget(ctx: Context, copy: Int) = sp(ctx).edit().remove("mes@$copy").apply()

    /** Los días del mes con algo en la agenda (vacío sin permiso). */
    fun busy(ctx: Context, m: YearMonth): Set<Int> {
        if (!Extras.hasCalendar(ctx)) return emptySet()
        return try {
            val zone = java.time.ZoneId.systemDefault(); val a = m.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(); val b = m.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().let { android.content.ContentUris.appendId(it, a); android.content.ContentUris.appendId(it, b); it.build() }
            val out = HashSet<Int>(); val first = m.atDay(1).toEpochDay()
            // START_DAY y END_DAY vienen en días julianos, ya en la hora del teléfono
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.START_DAY, CalendarContract.Instances.END_DAY), null, null, null)?.use { c ->
                while (c.moveToNext()) for (d in maxOf(c.getLong(0) - 2_440_588L, first)..minOf(c.getLong(1) - 2_440_588L, first + m.lengthOfMonth() - 1)) out += (d - first + 1).toInt() }
            out
        } catch (e: Exception) { ErrorLog.quiet(e, "MonthCal"); emptySet() }
    }
}

internal fun MainActivity.monthPlate(): View = ui.plateCard().apply {
    val a = this@monthPlate
    addView(ui.sectionTitle("Calendario"))
    addView(ui.note(if (Extras.hasCalendar(a)) "Un punto marca los días con algo en tu agenda. Tocar el widget abre tu calendario." else "Si das permiso de tu agenda, un punto marca los días con eventos. Solo se lee en el teléfono."))
    addView(switchRow("La semana empieza el lunes", MonthCal.monday(a)) { MonthCal.setMonday(a, it); after(MonthWidget::class.java, "month") }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    addView(ui.sectionTitle("Festivos"), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(16) })
    addView(ui.segmented(listOf(true to "Colombia", false to "Ninguno"), Holidays.on(a)) { Holidays.set(a, it); after(MonthWidget::class.java, "month") }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    addView(ui.note("Los festivos salen en rojo suave. Si el widget es grande, abajo dice cuál sigue."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
}

// ------------------------------------------------------------------ Dos relojes

object World {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("redoble", Context.MODE_PRIVATE)
    /** Las más buscadas; las demás salen al escribirlas. */
    val POPULAR = listOf("America/Bogota", "America/Mexico_City", "America/Lima", "America/Santiago", "America/Argentina/Buenos_Aires", "America/Caracas", "America/Sao_Paulo", "America/New_York", "America/Chicago", "America/Denver",
        "America/Los_Angeles", "America/Toronto", "Europe/Madrid", "Europe/Lisbon", "Europe/London", "Europe/Paris", "Europe/Berlin", "Europe/Rome", "Asia/Dubai", "Asia/Kolkata", "Asia/Shanghai", "Asia/Tokyo", "Australia/Sydney")
    val ALL: Set<String> by lazy { TimeZone.getAvailableIDs().filter { "/" in it && listOf("Etc/", "SystemV/", "US/", "Brazil/", "Canada/", "Chile/", "Mexico/").none { p -> it.startsWith(p) } }.toSet() }

    /** Las dos ciudades: la primera vacía = la hora de este teléfono. */
    fun zone(ctx: Context, second: Boolean): String = prefs(ctx).getString(if (second) "zoneB" else "zoneA", null)?.takeIf { it in ALL || it.isBlank() && !second }
        ?: if (!second) "" else if (TimeZone.getDefault().rawOffset in 0..7_200_000) "America/New_York" else "Europe/Madrid"
    fun set(ctx: Context, second: Boolean, id: String) = prefs(ctx).edit().putString(if (second) "zoneB" else "zoneA", id).apply()
    fun tz(id: String): TimeZone = if (id.isBlank()) TimeZone.getDefault() else TimeZone.getTimeZone(id)

    fun city(ctx: Context, id: String): String {
        val z = tz(id).id
        val n = try { android.icu.text.TimeZoneNames.getInstance(I18n.locale(ctx)).getExemplarLocationName(z) } catch (e: Throwable) { null }
        return n?.takeIf { it.isNotBlank() } ?: z.substringAfterLast('/').replace('_', ' ')
    }
    /** Cuánto se lleva [id] con la hora de [from]: «+6 h», «−5:30 h» o «misma hora». */
    fun diff(ctx: Context, id: String, from: String): String {
        val t = Now.ms(); val m = (tz(id).getOffset(t) - tz(from).getOffset(t)) / 60_000; if (m == 0) return I18n.tr(ctx, "misma hora")
        val x = kotlin.math.abs(m); return (if (m > 0) "+" else "−") + "${x / 60}" + (if (x % 60 != 0) ":%02d".format(x % 60) else "") + " h"
    }
    fun hour(id: String): Int = java.util.Calendar.getInstance(tz(id)).apply { timeInMillis = Now.ms() }.get(java.util.Calendar.HOUR_OF_DAY)

    private fun plain(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('_', ' ').lowercase()
    fun search(ctx: Context, q: String): List<String> { val t = plain(q.trim()); if (t.length < 2) return emptyList()
        return ALL.filter { t in plain(it) || t in plain(city(ctx, it)) }.distinctBy { city(ctx, it) }.sortedBy { !plain(city(ctx, it)).startsWith(t) }.take(40) }
}

internal fun MainActivity.worldPlate(): View = ui.plateCard().apply {
    val a = this@worldPlate
    addView(ui.sectionTitle("Tus dos ciudades"))
    fun choose(second: Boolean) {
        fun put(id: String) { World.set(a, second, id); after(ClocksWidget::class.java, "clocks") }
        fun find() = askName("Buscar una ciudad", "", 30) { q -> val r = World.search(a, q)
            if (r.isEmpty()) toast("No encontré esa ciudad. Prueba con la capital del país.") else ui.sheet("¿Cuál?", items = r.map { "${World.city(a, it)}  ·  ${World.diff(a, it, "")}" }, onItem = { put(r[it]) }) }
        val first = if (second) listOf("Buscar otra ciudad") else listOf("Buscar otra ciudad", "La hora de este teléfono")
        ui.sheet(if (second) "Segunda ciudad" else "Primera ciudad", items = first.map { I18n.tr(a, it) } + World.POPULAR.map { "${World.city(a, it)}  ·  ${World.diff(a, it, "")}" },
            onItem = { n -> if (n == 0) find() else if (n < first.size) put("") else put(World.POPULAR[n - first.size]) })
    }
    for (second in listOf(false, true)) { val z = World.zone(a, second)
        addView(ui.actionRow(if (second) "Segunda ciudad" else "Primera ciudad", R.drawable.ic_edit, World.city(a, z) + if (z.isBlank()) " · " + I18n.tr(a, "este teléfono") else " · " + World.diff(a, z, "")).apply { setOnClickListener { choose(second) } },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) }) }
    addView(ui.note("Abajo sale tu próxima alarma. Android no deja que otra app la prenda o la apague: al tocarla se abren tus alarmas."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
}

// ------------------------------------------------------------------ Notas y tareas

data class Task(val id: Int, val text: String, val done: Boolean)
/** Una nota ([text]) o una lista de tareas ([list]). */
data class Memo(val id: Int, val title: String, val color: String, val list: Boolean, val text: String, val tasks: List<Task>) {
    /** Primero lo que falta; lo hecho, al final. */
    val sorted get() = tasks.filter { !it.done } + tasks.filter { it.done }
}

object Memos {
    const val ACTION = "com.hossa.glassbloom.TASK_TOGGLE"
    const val MAX = 20; const val TASKS = 40; const val TITLE_MAX = 28; const val TASK_MAX = 80; const val TEXT_MAX = 500
    private fun sp(ctx: Context) = ctx.getSharedPreferences("notas", Context.MODE_PRIVATE)

    private fun json(m: Memo) = JSONObject().put("id", m.id).put("title", m.title).put("color", m.color).put("list", m.list).put("text", m.text)
        .put("tasks", JSONArray(m.tasks.map { JSONObject().put("id", it.id).put("t", it.text).put("done", it.done) }))
    private fun parse(o: JSONObject): Memo? {
        val title = o.optString("title").trim().take(TITLE_MAX); if (title.isBlank()) return null
        val a = o.optJSONArray("tasks") ?: JSONArray(); val seen = HashSet<Int>()
        val tasks = (0 until minOf(a.length(), TASKS)).mapNotNull { a.optJSONObject(it) }.mapNotNull { t -> Task(t.optInt("id"), t.optString("t").trim().take(TASK_MAX), t.optBoolean("done")).takeIf { it.text.isNotBlank() && it.id > 0 && seen.add(it.id) } }
        return Memo(o.optInt("id"), title, o.optString("color").takeIf { it in Habits.COLORS } ?: "ambar", o.optBoolean("list", true), o.optString("text").take(TEXT_MAX), tasks)
    }
    fun all(ctx: Context): List<Memo> = try { val a = JSONArray(sp(ctx).getString("list", "[]")); (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) } }
        catch (e: Exception) { ErrorLog.quiet(e, "Memos"); emptyList() }
    @Synchronized private fun write(ctx: Context, l: List<Memo>) { sp(ctx).edit().putString("list", JSONArray(l.map { json(it) }).toString()).commit() }

    @Synchronized fun create(ctx: Context, title: String, list: Boolean, text: String = "", tasks: List<Task> = emptyList(), color: String? = null): Memo? {
        val l = all(ctx); if (l.size >= MAX || title.isBlank()) return null
        val m = Memo((l.maxOfOrNull { it.id } ?: 0) + 1, title.trim().take(TITLE_MAX), color ?: listOf("ambar", "turquesa", "rosa", "azul", "lila")[l.size % 5], list, text.take(TEXT_MAX), tasks.take(TASKS)); write(ctx, l + m); return m
    }
    @Synchronized fun change(ctx: Context, id: Int, f: (Memo) -> Memo) = write(ctx, all(ctx).map { if (it.id == id) f(it) else it })
    @Synchronized fun delete(ctx: Context, id: Int) = write(ctx, all(ctx).filter { it.id != id })
    /** Agrega una tarea por renglón; devuelve cuántas cupieron. */
    fun add(ctx: Context, id: Int, text: String): Int {
        val lines = text.lines().map { it.trim().take(TASK_MAX) }.filter { it.isNotBlank() }; var n = 0
        change(ctx, id) { m -> val room = lines.take((TASKS - m.tasks.size).coerceAtLeast(0)); n = room.size; val next = (m.tasks.maxOfOrNull { it.id } ?: 0) + 1; m.copy(tasks = m.tasks + room.mapIndexed { i, t -> Task(next + i, t, false) }) }
        return n
    }
    fun toggle(ctx: Context, id: Int, task: Int) = change(ctx, id) { m -> m.copy(tasks = m.tasks.map { if (it.id == task) it.copy(done = !it.done) else it }) }

    fun export(ctx: Context) = JSONArray(all(ctx).map { json(it) })
    /** Suma las de una copia; las que ya están iguales no se repiten. */
    fun import(ctx: Context, a: JSONArray) = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) }.forEach { m ->
        if (all(ctx).none { it.title == m.title && it.text == m.text && it.tasks == m.tasks }) create(ctx, m.title, m.list, m.text, m.tasks, m.color) }

    fun sample(ctx: Context) = Memo(0, I18n.tr(ctx, "Mercado"), "ambar", true, "", listOf("Huevos", "Frutas", "Pan", "Leche").mapIndexed { i, t -> Task(i + 1, I18n.tr(ctx, t), i == 1) })
}

/** Escribir tareas nuevas para una lista (una por renglón). */
internal fun MainActivity.addTasks(id: Int) {
    val m = Memos.all(this).firstOrNull { it.id == id && it.list } ?: return; val a = this
    val f = ui.edit().apply { textSize = 18f; isSingleLine = false; maxLines = 6; hint = I18n.tr(a, "Una tarea por renglón"); filters = arrayOf(android.text.InputFilter.LengthFilter(1200)) }
    fun put(): Boolean { val t = f.text.toString(); if (t.isBlank()) return false; if (Memos.add(a, id, t) == 0) toast("Esta lista ya tiene 40 tareas. Quita las hechas para agregar más."); after(NotesWidget::class.java, "notes"); return true }
    ui.sheet(m.title, content = ui.boxed(f), actions = listOf("Agregar" to { put(); Unit }, "Agregar y seguir" to { if (put()) addTasks(id) }))
}

internal fun MainActivity.notesPlate(): View {
    val a = this; val card = ui.plateCard(); val list = Memos.all(this); val cls = NotesWidget::class.java
    if (list.size == 1) noteOpen = list[0].id
    card.addView(ui.sectionTitle("Tus notas y listas"))
    card.addView(ui.note(if (list.isEmpty()) "Marca las tareas desde el widget, sin abrir la app. Se guardan solo en tu teléfono." else "Toca una para abrirla. Se guardan solo en tu teléfono."))
    fun editText(m: Memo) { val f = ui.edit().apply { setText(m.text); setSelection(m.text.length); textSize = 18f; isSingleLine = false; maxLines = 8; hint = I18n.tr(a, "Escribe tu nota"); filters = arrayOf(android.text.InputFilter.LengthFilter(Memos.TEXT_MAX)) }
        ui.sheet(m.title, content = ui.boxed(f, counter = Memos.TEXT_MAX), actions = listOf("Guardar" to { Memos.change(a, m.id) { it.copy(text = f.text.toString().trim()) }; after(cls, "notes") })) }
    list.forEach { m ->
        val open = m.id == noteOpen; val left = m.tasks.count { !it.done }
        val sub = if (!m.list) m.text.lines().firstOrNull().orEmpty().take(40).ifBlank { I18n.tr(a, "Nota vacía") } else if (m.tasks.isEmpty()) I18n.tr(a, "Lista vacía") else if (left == 0) I18n.tr(a, "Todo hecho") else I18n.tr(a, "Faltan {}").replace("{}", left.toString())
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = ui.rowBg(open); isClickable = true; isSelected = open; minimumHeight = ui.dp(56); setPadding(ui.dp(12), ui.dp(6), ui.dp(4), ui.dp(6)); contentDescription = "${m.title}, $sub"
            addView(View(a).apply { background = ui.rect(Layers.color(m.color, 0), 6f) }, LinearLayout.LayoutParams(ui.dp(12), ui.dp(12)))
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(ui.text(m.title, ui.condSemi, 18f, Ui.HEAD)); addView(ui.ellipsize(ui.text(sub, ui.cond, 15f, Ui.DIM))) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(12) })
            addView(ui.textButton("Opciones").apply { contentDescription = I18n.tr(a, "Opciones de {}").replace("{}", m.title); setOnClickListener {
                val items = ArrayList<Pair<String, () -> Unit>>()
                items += "Agregar a mi pantalla" to { Picks.expect(a, "notes", m.id); addWidget(cls); Unit }
                items += "Cambiar nombre" to { askName("Cambiar nombre", m.title, Memos.TITLE_MAX) { t -> Memos.change(a, m.id) { it.copy(title = t) }; after(cls, "notes") } }
                items += "Cambiar color" to { askColor { k -> Memos.change(a, m.id) { it.copy(color = k) }; after(cls, "notes") }; Unit }
                if (m.tasks.any { it.done }) items += "Quitar las hechas" to { Memos.change(a, m.id) { x -> x.copy(tasks = x.tasks.filter { !it.done }) }; after(cls, "notes") }
                items += "Borrar" to { ui.sheet(I18n.tr(a, "¿Borrar «{}»?").replace("{}", m.title), "No se puede recuperar.", actions = listOf("Borrar" to { Memos.delete(a, m.id); after(cls, "notes") })); Unit }
                ui.sheet(m.title, items = items.map { it.first }, onItem = { items[it].second() })
            } }, LinearLayout.LayoutParams(-2, -2))
            setOnClickListener { tick(); noteOpen = if (open) 0 else m.id; build() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        if (!open) return@forEach
        if (!m.list) {
            card.addView(ui.bodyText(m.text.ifBlank { I18n.tr(a, "Escribe tu nota") }, if (m.text.isBlank()) Ui.MUTED else Ui.HEAD, 16f).apply { setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(4)) })
            card.addView(ui.secondary("Editar la nota").apply { setOnClickListener { editText(m) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) }); return@forEach
        }
        m.sorted.forEach { t -> card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(ui.text((if (t.done) "✓  " else "○  ") + t.text, ui.cond, 17f, if (t.done) Ui.MUTED else Ui.HEAD).apply {
                isClickable = true; minimumHeight = ui.dp(48); gravity = Gravity.CENTER_VERTICAL; setPadding(ui.dp(12), ui.dp(4), ui.dp(4), ui.dp(4)); if (t.done) paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                contentDescription = t.text + ", " + I18n.tr(a, if (t.done) "Hecho" else "Sin marcar"); setOnClickListener { tick(); Memos.toggle(a, m.id, t.id); after(cls, "notes") } }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ui.text("×", ui.condSemi, 20f, Ui.DIM).apply { gravity = Gravity.CENTER; isClickable = true; contentDescription = I18n.tr(a, "Quitar") + " " + t.text
                setOnClickListener { Memos.change(a, m.id) { x -> x.copy(tasks = x.tasks.filter { it.id != t.id }) }; after(cls, "notes") } }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
        }, LinearLayout.LayoutParams(-1, -2)) }
        card.addView(ui.secondary("Agregar tareas").apply { setOnClickListener { addTasks(m.id) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    }
    fun create(isList: Boolean) = askName(if (isList) "Nombre de la lista" else "Título de la nota", "", Memos.TITLE_MAX) { t ->
        val m = Memos.create(a, t, isList); if (m == null) toast("Ya tienes 20 notas. Borra alguna para crear otra.") else { noteOpen = m.id; after(cls, "notes"); if (isList) addTasks(m.id) else editText(m) } }
    card.addView(LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        addView((if (list.isEmpty()) ui.primary("Crear una lista") else ui.secondary("Crear una lista")).apply { setOnClickListener { create(true) } }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(ui.secondary("Crear una nota").apply { setOnClickListener { create(false) } }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(8) })
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(14) })
    copiesRows(card, "notes", cls, list.map { it.id to it.title })
    return card
}
