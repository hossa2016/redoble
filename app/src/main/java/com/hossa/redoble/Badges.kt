package com.hossa.redoble

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.View
import android.widget.LinearLayout
import com.hossa.redoble.designsystem.R as DsR

/**
 * El globito de avisos sobre los íconos. De cada notificación solo se mira de qué app es, si cuenta y su número:
 * nunca el título ni el texto. Las cuentas viven en memoria; no se guardan ni salen del teléfono.
 */
object Badges {
    const val OFF = "off"; const val DOT = "dot"; const val NUM = "num"
    /** Los widgets con apps. */
    val KINDS = setOf("folders", "star", "drops", "apps", "full", "custom")
    @Volatile private var counts: Map<String, Int> = emptyMap()

    fun mode(ctx: Context): String = Prefs.p(ctx).getString("globos", OFF).takeIf { it == DOT || it == NUM } ?: OFF
    fun setMode(ctx: Context, m: String) { Prefs.p(ctx).edit().putString("globos", m).commit(); if (m == OFF) counts = emptyMap() else MediaListener.instance?.let { read(it) }; redraw(ctx) }
    /** Apps que el usuario no quiere ver con aviso. */
    fun muted(ctx: Context): Set<String> = Prefs.p(ctx).getStringSet("globosNo", null).orEmpty()
    fun setMuted(ctx: Context, l: Collection<String>) { Prefs.p(ctx).edit().putStringSet("globosNo", l.toSet()).commit(); redraw(ctx) }

    fun of(ctx: Context, pkg: String): Int = if (counts.isEmpty() || mode(ctx) == OFF || pkg in muted(ctx)) 0 else counts[pkg] ?: 0
    fun sum(ctx: Context, apps: List<String>): Int = if (counts.isEmpty()) 0 else apps.sumOf { of(ctx, it) }
    fun text(n: Int) = if (n > 99) "99+" else n.toString()
    /** «WhatsApp, 3 avisos», para quien usa lector de pantalla. */
    fun label(ctx: Context, name: String, n: Int) = if (n <= 0) name else name + ", " + if (n == 1) I18n.tr(ctx, "1 aviso") else I18n.tr(ctx, "{} avisos").replace("{}", n.toString())

    // ---- La cuenta

    class Note(val pkg: String, val group: String?, val summary: Boolean, val fixed: Boolean, val shows: Boolean, val number: Int)
    /** No cuentan los fijos (música, descargas) ni el resumen de un grupo que ya trae sus avisos. */
    internal fun count(l: List<Note>): Map<String, Int> {
        val kids = l.filter { !it.summary && it.group != null }.map { it.pkg to it.group }.toSet()
        return l.filter { !it.fixed && it.shows && !(it.summary && (it.pkg to it.group) in kids) }.groupBy { it.pkg }.mapValues { (_, n) -> n.sumOf { it.number.coerceIn(1, 999) }.coerceAtMost(999) }
    }
    private fun note(s: StatusBarNotification, rank: NotificationListenerService.RankingMap?): Note {
        val n = s.notification; val r = NotificationListenerService.Ranking(); val known = rank?.getRanking(s.key, r) == true
        return Note(s.packageName, s.groupKey, n.flags and Notification.FLAG_GROUP_SUMMARY != 0, !s.isClearable || n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0 || n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS, !known || r.canShowBadge(), n.number)
    }
    /** Vuelve a contar; dice si algo cambió. */
    private fun read(l: MediaListener): Boolean {
        val new = try { count(l.activeNotifications.orEmpty().map { note(it, l.currentRanking) }) } catch (e: Exception) { ErrorLog.quiet(e, "Badges"); return false }
        return set(new)
    }
    internal fun set(new: Map<String, Int>): Boolean { val change = new != counts; counts = new; return change }

    /** Llegó o se fue un aviso: varios seguidos se atienden una sola vez. */
    fun soon(l: MediaListener) { if (mode(l) != OFF) Draw.handler.let { h -> h.removeCallbacks(again); h.postDelayed(again, 900) } }
    private val again = Runnable { MediaListener.instance?.let { l -> if (mode(l) != OFF && read(l)) redraw(l) } }
    fun gone(ctx: Context) { if (set(emptyMap())) redraw(ctx) }

    private fun redraw(ctx: Context) {
        val app = ctx.applicationContext; KINDS.forEach { previewCache.remove(it) }
        Draw.coalesce(app, "globos") {
            listOf(FoldersWidget::class.java, StarAppsWidget::class.java, DropsDockWidget::class.java, CustomWidget::class.java).forEach { Kit.update(app, it) }
            val mgr = android.appwidget.AppWidgetManager.getInstance(app)
            mgr.getAppWidgetIds(android.content.ComponentName(app, AppsWidget::class.java)).forEach { try { Widgets.update(app, mgr, it, Widgets.APPS) } catch (e: Exception) { ErrorLog.quiet(e, "Badges.apps") } }
            mgr.getAppWidgetIds(android.content.ComponentName(app, RockWidget::class.java)).forEach { try { RockWidget.update(app, mgr, it) } catch (e: Exception) { ErrorLog.quiet(e, "Badges.full") } }
        }
    }

    // ---- El dibujo

    private const val RED = 0xFFE0322B.toInt()
    /** El globito de la app [pkg] en la esquina del ícono que ocupa [q]. */
    fun on(ctx: Context, c: Canvas, q: RectF, pkg: String, dp: Float) = at(ctx, c, q, of(ctx, pkg), dp)
    fun at(ctx: Context, c: Canvas, q: RectF, n: Int, dp: Float) {
        if (n <= 0) return
        val num = mode(ctx) == NUM; val r = if (num) (q.width() * 0.2f).coerceIn(7.5f * dp, 13 * dp) else (q.width() * 0.12f).coerceIn(4 * dp, 7 * dp)
        pill(ctx, c, q.right - r * 0.62f, q.top + r * 0.62f, r, if (num) text(n) else "")
    }
    /** Un círculo rojo con borde claro; con dos o más cifras se alarga hacia la izquierda. Devuelve su ancho. */
    fun pill(ctx: Context, c: Canvas, cx: Float, cy: Float, r: Float, t: String): Float {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG); tp.typeface = Kit.font(ctx, DsR.font.inter_semibold); tp.textSize = r * 1.3f; tp.color = Color.WHITE; tp.textAlign = Paint.Align.CENTER
        val w = pillWidth(tp, r, t); val b = RectF(cx + r - w, cy - r, cx + r, cy + r); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.argb(120, 0, 0, 0); p.maskFilter = android.graphics.BlurMaskFilter(r * 0.3f, android.graphics.BlurMaskFilter.Blur.NORMAL); c.drawRoundRect(b, r, r, p); p.maskFilter = null
        p.color = Color.WHITE; c.drawRoundRect(b, r, r, p); val e = maxOf(1f, r * 0.11f); b.inset(e, e); p.color = RED; c.drawRoundRect(b, r, r, p)
        if (t.isNotEmpty()) c.drawText(t, b.centerX(), cy + tp.textSize * 0.36f, tp); return w
    }
    private fun pillWidth(tp: Paint, r: Float, t: String) = if (t.length < 2) r * 2 else maxOf(r * 2, tp.measureText(t) + r * 0.95f)

    /** El ícono ya dibujado con su globito encima (para los widgets que ponen cada ícono por separado). */
    fun over(ctx: Context, b: Bitmap, pkg: String): Bitmap {
        val n = of(ctx, pkg); if (n <= 0) return b
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawBitmap(b, 0f, 0f, null)
        val num = mode(ctx) == NUM; val r = b.width * if (num) 0.27f else 0.16f; pill(ctx, c, b.width - r, r, r, if (num) text(n) else ""); return out
    }
    fun name(ctx: Context, pkg: String) = label(ctx, Apps.label(ctx, pkg), of(ctx, pkg))
}

/** «Avisos en los íconos»: número, punto o nada, y las apps que no lo llevan. */
internal fun MainActivity.badgesPlate(): View {
    val a = this; val card = ui.plateCard(); val mode = Badges.mode(this)
    card.addView(ui.sectionTitle("Avisos en los íconos"))
    card.addView(ui.segmented(listOf(Badges.OFF to "Apagado", Badges.DOT to "Punto", Badges.NUM to "Número"), mode) { Badges.setMode(a, it); if (it != Badges.OFF && !Player.enabled(a)) askNotificationAccess(ui); build() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    if (mode != Badges.OFF && !Player.enabled(this)) card.addView(ui.primary("Dar permiso").apply { setOnClickListener { askNotificationAccess(ui) } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(10) })
    if (mode != Badges.OFF) {
        val off = Badges.muted(this)
        card.addView(ui.actionRow("Apps sin aviso", R.drawable.ic_grid, if (off.isEmpty()) I18n.tr(a, "Ninguna") else off.size.toString()).apply { setOnClickListener {
            AppPicker(a, ui, 0, 0, off.toList(), 99, { l -> Badges.setMuted(a, l); build() }, heading = "Apps sin aviso" to "Marca las que no quieres ver con el globito rojo.") {}.show()
        } }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    }
    card.addView(ui.note("Cuenta los avisos pendientes en la barra de tu teléfono. No lee lo que dicen. Puede variar un poco del número que muestra tu inicio."), LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    return card
}
