package com.hossa.redoble

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.ScrollView
import com.hossa.redoble.designsystem.R as DsR
import org.json.JSONArray
import org.json.JSONObject

/** Una carpeta de apps, en el orden en que se muestran. */
data class Folder(val id: Int, val name: String, val apps: List<String>)

/** «Carpetas de apps»: se arman solas la primera vez, según el tipo de cada app, y después son del usuario. */
object Folders {
    const val MAX = 12
    const val APPS = 24
    const val NAME_MAX = 20
    private val PKG = Regex("[A-Za-z0-9_.]{1,200}")
    private fun sp(ctx: Context) = ctx.getSharedPreferences("carpetas", Context.MODE_PRIVATE)

    private fun json(f: Folder) = JSONObject().put("id", f.id).put("name", f.name).put("apps", JSONArray(f.apps))
    private fun parse(o: JSONObject): Folder? {
        val name = o.optString("name").trim().take(NAME_MAX); if (name.isBlank()) return null; val a = o.optJSONArray("apps") ?: JSONArray()
        return Folder(o.optInt("id"), name, (0 until a.length()).map { a.optString(it) }.filter { PKG.matches(it) }.distinct().take(APPS))
    }
    private fun read(ctx: Context): List<Folder>? = try {
        sp(ctx).getString("list", null)?.let { t -> val a = JSONArray(t); (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) } }
    } catch (e: Exception) { ErrorLog.quiet(e, "Folders"); null }
    @Synchronized private fun write(ctx: Context, l: List<Folder>) { sp(ctx).edit().putString("list", JSONArray(l.map { json(it) }).toString()).commit() }

    /** Las carpetas; si nunca hubo, las propone. */
    @Synchronized fun all(ctx: Context): List<Folder> = read(ctx) ?: propose(ctx).also { if (it.isNotEmpty()) write(ctx, it) }
    /** Las apps de una carpeta que siguen instaladas. */
    fun live(ctx: Context, f: Folder): List<String> { val here = here(ctx); return f.apps.filter { it in here } }
    // Una sola consulta para todas las carpetas, válida unos segundos
    @Volatile internal var seen: Pair<Long, Map<String, Int>>? = null
    private fun kinds(ctx: Context): Map<String, Int> { val t = android.os.SystemClock.elapsedRealtime(); seen?.takeIf { t - it.first in 0..5_000L && it.second.isNotEmpty() }?.let { return it.second }; return Apps.kinds(ctx).also { seen = t to it } }
    private fun here(ctx: Context) = kinds(ctx).keys

    // ---- Qué carpeta va en cada lugar de cada widget puesto (0 = por elegir)
    fun slots(ctx: Context, copy: Int): List<Int> = sp(ctx).getString("lugares@$copy", null)?.split(",")?.mapNotNull { it.toIntOrNull() }.orEmpty()
    fun setSlots(ctx: Context, copy: Int, l: List<Int>) { sp(ctx).edit().putString("lugares@$copy", l.joinToString(",")).commit() }
    fun put(ctx: Context, copy: Int, slot: Int, folder: Int) { if (slot !in 0..15) return; val l = slots(ctx, copy).toMutableList(); while (l.size <= slot) l += 0; l[slot] = folder; setSlots(ctx, copy, l) }
    fun forget(ctx: Context, copy: Int) { sp(ctx).edit().remove("lugares@$copy").commit() }
    fun restored(ctx: Context, old: IntArray, new: IntArray) { val v = old.map { sp(ctx).getString("lugares@$it", null) }; val e = sp(ctx).edit(); old.forEach { e.remove("lugares@$it") }; v.forEachIndexed { i, t -> if (t != null && i < new.size) e.putString("lugares@${new[i]}", t) }; e.commit() }

    /** Suma apps al final (sin repetir), quita una o la lleva al primer lugar. */
    fun add(ctx: Context, id: Int, apps: List<String>) = change(ctx, id) { it.copy(apps = (it.apps + apps).distinct().take(APPS)) }
    fun remove(ctx: Context, id: Int, pkg: String) = change(ctx, id) { it.copy(apps = it.apps - pkg) }
    fun first(ctx: Context, id: Int, pkg: String) = change(ctx, id) { it.copy(apps = listOf(pkg) + (it.apps - pkg)) }
    /** Las del mismo tipo que faltan: por el nombre de la carpeta o, si no dice nada, por el tipo que más se repite en ella. */
    fun suggest(ctx: Context, f: Folder): Set<String> {
        val all = kinds(ctx); val inside = f.apps.toSet()
        val g = GROUPS.map { it.first }.firstOrNull { I18n.tr(ctx, it).equals(f.name, true) || it.equals(f.name, true) }
            ?: f.apps.mapNotNull { p -> all[p]?.let { group(p, it) } }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value * 2 >= f.apps.size }?.key ?: return emptySet()
        return all.filter { (p, k) -> p !in inside && group(p, k) == g }.keys
    }
    /** La hoja para sumar apps a la carpeta [id]. */
    fun openAdd(a: Activity, ui: Ui, id: Int, done: () -> Unit) {
        val f = all(a).firstOrNull { it.id == id } ?: return; val room = APPS - f.apps.size
        if (room <= 0) { android.widget.Toast.makeText(a, I18n.tr(a, "Caben 24 apps por carpeta. Quita alguna para añadir otra."), android.widget.Toast.LENGTH_LONG).show(); return }
        AppPicker(a, ui, 0, 0, emptyList(), room, { l -> if (l.isNotEmpty()) { add(a, id, l); done() } }, f.apps.toSet(), suggest(a, f), true) {}.show()
    }

    @Synchronized fun create(ctx: Context, name: String, apps: List<String> = emptyList()): Folder? {
        val l = all(ctx); if (l.size >= MAX || name.isBlank()) return null
        val f = Folder((l.maxOfOrNull { it.id } ?: 0) + 1, name.trim().take(NAME_MAX), apps.take(APPS)); write(ctx, l + f); return f
    }
    @Synchronized fun change(ctx: Context, id: Int, f: (Folder) -> Folder) = write(ctx, all(ctx).map { if (it.id == id) f(it) else it })
    @Synchronized fun delete(ctx: Context, id: Int) = write(ctx, all(ctx).filter { it.id != id })
    @Synchronized fun up(ctx: Context, id: Int) { val l = all(ctx).toMutableList(); val i = l.indexOfFirst { it.id == id }; if (i > 0) { l.add(i - 1, l.removeAt(i)); write(ctx, l) } }
    @Synchronized fun remake(ctx: Context) = write(ctx, propose(ctx))

    fun color(ctx: Context) = sp(ctx).getBoolean("color", true)
    fun setColor(ctx: Context, on: Boolean) = sp(ctx).edit().putBoolean("color", on).commit()
    fun names(ctx: Context) = sp(ctx).getBoolean("names", true)
    fun setNames(ctx: Context, on: Boolean) = sp(ctx).edit().putBoolean("names", on).commit()

    fun export(ctx: Context): JSONObject = JSONObject().put("color", color(ctx)).put("names", names(ctx)).also { o -> read(ctx)?.let { l -> o.put("list", JSONArray(l.map { json(it) })) } }
    /** Las de la copia quedan como estaban; si aquí hay alguna con otro nombre, se conserva. */
    @Synchronized fun import(ctx: Context, o: JSONObject) {
        setColor(ctx, o.optBoolean("color", true)); setNames(ctx, o.optBoolean("names", true))
        val a = o.optJSONArray("list") ?: return; val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { parse(it) }
        if (l.isNotEmpty()) write(ctx, (l + read(ctx).orEmpty().filter { m -> l.none { it.name == m.name } }).take(MAX).mapIndexed { i, f -> f.copy(id = i + 1) })
    }

    // ---- La propuesta

    /** Nombre de cada grupo y las pistas para las apps que no declaran su tipo. */
    private val GROUPS = listOf(
        "Mensajes" to "messag|whatsapp|telegram|signal|mail|gm$|dialer|contacts|sms|mms|discord|outlook|incallui|orca",
        "Redes" to "instagram|facebook|tiktok|musically|twitter|snapchat|reddit|pinterest|linkedin|threads|barcelona",
        "Música" to "music|spotify|deezer|radio|podcast|audio|rockplay|guitar|tuner|soundcloud|shazam",
        "Videos" to "video|youtube|netflix|movie|player|twitch|disney|hbo|prime|vlc",
        "Fotos" to "camera|photo|gallery|image|gcam|snapseed",
        "Juegos" to "game|juego|supercell|roblox|minecraft|com\\.king\\.",
        "Dinero" to "bank|banc|nequi|daviplata|wallet|pay|finance|nubank|bbva",
        "Compras" to "shop|amazon|mercadolibre|rappi|market|aliexpress|temu|falabella|exito",
        "Viajes" to "maps|waze|uber|didi|travel|booking|airbnb|earth|indriver|sinet|transit",
        "Noticias" to "news|noticia|eltiempo|magazine",
        "Trabajo" to "docs|sheets|slides|office|word|excel|notes|keep|drive|meet|zoom|teams|calendar|pdf|github|claude|chatgpt|notion",
        "Herramientas" to "calc|clock|deskclock|settings|file|weather|browser|chrome|firefox|scanner|recorder|compass|security|theme|vending|clean|launcher|google")
        .map { (n, r) -> n to Regex(r) }

    internal fun group(pkg: String, category: Int): String? = when (category) {
        ApplicationInfo.CATEGORY_GAME -> "Juegos"; ApplicationInfo.CATEGORY_AUDIO -> "Música"; ApplicationInfo.CATEGORY_VIDEO -> "Videos"
        ApplicationInfo.CATEGORY_IMAGE -> "Fotos"; ApplicationInfo.CATEGORY_NEWS -> "Noticias"; ApplicationInfo.CATEGORY_MAPS -> "Viajes"
        else -> pkg.lowercase().let { p -> GROUPS.firstOrNull { it.second.containsMatchIn(p) }?.first }
            ?: when (category) { ApplicationInfo.CATEGORY_SOCIAL -> "Redes"; ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Trabajo"; else -> null }
    }

    /** Primero «Favoritas» (las de «Mis apps»); luego los grupos con dos apps o más, los más llenos primero; al final, el resto. */
    private fun propose(ctx: Context): List<Folder> = try {
        val out = ArrayList<Pair<String, List<String>>>()
        val mine = (0 until Prefs.usedSlots(ctx)).map { Prefs.app(ctx, it) }.filter { AppSets.installed(ctx, it) }.distinct(); if (mine.size >= 2) out += "Favoritas" to mine
        val by = Apps.kinds(ctx).entries.groupBy({ group(it.key, it.value) }, { it.key })
        val full = by.filter { it.key != null && it.value.size >= 2 }.toList().sortedByDescending { minOf(it.second.size, 6) }
        full.take(MAX - 2).forEach { (n, l) -> out += n!! to l.sortedBy { mine.indexOf(it).let { i -> if (i < 0) 99 else i } } }
        val rest = by.filter { (n, l) -> n == null || full.none { it.first == n } || l.size < 2 }.values.flatten(); if (rest.isNotEmpty()) out += "Otras apps" to rest
        out.take(MAX).mapIndexed { i, (n, l) -> Folder(i + 1, I18n.tr(ctx, n).take(NAME_MAX), l.take(APPS)) }
    } catch (e: Exception) { ErrorLog.quiet(e, "Folders.propose"); emptyList() }
}

/** Una carpeta de cristal con cuatro apps; estirado, varias carpetas (dos a lo ancho, cuatro en grande). */
class FoldersWidget : CanvasWidget() {
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { Picks.forget(ctx, "folders", it); Folders.forget(ctx, it) } }
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) { super.onRestored(ctx, oldIds, newIds); Picks.restored(ctx, "folders", oldIds, newIds); Folders.restored(ctx, oldIds, newIds) }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 160, 170); val (cols, rows) = grid(sz); val all = Folders.all(ctx)
        val shown = chosen(ctx, id, all, cols * rows).map { f -> f?.let { it to Folders.live(ctx, it) } }; val spots = ArrayList<Spot>()
        val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, shown, Folders.color(ctx), Folders.names(ctx), spots))
        spots.forEachIndexed { i, s ->
            val code = 300_000 + (id % 1000) * 64 + i; val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val go = when {
                s.pkg != null -> PendingIntent.getActivity(ctx, code, Intent(ctx, OpenApp::class.java).putExtra("pkg", s.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
                s.folder != null -> PendingIntent.getActivity(ctx, code, Intent(ctx, FolderWindow::class.java).putExtra("folder", s.folder.id).putExtra("copy", id).putExtra("slot", s.slot).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), flags)
                // Un lugar vacío pregunta ahí mismo qué carpeta va
                else -> PendingIntent.getActivity(ctx, code, Intent(ctx, FolderWindow::class.java).putExtra("copy", id).putExtra("slot", s.slot).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), flags)
            }
            val desc = s.pkg?.let { Badges.name(ctx, it) } ?: s.folder?.takeIf { s.open }?.let { Badges.label(ctx, I18n.tr(ctx, "Abrir carpeta {}").replace("{}", it.name), Badges.sum(ctx, it.apps)) } ?: I18n.tr(ctx, if (s.folder != null) "Elegir las apps" else "Elegir carpeta")
            v.tapAt(ctx, sz, s.rect, go, desc, 34f)
        }
        Kit.push(mgr, id, v)
    }

    /** Una zona que se toca: una app, la carpeta entera ([open]) o un lugar por llenar. */
    class Spot(val rect: RectF, val folder: Folder?, val pkg: String?, val open: Boolean, val slot: Int)

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, FoldersWidget::class.java)
        /** Cuántas carpetas caben, a lo ancho y a lo alto. */
        fun grid(sz: Kit.Size) = (sz.wDp / 148).coerceIn(1, 4) to (sz.hDp / 150).coerceIn(1, 4)
        /** La carpeta de cada lugar (null = por elegir). La vista previa muestra las primeras. */
        fun chosen(ctx: Context, copy: Int, all: List<Folder>, n: Int): List<Folder?> {
            if (copy < 0) return List(n) { all.getOrNull(it) }
            if (Folders.slots(ctx, copy).isEmpty()) {
                val old = Picks.of(ctx, "folders", copy); val asked = Picks.expected(ctx, "folders")
                // Los puestos antes de la 20.8 se quedan como estaban; uno nuevo trae la pedida o espera a que se elija
                val l = if (old != 0) from(all, old, n).map { it.id } else if (asked != 0) listOf(asked) else return List(n) { null }
                if (Kit.capturing()) return List(n) { i -> all.firstOrNull { it.id == l.getOrNull(i) } }
                Folders.setSlots(ctx, copy, l); if (old == 0) Picks.clearExpected(ctx, "folders")
            }
            val l = Folders.slots(ctx, copy); return List(n) { i -> all.firstOrNull { it.id == l.getOrNull(i) } }
        }
        /** Desde la elegida y las que siguen, sin repetir. */
        fun from(all: List<Folder>, first: Int?, n: Int): List<Folder> { val i = all.indexOfFirst { it.id == first }.coerceAtLeast(0); return (all.drop(i) + all.take(i)).take(n) }

        fun draw(ctx: Context, sz: Kit.Size, folders: List<Pair<Folder, List<String>>?>, color: Boolean, names: Boolean, spots: MutableList<Spot> = ArrayList()): Bitmap {
            val dp = sz.w.toFloat() / sz.wDp; val (cols, rows) = grid(sz); val out = Bitmap.createBitmap(sz.w, sz.h, Bitmap.Config.ARGB_8888); val c = Canvas(out)
            val cw = sz.w.toFloat() / cols; val ch = sz.h.toFloat() / rows; val ts = minOf(13.5f * dp, ch * 0.13f); val nh = if (names && ch > 84 * dp) ts * 1.5f else 0f
            val fp = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            for (k in 0 until cols * rows) {
                val item = folders.getOrNull(k); val x0 = cw * (k % cols); val y0 = ch * (k / cols); val th = ch - nh
                // Bajito: una fila de cuatro; si no, el cuadrado más grande que quepa
                val row = cw > th * 1.6f; val side = minOf(cw, th); val tw = if (row) cw else minOf(cw, side * 1.12f); val tt = if (row) th else minOf(th, side * 1.12f)
                val left = x0 + (cw - tw) / 2; val top = y0 + (th - tt) / 2
                val (b, gc, r) = LiquidGlass.card(ctx, tw.toInt().coerceAtLeast(2), tt.toInt().coerceAtLeast(2), dp)
                val folder = item?.first; val apps = item?.second.orEmpty(); val local = places(r, row)
                fun up(q: RectF) = RectF(q).apply { offset(left, top) }
                // Tocar el fondo de la carpeta también la abre
                spots += Spot(up(r), folder, null, apps.isNotEmpty(), k)
                if (item == null && r.height() > 90 * dp && r.width() > 100 * dp) {
                    val fs = minOf(14 * dp, r.width() * 0.095f); val tp = pen(ctx, fs, align = Paint.Align.CENTER)
                    plus(gc, RectF(r).apply { offset(0f, -r.height() * 0.12f) }, dp); Kit.wrap(tp, I18n.tr(ctx, "Toca para elegir carpeta"), r.width() * 0.86f, 2).forEachIndexed { i, t -> gc.drawText(t, r.centerX(), r.centerY() + r.height() * 0.16f + i * fs * 1.25f, tp) }
                } else if (item == null || apps.isEmpty()) plus(gc, r, dp)
                else local.forEachIndexed { i, q ->
                    if (i == 3 && apps.size > 4) { few(ctx, gc, q, apps.drop(3).take(4), color, fp); Badges.at(ctx, gc, q, Badges.sum(ctx, apps.drop(3)), dp); spots += Spot(up(q), folder, null, true, k) }
                    else apps.getOrNull(i)?.let { p -> icon(ctx, gc, q, p, color, fp); Badges.on(ctx, gc, q, p, dp); spots += Spot(up(q), folder, p, false, k) }
                }
                c.drawBitmap(b, left, top, null); b.recycle()
                if (nh > 0) {
                    // El total de la carpeta va junto a su nombre: en la esquina taparía el globito de la segunda app
                    val total = Badges.sum(ctx, apps); val rr = if (total == 0) 0f else if (Badges.mode(ctx) == Badges.NUM) ts * 0.6f else ts * 0.3f; val room = if (total == 0) 0f else rr * 2 + 6 * dp + if (total > 9 && rr > ts * 0.4f) ts * 0.7f else 0f
                    val tp = pen(ctx, ts, align = Paint.Align.CENTER); val name = Kit.ellipsize(tp, folder?.name.orEmpty(), cw - 12 * dp - room); val y = top + tt + ts * 0.86f; val mid = x0 + cw / 2 - room / 2
                    c.line(tp, name, mid, y, ts, cw - 12 * dp - room)
                    if (total > 0) Badges.pill(ctx, c, mid + tp.measureText(name) / 2 + room - rr, y - ts * 0.34f, rr, if (Badges.mode(ctx) == Badges.NUM) Badges.text(total) else "")
                }
            }
            return out
        }

        /** Los cuatro lugares: dos y dos, o en fila. */
        private fun places(r: RectF, row: Boolean): List<RectF> {
            val m = minOf(r.width(), r.height()); val pad = m * if (row) 0.15f else 0.105f; val gap = m * 0.075f; val n = if (row) 4 else 2
            val s = if (row) minOf(r.height() - pad * 2, (r.width() - pad * 2 - gap * 3) / 4) else (m - pad * 2 - gap) / 2; val gx = if (row) (r.width() - pad * 2 - s * 4) / 3 else (r.width() - pad * 2 - s * 2)
            val gy = if (row) 0f else r.height() - pad * 2 - s * 2; val y0 = if (row) r.centerY() - s / 2 else r.top + pad
            return (0..3).map { i -> val x = r.left + pad + (i % n) * (s + gx); val y = y0 + (i / n) * (s + gy); RectF(x, y, x + s, y + s) }
        }

        private fun icon(ctx: Context, c: Canvas, q: RectF, pkg: String, color: Boolean, p: Paint) {
            if (color) { Graphics.colorIcon(ctx, pkg, q.width().toInt().coerceIn(24, 220))?.let { c.drawBitmap(it, null, q, p) }; return }
            val g = Paint(Paint.ANTI_ALIAS_FLAG); g.shader = LinearGradient(0f, q.top, 0f, q.bottom, Color.argb(74, 255, 255, 255), Color.argb(26, 255, 255, 255), Shader.TileMode.CLAMP); c.drawOval(q, g)
            val s = q.width() * 0.22f; Graphics.monoIcon(ctx, pkg, Color.WHITE, (q.width() * 0.56f).toInt().coerceIn(24, 220))?.let { c.drawBitmap(it, null, RectF(q).apply { inset(s, s) }, p) }
        }
        /** El cuarto lugar cuando hay más: cuatro miniaturas. */
        private fun few(ctx: Context, c: Canvas, q: RectF, apps: List<String>, color: Boolean, p: Paint) {
            val g = Paint(Paint.ANTI_ALIAS_FLAG); g.color = Color.argb(38, 255, 255, 255); val rad = q.width() * 0.26f; c.drawRoundRect(q, rad, rad, g)
            val gap = q.width() * 0.08f; val pad = q.width() * 0.09f; val s = (q.width() - pad * 2 - gap) / 2
            apps.forEachIndexed { i, a -> val x = q.left + pad + (i % 2) * (s + gap); val y = q.top + pad + (i / 2) * (s + gap); icon(ctx, c, RectF(x, y, x + s, y + s), a, color, p) }
        }
        private fun plus(c: Canvas, r: RectF, dp: Float) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = maxOf(1.6f, 1.8f * dp); p.color = Color.argb(200, 255, 255, 255); val s = minOf(r.width(), r.height()) * 0.11f
            c.drawLine(r.centerX() - s, r.centerY(), r.centerX() + s, r.centerY(), p); c.drawLine(r.centerX(), r.centerY() - s, r.centerX(), r.centerY() + s, p)
        }
    }
}

/** La carpeta abierta: una ventana de cristal con todas sus apps, sobre la pantalla de inicio. Ahí mismo se añaden, se quitan y se ordenan. */
class FolderWindow : Activity() {
    private lateinit var ui: Ui
    private var id = 0
    private var edit = false
    private var blur = false
    /** El widget y el lugar desde donde se abrió. */
    private var copy = -1
    private var slot = 0
    private var choosing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent?.getIntExtra("folder", 0) ?: 0; edit = savedInstanceState?.getBoolean("edit") == true
        copy = intent?.getIntExtra("copy", -1) ?: -1; slot = intent?.getIntExtra("slot", 0) ?: 0
        val f = Folders.all(this).firstOrNull { it.id == id }; if (f == null && copy < 0) { toApp(); return }; choosing = f == null || savedInstanceState?.getBoolean("choosing") == true
        Ui.setLook(AppLook.current(this)); ui = Ui(this, Prefs.accent(this))
        if (Build.VERSION.SDK_INT >= 31 && windowManager.isCrossWindowBlurEnabled) { blur = true; window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND); window.attributes = window.attributes.apply { blurBehindRadius = 60 } }
        window.setLayout(-1, -1); val empty = f != null && Folders.live(this, f).isEmpty(); if (empty) edit = true
        val card = show() ?: return
        if (savedInstanceState != null) return
        if (Ui.motionOn(this)) card.apply { scaleX = 0.86f; scaleY = 0.86f; alpha = 0f; animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Tokens.Motion.FAST).start() }
        if (empty) add()
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putBoolean("edit", edit); o.putBoolean("choosing", choosing) }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }

    private fun toApp() { startActivity(Intent(this, MainActivity::class.java).putExtra("ficha", "folders").putExtra("folder", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)); finish() }
    private fun add() = Folders.openAdd(this, ui, id) { changed() }
    private fun changed() { previewCache.remove("folders"); FoldersWidget.updateAll(applicationContext); show() }

    /** Dibuja la ventana como está ahora la carpeta. */
    private fun show(): View? {
        if (choosing) return choose()
        val f = Folders.all(this).firstOrNull { it.id == id } ?: run { finish(); return null }; val apps = Folders.live(this, f)
        // Al editar, el último lugar es «+»
        val cells: List<String?> = if (edit) apps + null else apps
        val white = Color.WHITE; val cols = if (cells.size <= 4) 2 else if (cells.size <= 9) 3 else 4; val big = cells.size > cols * 4
        val card = glass(f.name)
        if (edit) card.addView(ui.text("Toca una app para quitarla. Mantenla presionada para ponerla de primera.", ui.cond, 15f, 0xD9FFFFFF.toInt()).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(8) })
        else (card.getChildAt(0).layoutParams as LinearLayout.LayoutParams).bottomMargin = ui.dp(12)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cells.chunked(cols).forEach { l -> body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            for (i in 0 until cols) addView(if (i < l.size) cell(l[i], f) else View(context), LinearLayout.LayoutParams(0, if (i < l.size) -2 else 1, 1f))
        }, LinearLayout.LayoutParams(-1, -2)) }
        card.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f).apply { if (!big) { height = -2; weight = 0f } })
        if (edit && copy >= 0) card.addView(link("Mostrar otra carpeta") { choosing = true; show() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            if (edit) addView(link("Más opciones") { toApp() }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(link(if (edit) "Listo" else "Editar carpeta") { edit = !edit; show() }, LinearLayout.LayoutParams(0, -2, 1f))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        place(card, maxOf(cols, if (edit) 3 else 2) * 96 + 32, big)
        return card
    }

    private fun link(t: String, go: () -> Unit) = ui.text(t, ui.condSemi, 16f, Color.WHITE).apply { gravity = Gravity.CENTER; minHeight = ui.dp(48); isClickable = true; isFocusable = true; background = ui.rowBg(); setOnClickListener { go() } }
    /** La tarjeta de cristal con su título. */
    private fun glass(title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; isClickable = true; setPadding(ui.dp(16), ui.dp(18), ui.dp(16), ui.dp(12))
        background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, if (blur) intArrayOf(0xB03A4666.toInt(), 0xB0202739.toInt()) else intArrayOf(0xF22F3A55.toInt(), 0xF21A2030.toInt()))
            .apply { cornerRadius = ui.dp(28).toFloat(); setStroke(ui.dp(1), 0x66FFFFFF) }
        addView(ui.text(title, ui.condSemi, 24f, Color.WHITE).apply { gravity = Gravity.CENTER; if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(4) })
    }
    private fun place(card: View, wDp: Int, big: Boolean) = setContentView(FrameLayout(this).apply {
        contentDescription = I18n.tr(context, "Cerrar"); setOnClickListener { finish() }
        addView(card, FrameLayout.LayoutParams(minOf(resources.displayMetrics.widthPixels - ui.dp(24) * 2, ui.dp(wDp)), if (big) (resources.displayMetrics.heightPixels * 0.72f).toInt() else -2, Gravity.CENTER))
    })

    /** Qué carpeta va en este lugar del widget: solo cambia ese. */
    private fun choose(): View {
        val list = Folders.all(this); val now = Folders.slots(this, copy).getOrNull(slot) ?: 0; val card = glass("¿Qué carpeta quieres?"); val big = list.size > 7
        fun set(n: Int) { Folders.put(this, copy, slot, n); previewCache.remove("folders"); FoldersWidget.updateAll(applicationContext) }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        list.forEach { f -> body.addView(folderRow(ui, f, f.id == now, Color.WHITE, 0xB3FFFFFF.toInt()) { set(f.id); finish() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) }) }
        card.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f).apply { if (!big) { height = -2; weight = 0f } })
        card.addView(link("Crear una carpeta") { ui.askName("Nombre de la carpeta", "", Folders.NAME_MAX) { t ->
            val f = Folders.create(this, t); if (f == null) android.widget.Toast.makeText(this, I18n.tr(this, "Ya tienes 12 carpetas. Borra alguna para crear otra."), android.widget.Toast.LENGTH_LONG).show()
            else { set(f.id); id = f.id; choosing = false; edit = true; show(); add() } } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        if (now != 0) card.addView(link("Dejar este lugar vacío") { set(0); finish() }, LinearLayout.LayoutParams(-1, -2))
        place(card, 340, big)
        return card
    }

    /** Una app de la carpeta, o «+» si [p] es null. */
    private fun cell(p: String?, f: Folder): View {
        val color = Folders.color(this); val px = ui.dp(56); val app = applicationContext; val name = if (p == null) I18n.tr(this, "Añadir") else Apps.label(this, p)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; isClickable = true; isFocusable = true; background = ui.rowBg(); setPadding(ui.dp(2), ui.dp(8), ui.dp(2), ui.dp(8))
            contentDescription = if (p == null) I18n.tr(context, "Añadir apps") else if (edit) I18n.tr(context, "Quitar {}").replace("{}", name) else Badges.name(context, p)
            addView(FrameLayout(context).apply {
                clipChildren = false
                if (p == null) addView(ui.text("+", ui.cond, 30f, Color.WHITE).apply { gravity = Gravity.CENTER; includeFontPadding = false; background = ui.rect(0x2EFFFFFF, 28f, 0x66FFFFFF, 1f) }, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
                else addView(ImageView(context).apply { IconLoad.into(this, "$p|$px|$color") { if (color) Graphics.colorIcon(app, p, px) else Graphics.monoIcon(app, p, Color.WHITE, px) } }, FrameLayout.LayoutParams(px, px, Gravity.CENTER))
                val n = if (p == null || edit) 0 else Badges.of(context, p); val num = Badges.mode(context) == Badges.NUM
                if (n > 0) addView(ui.text(if (num) Badges.text(n) else "", ui.condSemi, 15f, Color.WHITE).apply { gravity = Gravity.CENTER; includeFontPadding = false; background = ui.rect(0xFFE0322B.toInt(), 12f, Color.WHITE, 1f); if (num) { minWidth = ui.dp(24); setPadding(ui.dp(6), 0, ui.dp(6), 0) } },
                    FrameLayout.LayoutParams(if (num) -2 else ui.dp(14), ui.dp(if (num) 24 else 14), Gravity.TOP or Gravity.END))
                if (p != null && edit) addView(ui.text("×", ui.condSemi, 18f, 0xFF10141C.toInt()).apply { gravity = Gravity.CENTER; includeFontPadding = false; background = ui.oval(Color.WHITE) }, FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.TOP or Gravity.END))
            }, LinearLayout.LayoutParams(px + ui.dp(12), px + ui.dp(4)))
            addView(ui.ellipsize(ui.text(name, ui.cond, 15f, Color.WHITE)).apply { gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
            setOnClickListener { when {
                p == null -> add()
                edit -> { Folders.remove(context, f.id, p); changed() }
                else -> { startActivity(Intent(context, OpenApp::class.java).putExtra("pkg", p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
            } }
            if (p != null) setOnLongClickListener { ui.sheet(name, items = listOf("Poner de primera", "Quitar de la carpeta"), onItem = { n -> if (n == 0) Folders.first(this@FolderWindow, f.id, p) else Folders.remove(this@FolderWindow, f.id, p); changed() }); true }
        }
    }
}

// ------------------------------------------------------------------ en la app

/** Una carpeta en una lista: nombre, cuántas apps y sus primeros íconos. */
internal fun folderRow(ui: Ui, f: Folder, on: Boolean, ink: Int, dim: Int, go: () -> Unit): View {
    val ctx = ui.ctx; val live = Folders.live(ctx, f); val sub = if (live.isEmpty()) I18n.tr(ctx, "Sin apps") else if (live.size == 1) I18n.tr(ctx, "1 app") else I18n.tr(ctx, "{} apps").replace("{}", live.size.toString())
    return LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = ui.rowBg(on); isClickable = true; isSelected = on; minimumHeight = ui.dp(56); setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6)); contentDescription = "${f.name}, $sub"
        addView(LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; addView(ui.ellipsize(ui.text(f.name, ui.condSemi, 18f, ink))); addView(ui.text(sub, ui.cond, 15f, dim)) }, LinearLayout.LayoutParams(0, -2, 1f))
        live.take(4).forEach { p -> addView(ImageView(ctx).apply { val app = ctx.applicationContext; val px = ui.dp(28); IconLoad.into(this, "$p|$px|true") { Graphics.colorIcon(app, p, px) } }, LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)).apply { marginStart = ui.dp(6) }) }
        setOnClickListener { go() }
    }
}

/** «¿Qué carpeta quieres?»: las que hay o una nueva. */
internal fun MainActivity.askFolder(empty: Boolean = false, done: (Int) -> Unit) {
    val a = this; val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; var d: android.app.Dialog? = null
    Folders.all(this).forEach { f -> box.addView(folderRow(ui, f, false, Ui.HEAD, Ui.DIM) { d?.dismiss(); done(f.id) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) }) }
    val more = ArrayList<Pair<String, () -> Unit>>()
    more += "Crear una carpeta" to { askName("Nombre de la carpeta", "", Folders.NAME_MAX) { t ->
        val f = Folders.create(a, t); if (f == null) toast("Ya tienes 12 carpetas. Borra alguna para crear otra.") else { folderOpen = f.id; build(); Folders.openAdd(a, ui, f.id) { after(FoldersWidget::class.java, "folders"); done(f.id) } } } }
    if (empty) more += "Dejar este lugar vacío" to { done(0) }
    d = ui.sheet("¿Qué carpeta quieres?", content = box, actions = more)
}

internal fun MainActivity.foldersPlate(): View {
    val a = this; val card = ui.plateCard(); val list = Folders.all(this); val cls = FoldersWidget::class.java
    fun done() = after(cls, "folders")
    fun pick(f: Folder) = Folders.openAdd(a, ui, f.id) { done() }
    if (list.size == 1) folderOpen = list[0].id
    card.addView(ui.sectionTitle("Tus carpetas"))
    card.addView(ui.note(if (list.isEmpty()) "Crea la primera y elige sus apps." else "Las armamos según el tipo de cada app. Toca una para añadir o quitar apps."))
    list.forEachIndexed { i, f ->
        val live = Folders.live(this, f); val sub = if (live.isEmpty()) I18n.tr(a, "Sin apps") else if (live.size == 1) I18n.tr(a, "1 app") else I18n.tr(a, "{} apps").replace("{}", live.size.toString())
        val open = f.id == folderOpen
        fun icon(p: String, dp: Int) = ImageView(a).apply { val app = a.applicationContext; val px = ui.dp(dp); IconLoad.into(this, "$p|$px|true") { Graphics.colorIcon(app, p, px) } }
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = ui.rowBg(open); isClickable = true; isSelected = open; minimumHeight = ui.dp(56); setPadding(ui.dp(8), ui.dp(6), ui.dp(4), ui.dp(6)); contentDescription = "${f.name}, $sub"
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(ui.ellipsize(ui.text(f.name, ui.condSemi, 18f, Ui.HEAD))); addView(ui.text(sub, ui.cond, 15f, Ui.DIM)) }, LinearLayout.LayoutParams(0, -2, 1f))
            if (!open) live.take(4).forEach { p -> addView(icon(p, 28), LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)).apply { marginStart = ui.dp(6) }) }
            else addView(ui.textButton("Opciones").apply { contentDescription = I18n.tr(a, "Opciones de {}").replace("{}", f.name); setOnClickListener {
                val items = ArrayList<Pair<String, () -> Unit>>()
                items += "Agregar a mi pantalla" to { Picks.expect(a, "folders", f.id); addWidget(cls); Unit }
                items += "Cambiar nombre" to { askName("Cambiar nombre", f.name, Folders.NAME_MAX) { t -> Folders.change(a, f.id) { it.copy(name = t) }; done() } }
                if (i > 0) items += "Subir" to { Folders.up(a, f.id); done() }
                items += "Borrar" to { ui.sheet(I18n.tr(a, "¿Borrar «{}»?").replace("{}", f.name), "Tus apps no se tocan: solo se borra la carpeta.", actions = listOf("Borrar" to { Folders.delete(a, f.id); done() })); Unit }
                ui.sheet(f.name, items = items.map { it.first }, onItem = { items[it].second() })
            } }, LinearLayout.LayoutParams(-2, -2))
            setOnClickListener { tick(); folderOpen = if (open) 0 else f.id; build() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
        if (!open) return@forEachIndexed
        live.forEachIndexed { n, p ->
            val name = Apps.label(a, p)
            card.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(ui.dp(12), 0, ui.dp(4), 0); minimumHeight = ui.dp(56)
                addView(icon(p, 36), LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)))
                addView(ui.ellipsize(ui.text(name, ui.cond, 18f, Ui.HEAD)), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = ui.dp(12) })
                if (n > 0) addView(ui.text("↑", ui.condSemi, 22f, Ui.MUTED).apply { gravity = Gravity.CENTER; isClickable = true; contentDescription = I18n.tr(a, "Poner {} de primera").replace("{}", name)
                    setOnClickListener { tick(); Folders.first(a, f.id, p); done() } }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
                addView(ui.text("×", ui.condSemi, 26f, Ui.MUTED).apply { gravity = Gravity.CENTER; isClickable = true; contentDescription = I18n.tr(a, "Quitar {}").replace("{}", name)
                    setOnClickListener { tick(); Folders.remove(a, f.id, p); done() } }, LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)))
            }, LinearLayout.LayoutParams(-1, -2))
        }
        card.addView(ui.secondary("+ Añadir apps").apply { setOnClickListener { pick(f) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8); bottomMargin = ui.dp(8) })
        if (live.size > 1) card.addView(ui.note("La flecha pone esa app de primera: las cuatro primeras son las que más se ven. Quitar una app de aquí no la desinstala."))
    }
    card.addView((if (list.isEmpty()) ui.primary("Crear una carpeta") else ui.secondary("Crear una carpeta")).apply { setOnClickListener { askName("Nombre de la carpeta", "", Folders.NAME_MAX) { t ->
        val f = Folders.create(a, t); if (f == null) toast("Ya tienes 12 carpetas. Borra alguna para crear otra.") else { folderOpen = f.id; done(); pick(f) } } } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    card.addView(ui.textButton("Armarlas de nuevo").apply { setOnClickListener { ui.sheet("¿Armar las carpetas de nuevo?", "Se reemplazan las que tienes por otras según el tipo de cada app.", actions = listOf("Armarlas" to { Folders.remake(a); done() })) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    card.addView(ui.label("ÍCONOS"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(12); bottomMargin = ui.dp(6) })
    card.addView(ui.segmented(listOf(true to "A color", false to "Sin color"), Folders.color(this)) { Folders.setColor(a, it); done() })
    card.addView(switchRow("Mostrar los nombres", Folders.names(this)) { Folders.setNames(a, it); done() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    // Qué muestra cada lugar de cada widget puesto
    val ids = Kit.ids(this, cls); val mgr = AppWidgetManager.getInstance(this)
    if (ids.isNotEmpty()) card.addView(ui.label("EN TU PANTALLA"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(14); bottomMargin = ui.dp(2) })
    ids.forEachIndexed { w, id ->
        val (cols, rows) = FoldersWidget.grid(Kit.size(this, mgr, id, 160, 170)); val n = cols * rows
        FoldersWidget.chosen(this, id, list, n).forEachIndexed { k, f ->
            val name = (if (ids.size == 1) I18n.tr(a, "Muestra") else I18n.tr(a, "Widget {}").replace("{}", "${w + 1}")) + if (n > 1) " · " + I18n.tr(a, "lugar {}").replace("{}", "${k + 1}") else ""
            card.addView(ui.actionRow(name, R.drawable.ic_grid, f?.name ?: I18n.tr(a, "Por elegir")).apply { setOnClickListener { askFolder(empty = f != null) { x -> Folders.put(a, id, k, x); done() } } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
        }
    }
    return card
}
