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
    @Volatile internal var seen: Pair<Long, Set<String>>? = null
    private fun here(ctx: Context): Set<String> { val t = android.os.SystemClock.elapsedRealtime(); seen?.takeIf { t - it.first in 0..5_000L && it.second.isNotEmpty() }?.let { return it.second }; return Apps.kinds(ctx).keys.also { seen = t to it } }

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
    override fun onDeleted(ctx: Context, ids: IntArray) { super.onDeleted(ctx, ids); ids.forEach { Picks.forget(ctx, "folders", it) } }
    override fun onRestored(ctx: Context, oldIds: IntArray, newIds: IntArray) { super.onRestored(ctx, oldIds, newIds); Picks.restored(ctx, "folders", oldIds, newIds) }

    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 160, 170); val (cols, rows) = grid(sz); val all = Folders.all(ctx)
        val first = Picks.resolve(ctx, "folders", id, all.map { it.id }, Kit.ids(ctx, FoldersWidget::class.java))
        val shown = from(all, first, cols * rows).map { it to Folders.live(ctx, it) }; val spots = ArrayList<Spot>()
        val v = RemoteViews(ctx.packageName, R.layout.widget_star); v.removeAllViews(R.id.app_layer)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, shown, Folders.color(ctx), Folders.names(ctx), spots))
        spots.forEachIndexed { i, s ->
            val code = 300_000 + (id % 1000) * 64 + i; val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val go = when {
                s.pkg != null -> PendingIntent.getActivity(ctx, code, Intent(ctx, OpenApp::class.java).putExtra("pkg", s.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags)
                s.folder != null && s.open -> PendingIntent.getActivity(ctx, code, Intent(ctx, FolderWindow::class.java).putExtra("folder", s.folder.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK), flags)
                else -> Kit.openApp(ctx, code) { putExtra("ficha", "folders").putExtra("lookCopy", id) }
            }
            val desc = s.pkg?.let { Apps.label(ctx, it) } ?: s.folder?.takeIf { s.open }?.let { I18n.tr(ctx, "Abrir carpeta {}").replace("{}", it.name) } ?: I18n.tr(ctx, if (s.folder != null) "Elegir las apps" else "Crear una carpeta")
            v.tapAt(ctx, sz, s.rect, go, desc, 34f)
        }
        Kit.push(mgr, id, v)
    }

    /** Una zona que se toca: una app, la carpeta entera ([open]) o un lugar por llenar. */
    class Spot(val rect: RectF, val folder: Folder?, val pkg: String?, val open: Boolean)

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, FoldersWidget::class.java)
        /** Cuántas carpetas caben, a lo ancho y a lo alto. */
        fun grid(sz: Kit.Size) = (sz.wDp / 148).coerceIn(1, 4) to (sz.hDp / 150).coerceIn(1, 4)
        /** Desde la elegida y las que siguen, sin repetir. */
        fun from(all: List<Folder>, first: Int?, n: Int): List<Folder> { val i = all.indexOfFirst { it.id == first }.coerceAtLeast(0); return (all.drop(i) + all.take(i)).take(n) }

        fun draw(ctx: Context, sz: Kit.Size, folders: List<Pair<Folder, List<String>>>, color: Boolean, names: Boolean, spots: MutableList<Spot> = ArrayList()): Bitmap {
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
                spots += Spot(up(r), folder, null, apps.isNotEmpty())
                if (item == null || apps.isEmpty()) plus(gc, r, dp)
                else local.forEachIndexed { i, q ->
                    if (i == 3 && apps.size > 4) { few(ctx, gc, q, apps.drop(3).take(4), color, fp); spots += Spot(up(q), folder, null, true) }
                    else apps.getOrNull(i)?.let { p -> icon(ctx, gc, q, p, color, fp); spots += Spot(up(q), folder, p, false) }
                }
                c.drawBitmap(b, left, top, null); b.recycle()
                if (nh > 0) c.line(pen(ctx, ts, align = Paint.Align.CENTER), folder?.name ?: I18n.tr(ctx, "Nueva"), x0 + cw / 2, top + tt + ts * 0.86f, ts, cw - 12 * dp)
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

/** La carpeta abierta: una ventana de cristal con todas sus apps, sobre la pantalla de inicio. */
class FolderWindow : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val f = Folders.all(this).firstOrNull { it.id == intent?.getIntExtra("folder", 0) }; val apps = f?.let { Folders.live(this, it) }.orEmpty()
        if (f == null || apps.isEmpty()) { startActivity(Intent(this, MainActivity::class.java).putExtra("ficha", "folders").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)); finish(); return }
        val ui = Ui(this, Prefs.accent(this)); var blur = false
        if (Build.VERSION.SDK_INT >= 31 && windowManager.isCrossWindowBlurEnabled) { blur = true; window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND); window.attributes = window.attributes.apply { blurBehindRadius = 60 } }
        window.setLayout(-1, -1)
        val white = Color.WHITE; val color = Folders.color(this); val cols = if (apps.size <= 4) 2 else if (apps.size <= 9) 3 else 4
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; isClickable = true; setPadding(ui.dp(16), ui.dp(18), ui.dp(16), ui.dp(12))
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, if (blur) intArrayOf(0xB03A4666.toInt(), 0xB0202739.toInt()) else intArrayOf(0xF22F3A55.toInt(), 0xF21A2030.toInt()))
                .apply { cornerRadius = ui.dp(28).toFloat(); setStroke(ui.dp(1), 0x66FFFFFF) }
        }
        card.addView(ui.text(f.name, ui.condSemi, 24f, white).apply { gravity = Gravity.CENTER; if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ui.dp(12) })
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; val px = ui.dp(56)
        apps.chunked(cols).forEach { l -> body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            for (i in 0 until cols) { val p = l.getOrNull(i); if (p == null) { addView(View(context), LinearLayout.LayoutParams(0, 1, 1f)); continue }
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; isClickable = true; isFocusable = true; background = ui.rowBg(); setPadding(ui.dp(2), ui.dp(8), ui.dp(2), ui.dp(8)); contentDescription = Apps.label(context, p)
                    addView(ImageView(context).apply { val app = applicationContext; IconLoad.into(this, "$p|$px|$color") { if (color) Graphics.colorIcon(app, p, px) else Graphics.monoIcon(app, p, white, px) } }, LinearLayout.LayoutParams(px, px))
                    addView(ui.ellipsize(ui.text(Apps.label(context, p), ui.cond, 15f, white)).apply { gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(6) })
                    setOnClickListener { startActivity(Intent(context, OpenApp::class.java).putExtra("pkg", p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() }
                }, LinearLayout.LayoutParams(0, -2, 1f)) }
        }, LinearLayout.LayoutParams(-1, -2)) }
        card.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f).apply { if (apps.size <= cols * 4) { height = -2; weight = 0f } })
        card.addView(ui.text("Editar carpeta", ui.condSemi, 16f, white).apply { gravity = Gravity.CENTER; minHeight = ui.dp(48); isClickable = true; background = ui.rowBg()
            setOnClickListener { startActivity(Intent(context, MainActivity::class.java).putExtra("ficha", "folders").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)); finish() } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        val w = minOf(resources.displayMetrics.widthPixels - ui.dp(24) * 2, ui.dp(cols * 96 + 32)); val big = apps.size > cols * 4
        setContentView(FrameLayout(this).apply {
            contentDescription = I18n.tr(context, "Cerrar"); setOnClickListener { finish() }
            addView(card, FrameLayout.LayoutParams(w, if (big) (resources.displayMetrics.heightPixels * 0.72f).toInt() else -2, Gravity.CENTER))
        })
        if (savedInstanceState == null && Ui.motionOn(this)) card.apply { scaleX = 0.86f; scaleY = 0.86f; alpha = 0f; animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Tokens.Motion.FAST).start() }
    }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) finish() }
}

// ------------------------------------------------------------------ en la app

internal fun MainActivity.foldersPlate(): View {
    val a = this; val card = ui.plateCard(); val list = Folders.all(this); val cls = FoldersWidget::class.java
    fun done() = after(cls, "folders")
    fun pick(f: Folder) = AppPicker(a, ui, 0, 0, Folders.live(a, f), Folders.APPS, { l -> Folders.change(a, f.id) { it.copy(apps = l) }; done() }) {}.show()
    card.addView(ui.sectionTitle("Tus carpetas"))
    card.addView(ui.note(if (list.isEmpty()) "Crea la primera y elige sus apps." else "Las armamos según el tipo de cada app. Toca una para cambiarla: las cuatro primeras son las que más se ven."))
    list.forEachIndexed { i, f ->
        val live = Folders.live(this, f); val sub = if (live.isEmpty()) I18n.tr(a, "Sin apps") else if (live.size == 1) I18n.tr(a, "1 app") else I18n.tr(a, "{} apps").replace("{}", live.size.toString())
        card.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = ui.rowBg(); isClickable = true; minimumHeight = ui.dp(56); setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6)); contentDescription = "${f.name}, $sub"
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(ui.ellipsize(ui.text(f.name, ui.condSemi, 18f, Ui.HEAD))); addView(ui.text(sub, ui.cond, 15f, Ui.DIM)) }, LinearLayout.LayoutParams(0, -2, 1f))
            live.take(4).forEach { p -> addView(ImageView(a).apply { val app = a.applicationContext; val px = ui.dp(28); IconLoad.into(this, "$p|$px|true") { Graphics.colorIcon(app, p, px) } }, LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)).apply { marginStart = ui.dp(6) }) }
            setOnClickListener {
                val items = ArrayList<Pair<String, () -> Unit>>()
                items += "Elegir las apps" to { pick(f) }
                items += "Agregar a mi pantalla" to { Picks.expect(a, "folders", f.id); addWidget(cls); Unit }
                items += "Cambiar nombre" to { askName("Cambiar nombre", f.name, Folders.NAME_MAX) { t -> Folders.change(a, f.id) { it.copy(name = t) }; done() } }
                if (i > 0) items += "Subir" to { Folders.up(a, f.id); done() }
                items += "Borrar" to { ui.sheet(I18n.tr(a, "¿Borrar «{}»?").replace("{}", f.name), "Tus apps no se tocan: solo se borra la carpeta.", actions = listOf("Borrar" to { Folders.delete(a, f.id); done() })); Unit }
                ui.sheet(f.name, items = items.map { it.first }, onItem = { items[it].second() })
            }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    }
    card.addView((if (list.isEmpty()) ui.primary("Crear una carpeta") else ui.secondary("Crear una carpeta")).apply { setOnClickListener { askName("Nombre de la carpeta", "", Folders.NAME_MAX) { t ->
        val f = Folders.create(a, t); if (f == null) toast("Ya tienes 12 carpetas. Borra alguna para crear otra.") else { done(); pick(f) } } } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(12) })
    card.addView(ui.textButton("Armarlas de nuevo").apply { setOnClickListener { ui.sheet("¿Armar las carpetas de nuevo?", "Se reemplazan las que tienes por otras según el tipo de cada app.", actions = listOf("Armarlas" to { Folders.remake(a); done() })) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(4) })
    card.addView(ui.label("ÍCONOS"), LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(12); bottomMargin = ui.dp(6) })
    card.addView(ui.segmented(listOf(true to "A color", false to "Sin color"), Folders.color(this)) { Folders.setColor(a, it); done() })
    card.addView(switchRow("Mostrar los nombres", Folders.names(this)) { Folders.setNames(a, it); done() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    copiesRows(card, "folders", cls, list.map { it.id to it.name })
    return card
}
