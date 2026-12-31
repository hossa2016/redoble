package com.hossa.redoble

import android.app.PendingIntent
import android.content.ComponentName
import android.os.Build
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils

/** Widget Completo: la sección de accesos a apps (una o dos filas). El resto está en [RockWidget]. */
internal object FullApps {
    private fun vis(b: Boolean) = if (b) View.VISIBLE else View.GONE

    // Lugares en el orden en que se ven: fila 1 = 0,1,2,(6) · fila 2 = 3,4,5,(7).
    // Con 3 por fila, los lugares 6 y 7 se ocultan y los demás se reparten el ancho.
    private val ORDER3 = intArrayOf(0, 1, 2, 3, 4, 5)
    private val ORDER4 = intArrayOf(0, 1, 2, 6, 3, 4, 5, 7)
    val PADS = intArrayOf(R.id.pad0, R.id.pad1, R.id.pad2, R.id.pad3, R.id.pad4, R.id.pad5, R.id.pad6, R.id.pad7)
    private val NUMS = intArrayOf(R.id.num0, R.id.num1, R.id.num2, R.id.num3, R.id.num4, R.id.num5, R.id.num6, R.id.num7)
    private val ICONS = intArrayOf(R.id.icon0, R.id.icon1, R.id.icon2, R.id.icon3, R.id.icon4, R.id.icon5, R.id.icon6, R.id.icon7)
    private val LABEL_BMPS = intArrayOf(R.id.label0_bmp, R.id.label1_bmp, R.id.label2_bmp, R.id.label3_bmp, R.id.label4_bmp, R.id.label5_bmp, R.id.label6_bmp, R.id.label7_bmp)
    val LABELS = intArrayOf(R.id.label0, R.id.label1, R.id.label2, R.id.label3, R.id.label4, R.id.label5, R.id.label6, R.id.label7)

    /** Accesos a apps (una o dos filas según la distribución y la música). */
    fun section(ctx: Context, v: RemoteViews, th: Theme, W: Int, playing: Boolean, fonts: Boolean, hDp: Int = 0) {
        val accent = th.accent(ctx)
        val rock = th.family == "rock"
        val S = TextArt.spec(th.family)
        val dens = ctx.resources.displayMetrics.density


        // Apps: cuántas mostrar según la distribución (con música, solo una fila)
        val perRow = Prefs.perRow(ctx)
        val order = if (perRow == 4) ORDER4 else ORDER3
        val wanted = Prefs.appRows(ctx) * perRow
        // En "Completo", con música se deja una sola fila para dar espacio al
        // reproductor. Si el usuario eligió el número a mano, se respeta.
        // Con el reproductor grande tampoco caben dos filas: se cortaban sus botones.
        val auto = Prefs.preset(ctx) == "completo" || Prefs.playerLarge(ctx)
        // Con música o en un Completo bajito (menos de 330 dp), una sola fila
        val maxApps = if ((auto && playing || hDp in 1..329) && wanted > perRow) perRow else wanted
        val pm = ctx.packageManager
        val showNums = false  // los números 01/02/03 se leían poco y no aportaban
        val numColor = ColorUtils.setAlphaComponent(if (rock) accent else th.accent2, if (rock) 0x99 else 0xCC)
        val ak = Prefs.partScale(ctx, "apps")
        val aInk = Prefs.partColor(ctx, "apps")
        val aFont = Prefs.partFont(ctx, "apps")
        val aS = if (aFont == "tema") S else TextArt.specFor(th.family, aFont)
        val iconColor = aInk.takeIf { it != 0 } ?: when (th.family) { "neon" -> accent; "lujo" -> th.head; else -> th.head }
        // Una sola consulta por app (antes se hacían dos)
        val launches = HashMap<Int, Intent>()
        for (s in 0 until Prefs.usedSlots(ctx)) {
            val a = Prefs.app(ctx, s)
            if (a.isNotBlank()) pm.getLaunchIntentForPackage(a)?.let { launches[s] = it }
        }
        val filled = (0 until Prefs.usedSlots(ctx)).filter { it in launches }.take(maxApps)
        // Con 3 por fila, el cuarto lugar de cada fila desaparece (no ocupa espacio)
        if (perRow == 3) { v.setViewVisibility(PADS[6], View.GONE); v.setViewVisibility(PADS[7], View.GONE) }
        // Todos los nombres del mismo tamaño: si uno largo tiene que achicarse, los demás también
        val labelMax = W / perRow - (10 * dens).toInt()
        val labelCaps = th.family == "neon" || th.family == "lujo"
        val labelSp = TextArt.commonSize(ctx, filled.map { Prefs.displayName(ctx, it) }, aS.label,
            (if (perRow == 4) S.lsize * 0.86f else S.lsize) * ak, S.lls, labelCaps, S.shadow, maxWidthPx = labelMax)
        for (pos in order.indices) {
            val i = order[pos]
            val slot = filled.getOrNull(pos)
            val pkg = slot?.let { Prefs.app(ctx, it) }
            if (slot == null || pkg == null) {
                v.setViewVisibility(PADS[i], if (filled.size in 1..perRow && pos < perRow) View.GONE else View.INVISIBLE)
                continue
            }
            v.setViewVisibility(PADS[i], View.VISIBLE)
            v.setTextViewText(NUMS[i], String.format(java.util.Locale.ROOT, "%02d", i + 1))
            v.setTextColor(NUMS[i], numColor)
            v.setViewVisibility(NUMS[i], vis(showNums))
            val name = Prefs.displayName(ctx, slot)
            v.setTextViewText(LABELS[i], name)
            if (aInk != 0) v.setTextColor(LABELS[i], aInk)
            if (ak != 1f) v.setTextViewTextSize(LABELS[i], TypedValue.COMPLEX_UNIT_SP, labelSp)
            RockWidget.twin(v, LABELS[i], LABEL_BMPS[i], true, fonts || aFont != "tema", name) {
                // Con 4 por fila, letra un poco menor para todas (así se ven parejas)
                TextArt.render(ctx, name, aS.label, labelSp, aInk.takeIf { it != 0 } ?: th.head, S.lls,
                    caps = labelCaps, shadow = S.shadow, maxWidthPx = labelMax, translate = false)
            }
            Graphics.appIcon(ctx, pkg, mono = iconColor)?.let { v.setImageViewBitmap(ICONS[i], Badges.over(ctx, it, pkg)) }
            if (Build.VERSION.SDK_INT >= 31) {
                val big = th.family == "claro" || th.family == "lujo" || th.family == "cristal"
                val s0 = if (Prefs.originalIcons(ctx)) (if (big) 36f else 32f) else (if (big) 30f else 28f)
                val s = (if (perRow == 4) s0 * 0.9f else s0) * ak
                v.setViewLayoutWidth(ICONS[i], s, TypedValue.COMPLEX_UNIT_DIP)
                v.setViewLayoutHeight(ICONS[i], s, TypedValue.COMPLEX_UNIT_DIP)
            }
            val launch = (launches[slot] ?: continue).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            v.setOnClickPendingIntent(
                PADS[i],
                PendingIntent.getActivity(ctx, i, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        }
        v.setViewVisibility(R.id.setlist, vis(wanted > 0))
        v.setViewVisibility(R.id.row2, vis(filled.size > perRow))
        v.setViewVisibility(R.id.row1, vis(filled.isNotEmpty()))
        v.setViewVisibility(R.id.empty, vis(wanted > 0 && filled.isEmpty()))
        v.setTextViewText(R.id.empty_txt, I18n.tr(ctx, "Toca para elegir tus apps"))   // el XML trae el texto en español
        v.setViewVisibility(R.id.setlist_head, vis(filled.size > perRow))
        RockWidget.twin(v, R.id.setlist_title, R.id.setlist_title_bmp, true, fonts, I18n.tr(ctx, "Tus apps")) {
            TextArt.render(ctx, if (rock) "SETLIST" else "APPS", S.title, if (rock) 15f else 12f, th.head, S.tls, shadow = S.shadow)
        }
        val word = if (filled.size == 1) "app" else "apps"
        v.setTextViewText(R.id.count, "${filled.size} " + I18n.tr(ctx, word))
    }
}
