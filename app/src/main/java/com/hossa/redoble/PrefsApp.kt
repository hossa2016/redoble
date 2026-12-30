package com.hossa.redoble

import android.content.Context

/*
 * Ajustes que además consultan otras piezas de la app (temas, reglas, reproductor, widgets).
 * Prefs vive en :core:data; estas funciones son extensiones, así que se siguen llamando
 * igual: Prefs.accent(ctx), Prefs.setTheme(ctx, v)…
 */

fun Prefs.accent(ctx: Context): Int =
    if (bgAccent(ctx) != 0) bgAccent(ctx)
    else if (systemAccent(ctx)) ctx.getColor(android.R.color.system_accent1_300)
    else ACCENTS[accentIndex(ctx).coerceIn(0, ACCENTS.size - 1)]

/** Tu app de música preferida (paquete). Por defecto, la de rock si está instalada. */
fun Prefs.musicApp(ctx: Context): String = NowPlaying.musicApp(ctx)

fun Prefs.setTheme(ctx: Context, v: Int) {
    // Los últimos estilos usados (el botón «Estilo» del panel recorre esos, no los 8)
    val rec = (listOf(v) + recentThemes(ctx).filter { it != v }).take(3)
    p(ctx).edit().putInt("theme", v).putString("rulePause", Rules.rawSig(ctx)).putString("recentThemes", rec.joinToString(",")).apply()
}

/** Se eligió algo a mano: las reglas que actúan ahora esperan hasta el próximo cambio. */
fun Prefs.pauseRules(ctx: Context) = p(ctx).edit().putString("rulePause", Rules.rawSig(ctx)).apply()

fun Prefs.recentThemes(ctx: Context): List<Int> =
    (p(ctx).getString("recentThemes", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.filter { it in Themes.ALL.indices }

fun Prefs.el(ctx: Context, key: String) =
    if ((key == "manana" || key == "bateria") && Rules.musicLayout(ctx)) false else p(ctx).getBoolean("el_$key", true)

fun Prefs.setLiveScene(ctx: Context, id: String) = p(ctx).edit().putString("liveScene", id).putString("rulePause", Rules.rawSig(ctx)).apply()

/** Ya vio la guía de inicio (quien ya tenía el widget puesto no la necesita). */
fun Prefs.onboarded(ctx: Context) = p(ctx).getBoolean("onboarded", WidgetUpdates.hasWidgets(ctx))

fun Prefs.playerLarge(ctx: Context) = Rules.musicLayout(ctx) || p(ctx).getBoolean("playerLarge", false)

/** Clima con frases de la marca («Tormenta afuera: noche de distorsión»). */
/** La voz rock del clima es parte del tema Rock (ya no es un interruptor aparte). */
fun Prefs.rockVoice(ctx: Context) = try { Themes.widget(ctx).family == "rock" } catch (e: Exception) { false }

fun Prefs.setPosterShow(ctx: Context, title: String, place: String, at: Long) {
    p(ctx).edit().putString("pTitle", title.trim()).putString("pPlace", place.trim()).putLong("pAt", at).apply()
    Poster.forget()
}

fun Prefs.setPosterCalendar(ctx: Context, v: Boolean) { p(ctx).edit().putBoolean("pCal", v).apply(); Poster.forget() }

/** ¿El clima guardado sirve todavía? Pasadas 6 horas sin actualizarse, ningún widget lo muestra como actual. */
fun Prefs.weatherFresh(ctx: Context): Boolean = weatherAt(ctx).let { it > 0L && Now.ms() - it <= 6 * 3_600_000L }
