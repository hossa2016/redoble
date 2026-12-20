package com.hossa.redoble

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils

/** Widget Completo y piezas: fondo, tarjetas, colores de texto y batería. El resto está en [RockWidget]. */
internal object FullStyle {
    /** Fondo del widget (como está, desvanecido o fijo) y colores de texto acordes. */
    internal fun applyBackground(ctx: Context, v: RemoteViews, th: Theme) {
        rootBackground(ctx, v, th)
        textColors(ctx, v, th)
        tintCards(ctx, v, th, FullApps.PADS + intArrayOf(R.id.player, R.id.player_c, R.id.empty))
    }

    /** Solo el fondo (lo usan también las piezas sueltas, como el widget de Apps). */
    /** Margen interior del panel: 16 dp, menos en widgets angostos (si no, los íconos no caben). */
    internal fun rootPadDp(ctx: Context, sizeDp: Int): Int = when {
        Prefs.widgetStyle(ctx) != "fade" && Prefs.widgetStyle(ctx) != "solid" -> 0
        sizeDp in 1..139 -> 6
        sizeDp in 140..219 -> 10
        else -> 16
    }

    internal fun rootBackground(ctx: Context, v: RemoteViews, th: Theme, sizeDp: Int = 0) {
        when (Prefs.widgetStyle(ctx)) {
            "fade", "solid" -> {
                val col = Themes.widgetColor(ctx, th)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    v.setInt(R.id.root, "setBackgroundResource",
                        if (Prefs.widgetStyle(ctx) == "fade") R.drawable.wbg_fade else R.drawable.wbg_solid)
                    v.setColorStateList(R.id.root, "setBackgroundTintList", android.content.res.ColorStateList.valueOf(col))
                } else v.setInt(R.id.root, "setBackgroundColor", col)
                // Margen interior: el contenido no queda pegado al borde del fondo
                val pad = (rootPadDp(ctx, sizeDp) * ctx.resources.displayMetrics.density).toInt()
                v.setViewPadding(R.id.root, pad, pad, pad, pad)
            }
            else -> v.setInt(R.id.root, "setBackgroundResource", 0)
        }
        if (th.id == Themes.LIQUIDO) liquidCards(v)
    }

    /** Tema Líquido: tarjetas y casillas de vidrio más brillantes (las vistas que no existan se ignoran). */
    internal fun liquidCards(v: RemoteViews) {
        for (id in intArrayOf(R.id.header, R.id.player, R.id.player_c, R.id.extra_card, R.id.empty, R.id.aempty,
                R.id.ws, R.id.wm, R.id.wl)) v.setInt(id, "setBackgroundResource", R.drawable.bg_liquid_card)
        for (id in Widgets.HOLDERS) v.setInt(id, "setBackgroundResource", R.drawable.bg_liquid_tile)
    }

    /**
     * Si el texto cambió a oscuro (fondo claro) o a claro (fondo oscuro), las tarjetas
     * también: así nunca queda texto oscuro sobre una tarjeta casi negra, ni al revés.
     */
    internal fun tintCards(ctx: Context, v: RemoteViews, th: Theme, cards: IntArray, holders: IntArray = IntArray(0)) {
        if (Build.VERSION.SDK_INT < 31) return
        if (th.light == Themes.current(ctx).light) return
        val card = android.content.res.ColorStateList.valueOf(
            Color.parseColor(if (th.light) "#CCFFFFFF" else "#B8141110"))
        val hold = android.content.res.ColorStateList.valueOf(
            Color.parseColor(if (th.light) "#1A000000" else "#2EFFFFFF"))
        for (id in cards) v.setColorStateList(id, "setBackgroundTintList", card)
        for (id in holders) v.setColorStateList(id, "setBackgroundTintList", hold)
    }

    internal fun textColors(ctx: Context, v: RemoteViews, th: Theme) {
        // Si el texto cambió (fondo claro/oscuro), también la letra del sistema
        if (th.head != Themes.current(ctx).head) {
            for (id in intArrayOf(R.id.hh, R.id.mm, R.id.wx_now, R.id.batt_txt, R.id.pc_title, R.id.player_title,
                    R.id.setlist_title, R.id.day_txt, R.id.empty_txt) + FullApps.LABELS) v.setTextColor(id, th.head)
            for (id in intArrayOf(R.id.date, R.id.wx_tomorrow, R.id.pc_artist, R.id.player_artist, R.id.count)) v.setTextColor(id, th.dim)
        }
    }

    internal fun now0(ctx: Context): String =
        Prefs.weatherNow(ctx).ifBlank { if (Prefs.city(ctx).isBlank()) "Elige tu ciudad" else "Cargando clima…" }

    /** Medidor LED y texto de batería (también se usa en actualizaciones parciales). */
    fun applyBattery(ctx: Context, v: RemoteViews, fonts: Boolean = Prefs.themeFonts(ctx)) {
        val th = Themes.widget(ctx)
        val accent = th.accent(ctx)
        val level = BatteryMonitor.level(ctx).coerceAtLeast(0)
        val charging = BatteryMonitor.isCharging(ctx)
        val off = if (th.light) Color.parseColor("#381C1A17") else Color.parseColor("#2A231E")
        when (th.family) {
            // Claro: barra fina; Lujo: solo texto ("BATERÍA 70 %").
            "claro" -> v.setImageViewBitmap(R.id.leds_img, Graphics.barBitmap(ctx, level, th.head, off))
            "lujo" -> v.setViewVisibility(R.id.leds_img, View.GONE)
            else -> v.setImageViewBitmap(R.id.leds_img, Graphics.ledBitmap(ctx, level, accent, charging, off))
        }
        if (charging) {
            v.setViewVisibility(R.id.batt_bolt, View.VISIBLE)
            v.setImageViewBitmap(R.id.batt_bolt, Graphics.boltBitmap(ctx, accent))
        } else {
            v.setViewVisibility(R.id.batt_bolt, View.GONE)
        }
        val bt0 = if (th.family == "lujo") I18n.tr(ctx, "BATERÍA") + " $level %" else "$level %"
        // «Este va hasta el 11»: guiño al llegar al 100 % cargando
        val bt = if (Prefs.amp11(ctx) && charging && level >= 100) "$bt0 · " + I18n.tr(ctx, "¡hasta el 11!") else bt0
        val bc = if (!charging && level <= 15) Graphics.alert(ctx) else th.head
        v.setTextViewText(R.id.batt_txt, bt)
        v.setTextColor(R.id.batt_txt, bc)
        val S = TextArt.spec(th.family)
        RockWidget.twin(v, R.id.batt_txt, R.id.batt_txt_bmp, true, fonts, I18n.tr(ctx, "Batería") + " " + bt) {
            TextArt.render(ctx, bt, S.med, maxOf(S.wsize - 2f, 11f), bc, S.lls, shadow = S.shadow)
        }
    }
}
