package com.hossa.redoble

import com.hossa.redoble.designsystem.R as DsR

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.Rating
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import java.util.Calendar

// ====================================================================== Cartel · Próximo show

/** Próximo show: el que se escribió a mano o uno de la agenda («concierto», «festival»…). */
object Poster {
    class Show(val title: String, val place: String, val at: Long, val allDay: Boolean)

    private val GIG = Regex("\\b(concierto|festival|show|toque|gira|tour|en vivo|live|rock al parque|recital)\\b", RegexOption.IGNORE_CASE)

    @Volatile private var cached: Pair<Long, Show?>? = null
    /** Olvida la caché (al guardar o quitar un show). */
    fun forget() { cached = null }

    fun next(ctx: Context): Show? {
        cached?.let { (t, s) -> if (System.currentTimeMillis() - t < 5 * 60_000L) return s }
        return compute(ctx).also { cached = System.currentTimeMillis() to it }
    }

    private fun compute(ctx: Context): Show? {
        val today0 = startOfDay(System.currentTimeMillis())
        val manual = Prefs.posterAt(ctx).takeIf { it > 0 && startOfDay(it) >= today0 && Prefs.posterTitle(ctx).isNotBlank() }
            ?.let { Show(Prefs.posterTitle(ctx), Prefs.posterPlace(ctx), it, false) }
        val cal = if (Prefs.posterCalendar(ctx)) fromCalendar(ctx) else null
        return listOfNotNull(manual, cal).minByOrNull { it.at }
    }

    private fun fromCalendar(ctx: Context): Show? {
        if (!Extras.hasCalendar(ctx)) return null
        return try {
            val now = System.currentTimeMillis()
            val from = startOfDay(now)
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().let {
                android.content.ContentUris.appendId(it, from); android.content.ContentUris.appendId(it, now + 366L * 86_400_000L); it.build() }
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION),
                null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(0)?.trim().orEmpty()
                    if (title.isEmpty() || !GIG.containsMatchIn(title)) continue
                    val all = c.getInt(2) == 1
                    var b = c.getLong(1)
                    // Los de todo el día vienen en UTC: se pasan al día local
                    if (all) b = Calendar.getInstance().apply {
                        val u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = c.getLong(1) }
                        set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                    }.timeInMillis
                    if ((!all && b < now - 3 * 3_600_000L) || startOfDay(b) < from) continue
                    return Show(title, c.getString(3)?.trim().orEmpty(), b, all)
                }
                null
            }
        } catch (e: Exception) { null }
    }

    fun startOfDay(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun daysTo(t: Long): Int = Math.round((startOfDay(t) - startOfDay(System.currentTimeMillis())) / 86_400_000.0).toInt()

    fun countdown(ctx: Context, d: Int): String = when (d) {
        0 -> I18n.tr(ctx, "¡ES HOY!")
        1 -> I18n.tr(ctx, "ES MAÑANA")
        else -> I18n.tr(ctx, "FALTAN {} DÍAS").replace("{}", d.toString())
    }
}

class PosterWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 280, 130)
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas)
        val show = Poster.next(ctx)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, show))
        v.setContentDescription(R.id.canvas_img, show?.let { it.title + ", " + Poster.countdown(ctx, Poster.daysTo(it.at)) }
            ?: I18n.tr(ctx, "Elige tu próximo show"))
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 480) { putExtra("ficha", "poster") })
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, PosterWidget::class.java)

        /** Tarjeta con forma de entrada: muescas arriba y abajo y línea perforada. */
        private fun ticket(ctx: Context, th: Theme, w: Int, h: Int, cutX: Float): Pair<Bitmap, Canvas> {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val W = w.toFloat(); val H = h.toFloat()
            val r = minOf(W, H) * 0.09f
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Themes.widgetColor(ctx, th); alpha = 0xEE }
            c.drawRoundRect(RectF(0f, 0f, W, H), r, r, p)
            p.shader = LinearGradient(0f, 0f, W, H, ColorUtils.setAlphaComponent(th.accent(ctx), 34), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(0f, 0f, W, H), r, r, p); p.shader = null
            if (cutX > 0) {
                val nr = minOf(W, H) * 0.07f
                val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
                c.drawCircle(cutX, 0f, nr, clear); c.drawCircle(cutX, H, nr, clear)
                p.color = ColorUtils.setAlphaComponent(th.head, 70); p.strokeWidth = maxOf(1.5f, W / 300f); p.style = Paint.Style.STROKE
                p.pathEffect = DashPathEffect(floatArrayOf(p.strokeWidth * 3, p.strokeWidth * 3), 0f)
                c.drawLine(cutX, nr * 1.3f, cutX, H - nr * 1.3f, p)
            }
            return out to c
        }

        fun draw(ctx: Context, sz: Kit.Size, show: Poster.Show?): Bitmap {
            val th = Themes.widget(ctx); val spec = TextArt.spec(th.family)
            val accent = th.accent(ctx)
            val W = sz.w.toFloat(); val H = sz.h.toFloat()
            val compact = sz.wDp < 200
            val loc = I18n.locale(ctx)
            val t = Paint(Paint.ANTI_ALIAS_FLAG)
            val pad = minOf(W, H) * 0.1f
            if (show == null) {
                val (out, c) = ticket(ctx, th, sz.w, sz.h, if (compact) 0f else W * 0.28f)
                t.typeface = Kit.font(ctx, spec.title); t.color = accent; t.letterSpacing = 0.16f
                val x0 = if (compact) pad else W * 0.28f + pad
                Kit.fit(t, I18n.tr(ctx, "PRÓXIMO SHOW"), H * 0.11f, W - x0 - pad)
                c.drawText(I18n.tr(ctx, "PRÓXIMO SHOW"), x0, pad + t.textSize, t)
                t.typeface = Kit.font(ctx, spec.semi); t.color = th.head; t.letterSpacing = 0f
                val msg = I18n.tr(ctx, "Elige tu próximo show")
                // La letra depende también del ancho: en tamaños altos y angostos no se agranda tanto que corte la frase
                val lines = Kit.wrap(t.apply { textSize = minOf(H * 0.16f, (W - x0 - pad) * 0.15f) }, msg, W - x0 - pad, 3)
                lines.forEachIndexed { i, l -> c.drawText(l, x0, H * 0.48f + i * t.textSize * 1.15f, t) }
                t.typeface = Kit.font(ctx, spec.med); t.color = th.dim
                Kit.fit(t, I18n.tr(ctx, "Toca para ponerlo o usa tu agenda"), H * 0.09f, W - x0 - pad)
                c.drawText(I18n.tr(ctx, "Toca para ponerlo o usa tu agenda"), x0, H - pad, t)
                if (!compact) {
                    t.typeface = Kit.font(ctx, spec.time); t.color = ColorUtils.setAlphaComponent(th.head, 90); t.textAlign = Paint.Align.CENTER
                    Kit.fit(t, "?", H * 0.42f, W * 0.2f); c.drawText("?", W * 0.14f, H * 0.62f, t)
                }
                return out
            }
            val d = Poster.daysTo(show.at)
            val now = java.util.Date(show.at)
            if (compact) {
                val (out, c) = ticket(ctx, th, sz.w, sz.h, 0f)
                t.textAlign = Paint.Align.CENTER
                t.typeface = Kit.font(ctx, spec.title); t.color = accent; t.letterSpacing = 0.14f
                val head = if (d == 0) I18n.tr(ctx, "HOY") else I18n.tr(ctx, "FALTAN")
                Kit.fit(t, head, H * 0.12f, W - pad * 2); c.drawText(head, W / 2, pad + t.textSize, t)
                t.typeface = Kit.font(ctx, spec.time); t.color = th.head; t.letterSpacing = 0f
                val big = if (d == 0) "♪" else d.toString()
                Kit.fit(t, big, H * 0.42f, W - pad * 2); c.drawText(big, W / 2, H * 0.6f, t)
                t.typeface = Kit.font(ctx, spec.semi); t.color = th.dim
                val unit = if (d == 0) show.title else if (d == 1) I18n.tr(ctx, "DÍA") else I18n.tr(ctx, "DÍAS")
                Kit.fit(t, unit, H * 0.1f, W - pad * 2); c.drawText(Kit.ellipsize(t, unit, W - pad * 2), W / 2, H * 0.74f, t)
                if (d != 0) {
                    Kit.fit(t, show.title, H * 0.1f, W - pad * 2); t.color = th.head
                    c.drawText(Kit.ellipsize(t, show.title, W - pad * 2), W / 2, H - pad * 0.8f, t)
                }
                return out
            }
            val cut = W * 0.27f
            val (out, c) = ticket(ctx, th, sz.w, sz.h, cut)
            // Talón: día de la semana, número y mes
            t.textAlign = Paint.Align.CENTER
            t.typeface = Kit.font(ctx, spec.title); t.color = accent; t.letterSpacing = 0.1f
            val dow = java.text.SimpleDateFormat("EEE", loc).format(now).replace(".", "").uppercase(loc)
            Kit.fit(t, dow, H * 0.14f, cut - pad); c.drawText(dow, cut / 2, H * 0.27f, t)
            t.typeface = Kit.font(ctx, spec.time); t.color = th.head; t.letterSpacing = 0f
            val num = java.text.SimpleDateFormat("d", loc).format(now)
            Kit.fit(t, num, H * 0.42f, cut - pad); c.drawText(num, cut / 2, H * 0.66f, t)
            t.typeface = Kit.font(ctx, spec.title); t.color = th.head; t.letterSpacing = 0.12f
            val mon = java.text.SimpleDateFormat("MMM", loc).format(now).replace(".", "").uppercase(loc)
            Kit.fit(t, mon, H * 0.13f, cut - pad); c.drawText(mon, cut / 2, H * 0.84f, t)
            // Cuerpo
            t.textAlign = Paint.Align.LEFT
            val barcode = sz.wDp >= 300
            val x0 = cut + pad * 0.9f; val x1 = W - pad - (if (barcode) W * 0.07f else 0f)
            t.typeface = Kit.font(ctx, spec.title); t.color = accent; t.letterSpacing = 0.18f
            val label = I18n.tr(ctx, "PRÓXIMO SHOW")
            Kit.fit(t, label, H * 0.1f, x1 - x0); var y = pad + t.textSize
            c.drawText(label, x0, y, t)
            t.typeface = Kit.font(ctx, spec.title); t.color = th.head; t.letterSpacing = 0.01f
            t.textSize = minOf(H * 0.2f, (x1 - x0) * 0.2f)
            val title = if (spec.caps || th.family == "rock") show.title.uppercase(loc) else show.title
            var lines = Kit.wrap(t, title, x1 - x0, 2)
            if (lines.size == 2 && t.measureText(title) > (x1 - x0) * 2.2f) { t.textSize *= 0.8f; lines = Kit.wrap(t, title, x1 - x0, 2) }
            lines.forEach { l -> y += t.textSize * 1.05f; c.drawText(l, x0, y, t) }
            t.typeface = Kit.font(ctx, spec.med); t.color = th.dim; t.letterSpacing = 0.04f
            val time = if (show.allDay) "" else Kit.hm(ctx, show.at) + if (android.text.format.DateFormat.is24HourFormat(ctx)) "" else
                java.text.SimpleDateFormat(" a", loc).format(now).lowercase(loc)
            val sub = listOf(show.place, time).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotBlank()) {
                Kit.fit(t, sub, H * 0.095f, x1 - x0); y += t.textSize * 1.5f
                c.drawText(Kit.ellipsize(t, sub, x1 - x0), x0, y, t)
            }
            val cd = Poster.countdown(ctx, d)
            val ph = H * 0.17f
            val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Kit.font(ctx, spec.title); textSize = ph * 0.5f; letterSpacing = 0.08f }
            val pw = minOf(pt.measureText(cd) + ph * 1.2f, x1 - x0)
            Kit.pill(c, RectF(x0, H - pad - ph, x0 + pw, H - pad), cd, Kit.font(ctx, spec.title), accent, Kit.onAccent(accent), true, ph * 0.5f)
            if (barcode) {
                // Código de barras decorativo (sale del título: siempre el mismo para el mismo show)
                val rnd = java.util.Random(show.title.hashCode().toLong())
                val bx1 = W - pad * 0.8f; var bx = bx1 - W * 0.055f
                val p = Paint().apply { color = ColorUtils.setAlphaComponent(th.head, 150) }
                while (bx < bx1) { val bw = (1 + rnd.nextInt(3)) * W / 600f; c.drawRect(bx, H * 0.2f, bx + bw, H * 0.8f, p); bx += bw + (1 + rnd.nextInt(3)) * W / 700f }
            }
            return out
        }
    }
}

// ====================================================================== Pedalera

/** Lo que hacen los pedales y el temporizador (lo atiende el receptor privado). */
object NewActions {
    const val SHUFFLE = "com.hossa.redoble.PEDAL_SHUFFLE"
    const val REPEAT = "com.hossa.redoble.PEDAL_REPEAT"
    const val SLEEP = "com.hossa.redoble.PEDAL_SLEEP"
    const val BOOST = "com.hossa.redoble.PEDAL_BOOST"
    const val SLEEP_15 = "com.hossa.redoble.SLEEP_15"
    const val SLEEP_30 = "com.hossa.redoble.SLEEP_30"
    const val SLEEP_45 = "com.hossa.redoble.SLEEP_45"
    const val SLEEP_TICK = "com.hossa.redoble.SLEEP_TICK"
    const val BAND_NEXT = "com.hossa.redoble.BAND_NEXT"

    fun handle(ctx: Context, action: String?) {
        when (action) {
            SHUFFLE -> shuffle(ctx)
            REPEAT -> repeat(ctx)
            SLEEP -> if (SleepTimer.left(ctx) > 0) SleepTimer.cancel(ctx) else startSleep(ctx, 30)
            BOOST -> boost(ctx)
            SLEEP_15 -> startSleep(ctx, 15)
            SLEEP_30 -> startSleep(ctx, 30)
            SLEEP_45 -> startSleep(ctx, 45)
            SLEEP_TICK -> { if (SleepTimer.left(ctx) > 0) SleepTimer.armTick(ctx) }
            BAND_NEXT -> { Prefs.nextBand(ctx); Kit.update(ctx, BandWidget::class.java); return }
            else -> return
        }
        Kit.update(ctx, PedalWidget::class.java)
        Kit.update(ctx, SleepWidget::class.java)
        try { SmartWidget.updateAll(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "ShowWidgets:259") }
    }

    /** Tocar el mismo tiempo que ya corre lo apaga. */
    private fun startSleep(ctx: Context, m: Int) {
        if (SleepTimer.left(ctx) > 0 && Prefs.sleepTotal(ctx) == m) { SleepTimer.cancel(ctx); return }
        Prefs.setSleepTotal(ctx, m); SleepTimer.start(ctx, m)
    }

    private fun controller(ctx: Context): MediaController? = try { Player.controller(ctx) } catch (e: Exception) { null }

    /** Acción propia de la app de música cuyo nombre contenga alguna de esas palabras. */
    private fun custom(c: MediaController, words: List<String>): PlaybackState.CustomAction? =
        c.playbackState?.customActions?.firstOrNull { a ->
            val s = (a.action + " " + a.name).lowercase()
            words.any { s.contains(it) } && !Regex("dislike|down|unlike|no me gusta|negative").containsMatchIn(s)
        }

    private const val COMPAT = "android.support.v4.media.session.action."

    private fun shuffle(ctx: Context) {
        val on = !Prefs.pedalShuffle(ctx)
        controller(ctx)?.let { c ->
            try {
                val ca = custom(c, listOf("shuffle", "aleator", "random", "mezcl"))
                if (ca != null) c.transportControls.sendCustomAction(ca, null)
                else c.transportControls.sendCustomAction(COMPAT + "SET_SHUFFLE_MODE",
                    Bundle().apply { putInt(COMPAT + "ARGUMENT_SHUFFLE_MODE", if (on) 1 else 0) })
            } catch (e: Exception) { ErrorLog.quiet(e, "ShowWidgets:287") }
        }
        Prefs.setPedalShuffle(ctx, on)
    }

    private fun repeat(ctx: Context) {
        // Apagado → repetir todo → repetir una → apagado
        val next = when (Prefs.pedalRepeat(ctx)) { 0 -> 2; 2 -> 1; else -> 0 }
        controller(ctx)?.let { c ->
            try {
                val ca = custom(c, listOf("repeat", "repetir", "loop"))
                if (ca != null) c.transportControls.sendCustomAction(ca, null)
                else c.transportControls.sendCustomAction(COMPAT + "SET_REPEAT_MODE",
                    Bundle().apply { putInt(COMPAT + "ARGUMENT_REPEAT_MODE", next) })
            } catch (e: Exception) { ErrorLog.quiet(e, "ShowWidgets:301") }
        }
        Prefs.setPedalRepeat(ctx, next)
    }

    fun songKey(ctx: Context): String? = Player.nowTrack(ctx)?.let { "${it.first}|${it.second}" }
    fun isLiked(ctx: Context) = songKey(ctx)?.let { it in Prefs.liked(ctx) } ?: false

    private fun boost(ctx: Context) {
        val key = songKey(ctx) ?: return
        val l = Prefs.liked(ctx).toMutableList()
        if (key in l) { l.remove(key); Prefs.setLiked(ctx, l); return }
        l.add(0, key); Prefs.setLiked(ctx, l)
        // Además, el «me gusta» de la app de música si lo ofrece
        controller(ctx)?.let { c ->
            try {
                val acts = c.playbackState?.actions ?: 0L
                if (acts and PlaybackState.ACTION_SET_RATING != 0L) {
                    when (c.ratingType) {
                        Rating.RATING_HEART -> c.transportControls.setRating(Rating.newHeartRating(true))
                        Rating.RATING_THUMB_UP_DOWN -> c.transportControls.setRating(Rating.newThumbRating(true))
                        else -> custom(c, listOf("like", "thumb", "favorit", "heart", "gusta", "love"))?.let { c.transportControls.sendCustomAction(it, null) }
                    }
                } else custom(c, listOf("like", "thumb", "favorit", "heart", "gusta", "love"))?.let { c.transportControls.sendCustomAction(it, null) }
            } catch (e: Exception) { ErrorLog.quiet(e, "ShowWidgets:325") }
        }
    }
}

class PedalWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 280, 140)
        val top = sz.hDp >= 110
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas_hot)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, top))
        Kit.hot(v, if (top) Kit.action(ctx, 490, Player.ACTION_PLAY_PAUSE) else null, listOf(
            Kit.action(ctx, 491, NewActions.SHUFFLE), Kit.action(ctx, 492, NewActions.REPEAT),
            Kit.action(ctx, 493, NewActions.SLEEP), Kit.action(ctx, 494, NewActions.BOOST)))
        val names = listOf("Aleatorio", "Repetir", "Dormir en 30 minutos", "Me gusta").map { I18n.tr(ctx, it) }
        intArrayOf(R.id.hot0, R.id.hot1, R.id.hot2, R.id.hot3).forEachIndexed { i, h -> v.setContentDescription(h, names[i]) }
        v.setContentDescription(R.id.hot_top, I18n.tr(ctx, "Reproducir o pausar"))
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, PedalWidget::class.java)

        private class Look(val body: IntArray, val edge: Int, val ink: Int, val sub: Int, val led: Int)

        private fun look(ctx: Context, th: Theme): Look {
            fun c(s: String) = Color.parseColor(s)
            return when (th.family) {
                "cristal" -> Look(intArrayOf(c("#D5DDE2"), c("#7D8A93")), c("#E9EEF1"), c("#1A2227"), c("#3D4A52"), th.accent(ctx))
                "claro" -> Look(intArrayOf(c("#F1ECE3"), c("#D8D0C3")), c("#FFFFFF"), c("#1C1A17"), c("#5E584F"), c("#E5483D"))
                "neon" -> Look(intArrayOf(c("#15121F"), c("#0A0910")), th.accent2, c("#EFFFFF"), c("#9AA9B3"), th.accent(ctx))
                "lujo" -> Look(intArrayOf(c("#D9B76E"), c("#8C6B31")), c("#F2DCA8"), c("#1E170C"), c("#4A3A1E"), c("#FFE7A8"))
                else -> Look(intArrayOf(c("#221D19"), c("#100D0B")), c("#3F362F"), c("#EDE6DC"), c("#B5AA9F"), c("#FF3B30"))
            }
        }

        fun draw(ctx: Context, sz: Kit.Size, top: Boolean): Bitmap {
            val th = Themes.widget(ctx); val spec = TextArt.spec(th.family)
            val (out, c) = Kit.card(ctx, th, sz.w, sz.h)
            val W = sz.w.toFloat(); val H = sz.h.toFloat()
            val pad = minOf(W, H) * 0.07f
            val rowTop = if (top) H / 2f else 0f
            val t = Paint(Paint.ANTI_ALIAS_FLAG)
            if (top) {
                val track = Player.nowTrack(ctx)
                val playing = Player.playingNow(ctx)
                t.typeface = Kit.font(ctx, spec.title); t.color = th.accent(ctx); t.letterSpacing = 0.2f
                val label = I18n.tr(ctx, "PEDALERA")
                Kit.fit(t, label, H * 0.075f, W * 0.5f); c.drawText(label, pad * 1.4f, pad + t.textSize, t)
                val lh = t.textSize
                val btn = H * 0.13f; val bx = W - pad * 1.4f - btn; val by = (rowTop - btn) / 2f + lh * 0.3f
                // Botón play / pausa a la derecha
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = th.accent(ctx) }
                c.drawCircle(bx + btn / 2, by + btn / 2, btn / 2, p)
                p.color = Kit.onAccent(th.accent(ctx))
                if (playing) {
                    val bw = btn * 0.12f
                    c.drawRect(bx + btn * 0.36f - bw / 2, by + btn * 0.3f, bx + btn * 0.36f + bw / 2, by + btn * 0.7f, p)
                    c.drawRect(bx + btn * 0.64f - bw / 2, by + btn * 0.3f, bx + btn * 0.64f + bw / 2, by + btn * 0.7f, p)
                } else c.drawPath(Path().apply { moveTo(bx + btn * 0.4f, by + btn * 0.28f); lineTo(bx + btn * 0.74f, by + btn / 2); lineTo(bx + btn * 0.4f, by + btn * 0.72f); close() }, p)
                val tw = bx - pad * 2.4f
                t.typeface = Kit.font(ctx, spec.semi); t.color = th.head; t.letterSpacing = 0f; t.textSize = H * 0.12f
                val title = track?.first ?: I18n.tr(ctx, "Nada sonando")
                Kit.fit(t, title, H * 0.12f, tw, H * 0.09f)
                c.drawText(Kit.ellipsize(t, title, tw), pad * 1.4f, rowTop * 0.62f + lh * 0.3f, t)
                t.typeface = Kit.font(ctx, spec.med); t.color = th.dim; t.textSize = H * 0.08f
                val sub = track?.second ?: I18n.tr(ctx, "Pon música y pisa un pedal")
                c.drawText(Kit.ellipsize(t, sub, tw), pad * 1.4f, rowTop * 0.62f + lh * 0.3f + t.textSize * 1.4f, t)
            }
            // Pedales
            val lk = look(ctx, th)
            val sleepLeft = SleepTimer.left(ctx)
            val rep = Prefs.pedalRepeat(ctx)
            val pedals = listOf(
                Triple("DIST", I18n.tr(ctx, "ALEATORIO"), Prefs.pedalShuffle(ctx)),
                Triple("DELAY", if (rep == 1) I18n.tr(ctx, "REPETIR 1") else I18n.tr(ctx, "REPETIR"), rep != 0),
                Triple("REVERB", if (sleepLeft > 0) "$sleepLeft MIN" else I18n.tr(ctx, "DORMIR 30′"), sleepLeft > 0),
                Triple("BOOST", I18n.tr(ctx, "ME GUSTA"), NewActions.isLiked(ctx)))
            val cw = W / 4f
            pedals.forEachIndexed { i, (name, sub, on) ->
                val r = RectF(i * cw + pad * 0.6f, rowTop + (if (top) pad * 0.2f else pad), (i + 1) * cw - pad * 0.6f, H - pad)
                pedal(ctx, c, r, lk, name, sub, on, spec)
            }
            return out
        }

        private fun pedal(ctx: Context, c: Canvas, r: RectF, lk: Look, name: String, sub: String, on: Boolean, spec: TextArt.Spec) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val rad = minOf(r.width(), r.height()) * 0.12f
            // Sombra
            p.color = Color.argb(70, 0, 0, 0)
            c.drawRoundRect(RectF(r.left, r.top + r.height() * 0.03f, r.right, r.bottom + r.height() * 0.03f), rad, rad, p)
            p.shader = LinearGradient(0f, r.top, 0f, r.bottom, lk.body[0], lk.body[1], Shader.TileMode.CLAMP)
            c.drawRoundRect(r, rad, rad, p); p.shader = null
            p.style = Paint.Style.STROKE; p.strokeWidth = maxOf(1f, r.width() / 60f); p.color = lk.edge
            c.drawRoundRect(RectF(r.left + p.strokeWidth, r.top + p.strokeWidth, r.right - p.strokeWidth, r.bottom - p.strokeWidth), rad, rad, p)
            p.style = Paint.Style.FILL
            val cx = r.centerX()
            val u = minOf(r.width(), r.height())
            // LED
            val ledY = r.top + r.height() * 0.13f; val ledR = u * 0.055f
            if (on) {
                p.shader = RadialGradient(cx, ledY, ledR * 4f, ColorUtils.setAlphaComponent(lk.led, 150), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                c.drawCircle(cx, ledY, ledR * 4f, p); p.shader = null
                p.color = lk.led
            } else p.color = ColorUtils.blendARGB(lk.led, Color.BLACK, 0.7f)
            c.drawCircle(cx, ledY, ledR, p)
            // Perillas (si hay espacio)
            if (r.height() > r.width() * 1.05f) {
                p.color = ColorUtils.blendARGB(lk.body[1], Color.BLACK, 0.35f)
                val kr = u * 0.09f; val ky = r.top + r.height() * 0.13f
                c.drawCircle(r.left + r.width() * 0.22f, ky, kr, p); c.drawCircle(r.right - r.width() * 0.22f, ky, kr, p)
                p.color = lk.edge; p.strokeWidth = kr * 0.25f; p.style = Paint.Style.STROKE
                c.drawLine(r.left + r.width() * 0.22f, ky, r.left + r.width() * 0.22f, ky - kr * 0.8f, p)
                c.drawLine(r.right - r.width() * 0.22f, ky, r.right - r.width() * 0.22f + kr * 0.6f, ky - kr * 0.55f, p)
                p.style = Paint.Style.FILL
            }
            // Nombre
            val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Kit.font(ctx, DsR.font.anton_regular); color = lk.ink; letterSpacing = 0.06f }
            Kit.fit(t, name, r.height() * 0.16f, r.width() * 0.82f)
            val ny = r.top + r.height() * 0.42f
            c.drawText(name, cx, ny, t)
            t.typeface = Kit.font(ctx, spec.semi); t.color = lk.sub; t.letterSpacing = 0.04f
            Kit.fit(t, sub, r.height() * 0.085f, r.width() * 0.86f)
            c.drawText(sub, cx, ny + t.textSize * 1.35f, t)
            // Pulsador
            val fy = r.bottom - r.height() * 0.2f; val fr = u * 0.17f
            p.shader = RadialGradient(cx - fr * 0.3f, fy - fr * 0.3f, fr * 1.3f, Color.parseColor("#F4F4F4"), Color.parseColor("#6B6B6B"), Shader.TileMode.CLAMP)
            c.drawCircle(cx, fy, fr, p); p.shader = null
            p.color = Color.argb(90, 0, 0, 0); p.style = Paint.Style.STROKE; p.strokeWidth = fr * 0.12f
            c.drawCircle(cx, fy, fr * 0.72f, p)
        }
    }
}

// ====================================================================== Para dormir

class SleepWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 180, 180)
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas_hot2)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz))
        Kit.hot(v, Kit.action(ctx, 500, NewActions.SLEEP), listOf(
            Kit.action(ctx, 501, NewActions.SLEEP_15), Kit.action(ctx, 502, NewActions.SLEEP_30), Kit.action(ctx, 503, NewActions.SLEEP_45)))
        val left = SleepTimer.left(ctx)
        v.setContentDescription(R.id.hot_top, if (left > 0) I18n.tr(ctx, "Faltan {} min. Toca para cancelar").replace("{}", left.toString())
            else I18n.tr(ctx, "Dormir en 30 minutos"))
        listOf(15, 30, 45).forEachIndexed { i, m -> v.setContentDescription(intArrayOf(R.id.hot0, R.id.hot1, R.id.hot2)[i], "$m min") }
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, SleepWidget::class.java)

        fun draw(ctx: Context, sz: Kit.Size): Bitmap {
            val th = Themes.widget(ctx); val spec = TextArt.spec(th.family)
            val accent = th.accent(ctx)
            val (out, c) = Kit.card(ctx, th, sz.w, sz.h)
            val W = sz.w.toFloat(); val H = sz.h.toFloat()
            val topH = H * 2f / 3f
            val left = SleepTimer.left(ctx); val total = Prefs.sleepTotal(ctx).coerceAtLeast(1)
            val cx = W / 2f; val cy = topH * 0.55f
            val rr = minOf(W * 0.36f, topH * 0.42f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = rr * 0.07f; strokeCap = Paint.Cap.ROUND }
            p.color = ColorUtils.setAlphaComponent(th.head, 40)
            c.drawCircle(cx, cy, rr, p)
            if (left > 0) {
                p.color = accent
                val sweep = 360f * left / total.coerceAtLeast(left)
                c.drawArc(RectF(cx - rr, cy - rr, cx + rr, cy + rr), -90f, -sweep, false, p)
                // Bolita al final del anillo
                val ang = Math.toRadians((-90.0 - sweep))
                p.style = Paint.Style.FILL; p.color = Color.parseColor("#FFF1D6")
                c.drawCircle(cx + rr * Math.cos(ang).toFloat(), cy + rr * Math.sin(ang).toFloat(), p.strokeWidth * 0.9f, p)
            }
            // Luna creciente
            val mr = rr * 0.17f; val my = cy - rr * 0.48f
            val layer = c.saveLayer(cx - mr * 2, my - mr * 2, cx + mr * 2, my + mr * 2, null)
            val m = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5D9A8") }
            c.drawCircle(cx, my, mr, m)
            m.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            c.drawCircle(cx + mr * 0.45f, my - mr * 0.3f, mr * 0.85f, m)
            c.restoreToCount(layer)
            val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
            t.typeface = Kit.font(ctx, spec.time); t.color = th.head
            val big = if (left > 0) "$left" else "Zz"
            Kit.fit(t, big, rr * 0.62f, rr * 1.3f); c.drawText(big, cx, cy + t.textSize * 0.32f, t)
            t.typeface = Kit.font(ctx, spec.med); t.color = th.dim
            val sub = if (left > 0) I18n.tr(ctx, "min para dormir") else I18n.tr(ctx, "música hasta dormir")
            Kit.fit(t, sub, rr * 0.2f, rr * 1.5f); c.drawText(sub, cx, cy + rr * 0.5f, t)
            // Botones 15′ 30′ 45′
            val cw = W / 3f; val ph = (H - topH) * 0.5f
            listOf(15, 30, 45).forEachIndexed { i, mm ->
                val sel = left > 0 && total == mm
                val r = RectF(i * cw + cw * 0.12f, topH + (H - topH - ph) / 2f - H * 0.02f, (i + 1) * cw - cw * 0.12f, topH + (H - topH + ph) / 2f - H * 0.02f)
                Kit.pill(c, r, "$mm′", Kit.font(ctx, spec.semi), if (sel) accent else th.head, if (sel) Kit.onAccent(accent) else th.head, sel, ph * 0.5f)
            }
            return out
        }
    }
}

/** Avance del anillo de Para dormir: una alarma (no exacta, no despierta) cada minuto mientras corre. */
fun SleepTimer.armTick(ctx: Context) {
    try {
        if (!Kit.placed(ctx, SleepWidget::class.java) && !Kit.placed(ctx, PedalWidget::class.java) && !SmartWidget.placed(ctx)) return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(ctx, 78, RockWidget.internal(ctx, NewActions.SLEEP_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.setWindow(AlarmManager.RTC, System.currentTimeMillis() + 60_000L, 10_000L, pi)
    } catch (e: Exception) { ErrorLog.quiet(e, "ShowWidgets:535") }
}

// ====================================================================== Hora dorada

class GoldenWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 280, 130)
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas)
        val (bmp, desc) = draw(ctx, sz)
        v.setImageViewBitmap(R.id.canvas_img, bmp)
        v.setContentDescription(R.id.canvas_img, desc)
        v.setOnClickPendingIntent(R.id.canvas_root, Kit.openApp(ctx, 510) { putExtra("ficha", "golden") })
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, GoldenWidget::class.java)

        fun draw(ctx: Context, sz: Kit.Size): Pair<Bitmap, String> {
            val th = Themes.widget(ctx); val spec = TextArt.spec(th.family)
            val (out, c) = Kit.card(ctx, th, sz.w, sz.h)
            val W = sz.w.toFloat(); val H = sz.h.toFloat()
            val pad = minOf(W, H) * 0.1f
            val (rise, set) = Prefs.sunTimes(ctx)
            val t = Paint(Paint.ANTI_ALIAS_FLAG)
            val cool = Color.parseColor("#4FD8F0"); val warm = Color.parseColor("#F2B66B")
            if (rise.isBlank() || set.isBlank()) {
                t.typeface = Kit.font(ctx, spec.semi); t.color = th.head; t.textAlign = Paint.Align.CENTER
                val msg = I18n.tr(ctx, "Elige tu ciudad en Prisma para ver el sol")
                Kit.fit(t, msg, H * 0.12f, W - pad * 2); c.drawText(msg, W / 2, H / 2, t)
                return out to msg
            }
            val toRise = WeatherPhrase.minutesTo(rise); val toSet = WeatherPhrase.minutesTo(set)
            val day = toRise <= 0 && toSet > 0
            // Encabezado
            t.typeface = Kit.font(ctx, spec.title); t.letterSpacing = 0.18f; t.color = if (day) warm else cool
            val head = I18n.tr(ctx, if (day) "ATARDECER" else "AMANECER")
            Kit.fit(t, head, H * 0.085f, W * 0.5f); c.drawText(head, pad * 1.2f, pad + t.textSize, t)
            t.color = th.dim; t.textAlign = Paint.Align.RIGHT; t.letterSpacing = 0.18f
            val city = Prefs.city(ctx).substringBefore(",").trim().uppercase(I18n.locale(ctx))
            Kit.fit(t, city, H * 0.085f, W * 0.45f); c.drawText(Kit.ellipsize(t, city, W * 0.45f), W - pad * 1.2f, pad + t.textSize, t)
            // Arco del sol
            val base = H * 0.74f
            val ax0 = pad * 1.6f; val ax1 = W - pad * 1.6f
            val arc = RectF(ax0, H * 0.28f, ax1, base + (base - H * 0.28f))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(2f, H * 0.022f); strokeCap = Paint.Cap.ROUND }
            val riseM = minutesOf(rise); val setM = minutesOf(set)
            val nowM = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
            val f = ((nowM - riseM).toFloat() / (setM - riseM).coerceAtLeast(1)).coerceIn(0f, 1f)
            p.shader = LinearGradient(ax0, 0f, ax1, 0f, intArrayOf(cool, ColorUtils.blendARGB(cool, warm, 0.5f), warm), null, Shader.TileMode.CLAMP)
            p.alpha = 60; c.drawArc(arc, 180f, 180f, false, p)
            p.alpha = 255; if (f > 0f) c.drawArc(arc, 180f, 180f * f, false, p)
            p.shader = null
            p.color = ColorUtils.setAlphaComponent(th.head, 60); p.strokeWidth = maxOf(1f, H * 0.008f)
            c.drawLine(pad, base, W - pad, base, p)
            val ang = Math.toRadians(180.0 + 180.0 * f)
            val sx = arc.centerX() + arc.width() / 2 * Math.cos(ang).toFloat()
            val sy = arc.centerY() + arc.height() / 2 * Math.sin(ang).toFloat()
            val sr = H * 0.055f
            val sp = Paint(Paint.ANTI_ALIAS_FLAG)
            sp.shader = RadialGradient(sx, sy, sr * 3, ColorUtils.setAlphaComponent(warm, 130), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawCircle(sx, sy, sr * 3, sp); sp.shader = null
            sp.color = if (day) Color.parseColor("#FFF1D6") else ColorUtils.setAlphaComponent(Color.parseColor("#FFF1D6"), 120)
            c.drawCircle(sx, sy, sr, sp)
            // Cifra central
            val mins = if (day) toSet else if (toRise > 0) toRise else toRise + 1440
            val big = Kit.dur(ctx, mins).uppercase(I18n.locale(ctx))
            t.textAlign = Paint.Align.CENTER; t.letterSpacing = 0f; t.color = th.head; t.typeface = Kit.font(ctx, spec.title)
            Kit.fit(t, big, H * 0.2f, arc.width() * 0.6f); c.drawText(big, W / 2, H * 0.55f, t)
            t.typeface = Kit.font(ctx, spec.med); t.color = th.dim
            val gold = toSet - 60
            val sub = when {
                !day -> I18n.tr(ctx, "para el amanecer")
                gold > 0 -> I18n.tr(ctx, "de luz · hora dorada en {}").replace("{}", Kit.dur(ctx, gold))
                else -> I18n.tr(ctx, "de luz · ¡hora dorada ahora!")
            }
            Kit.fit(t, sub, H * 0.085f, arc.width() * 0.7f); c.drawText(sub, W / 2, H * 0.55f + t.textSize * 1.45f, t)
            // Horas abajo
            t.typeface = Kit.font(ctx, spec.semi); t.color = th.head; t.textSize = H * 0.1f
            t.textAlign = Paint.Align.LEFT; c.drawText(rise, pad * 1.2f, H - pad * 0.9f, t)
            t.textAlign = Paint.Align.RIGHT; c.drawText(set, W - pad * 1.2f, H - pad * 0.9f, t)
            return out to "$head: $big. " + sub
        }

        private fun minutesOf(hhmm: String): Int {
            val p = hhmm.split(":"); return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.take(2)?.toIntOrNull() ?: 0)
        }
    }
}

// ====================================================================== Banda del día

/** Bandas para descubrir (assets/bandas.tsv: nombre · género · de dónde · afín a). */
object Bands {
    class Band(val name: String, val genre: String, val from: String, val like: String)
    @Volatile private var cache: List<Band>? = null

    fun all(ctx: Context): List<Band> = cache ?: try {
        ctx.assets.open("bandas.tsv").bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { l -> l.split('\t').takeIf { it.size >= 4 }?.let { Band(it[0], it[1], it[2], it[3]) } }
    } catch (e: Exception) { emptyList() }.also { cache = it }

    /** La de hoy: primero las afines a lo que más escuchas; «Otra» avanza en la lista. */
    fun today(ctx: Context): Band? {
        val list = all(ctx); if (list.isEmpty()) return null
        val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val skip = Prefs.bandSkip(ctx)
        val tops = try { (TourLog.topArtists(ctx, false) + TourLog.topArtists(ctx, true)).map { it.lowercase() }.toSet() } catch (e: Exception) { emptySet() }
        val near = list.filter { b -> tops.any { tp -> b.like.lowercase().split(",").any { it.trim() == tp } } }
        if (near.isNotEmpty() && skip == 0) return near[day % near.size]
        return list[(day * 7 + skip) % list.size]
    }

    /** Intención para escucharla: búsqueda en la app de música (si la entiende) o en YouTube Music. */
    fun listen(ctx: Context, b: Band): Intent {
        val q = b.name
        val search = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(android.app.SearchManager.QUERY, q)
            .putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/artist")
            .putExtra(android.provider.MediaStore.EXTRA_MEDIA_ARTIST, q)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pm = ctx.packageManager
        val mine = Intent(search).setPackage(Prefs.musicApp(ctx))
        if (mine.resolveActivity(pm) != null) return mine
        val yt = Intent(search).setPackage("com.google.android.apps.youtube.music")
        if (yt.resolveActivity(pm) != null) return yt
        return Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://music.youtube.com/search?q=" + java.net.URLEncoder.encode(q, "UTF-8")))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

class BandWidget : CanvasWidget() {
    override fun render(ctx: Context, mgr: AppWidgetManager, id: Int) {
        val sz = Kit.size(ctx, mgr, id, 280, 150)
        val v = RemoteViews(ctx.packageName, R.layout.widget_canvas_hot2)
        val b = Bands.today(ctx)
        v.setImageViewBitmap(R.id.canvas_img, draw(ctx, sz, b))
        val listen = b?.let { PendingIntent.getActivity(ctx, 521, Bands.listen(ctx, it), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        Kit.hot(v, Kit.openApp(ctx, 520) { putExtra("ficha", "band") }, listOf(listen, Kit.action(ctx, 522, NewActions.BAND_NEXT)))
        v.setContentDescription(R.id.hot_top, b?.let { I18n.tr(ctx, "Banda del día") + ": " + it.name + ", " + it.genre } ?: "")
        v.setContentDescription(R.id.hot0, I18n.tr(ctx, "Escuchar"))
        v.setContentDescription(R.id.hot1, I18n.tr(ctx, "Otra banda"))
        Kit.push(mgr, id, v)
    }

    companion object {
        fun updateAll(ctx: Context) = Kit.update(ctx, BandWidget::class.java)

        fun draw(ctx: Context, sz: Kit.Size, b: Bands.Band?): Bitmap {
            val th = Themes.widget(ctx); val spec = TextArt.spec(th.family)
            val accent = th.accent(ctx)
            val (out, c) = Kit.card(ctx, th, sz.w, sz.h)
            val W = sz.w.toFloat(); val H = sz.h.toFloat()
            val topH = H * 2f / 3f
            val pad = minOf(W, H) * 0.09f
            val t = Paint(Paint.ANTI_ALIAS_FLAG)
            if (b == null) return out
            // Disco con iniciales (portada generada)
            val dr = minOf(topH * 0.36f, W * 0.15f)
            val dx = W - pad - dr; val dy = topH / 2f + pad * 0.2f
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val hue = (b.name.hashCode() and 0xFFFF) % 360
            val col = Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.55f, 0.75f))
            p.shader = LinearGradient(dx - dr, dy - dr, dx + dr, dy + dr, accent, col, Shader.TileMode.CLAMP)
            c.drawCircle(dx, dy, dr, p); p.shader = null
            p.color = Color.argb(60, 0, 0, 0); p.style = Paint.Style.STROKE; p.strokeWidth = dr * 0.03f
            var rr = dr * 0.9f; while (rr > dr * 0.42f) { c.drawCircle(dx, dy, rr, p); rr -= dr * 0.09f }
            p.style = Paint.Style.FILL; p.color = Color.argb(200, 12, 10, 9); c.drawCircle(dx, dy, dr * 0.32f, p)
            val ini = b.name.split(" ").filter { it.isNotEmpty() && it[0].isLetterOrDigit() }.take(2).joinToString("") { it.take(1) }.uppercase()
            t.typeface = Kit.font(ctx, DsR.font.anton_regular); t.color = Color.WHITE; t.textAlign = Paint.Align.CENTER
            Kit.fit(t, ini, dr * 0.34f, dr * 0.5f); c.drawText(ini, dx, dy + t.textSize * 0.36f, t)
            // Textos
            val tw = dx - dr - pad * 1.6f
            t.textAlign = Paint.Align.LEFT
            t.typeface = Kit.font(ctx, spec.title); t.color = accent; t.letterSpacing = 0.18f
            val label = I18n.tr(ctx, "BANDA DEL DÍA")
            Kit.fit(t, label, H * 0.07f, tw); var y = pad + t.textSize; c.drawText(label, pad * 1.3f, y, t)
            t.typeface = Kit.font(ctx, spec.title); t.color = th.head; t.letterSpacing = 0f
            val name = if (th.family == "rock" || spec.caps) b.name.uppercase(I18n.locale(ctx)) else b.name
            Kit.fit(t, name, H * 0.16f, tw, H * 0.1f)
            y += t.textSize * 1.15f; c.drawText(Kit.ellipsize(t, name, tw), pad * 1.3f, y, t)
            t.typeface = Kit.font(ctx, spec.med); t.color = th.dim; t.textSize = H * 0.075f
            y += t.textSize * 1.5f; c.drawText(Kit.ellipsize(t, I18n.tr(ctx, b.genre) + " · " + b.from, tw), pad * 1.3f, y, t)
            t.color = th.head
            val why = I18n.tr(ctx, "Si te gusta {}").replace("{}", b.like.split(",").first().trim())
            y += t.textSize * 1.45f; if (y < topH) c.drawText(Kit.ellipsize(t, why, tw), pad * 1.3f, y, t)
            // Botones
            val bh = (H - topH) * 0.56f; val by = topH + (H - topH - bh) / 2f
            Kit.pill(c, RectF(pad, by, W / 2 - pad * 0.4f, by + bh), "▶  " + I18n.tr(ctx, "Escuchar"), Kit.font(ctx, spec.semi), accent, Kit.onAccent(accent), true, bh * 0.42f)
            Kit.pill(c, RectF(W / 2 + pad * 0.4f, by, W - pad, by + bh), I18n.tr(ctx, "Otra"), Kit.font(ctx, spec.semi), th.head, th.head, false, bh * 0.42f)
            return out
        }
    }
}
