package com.hossa.redoble

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.TimeZone

/** Festivos de Colombia, calculados en el teléfono: fechas fijas, las que pasan al lunes (Ley 51 de 1983) y las que dependen de la Pascua. */
object Holidays {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("redoble", Context.MODE_PRIVATE)
    /** Lo elegido; si no se eligió, encendido solo cuando el teléfono está en Colombia. */
    fun on(ctx: Context): Boolean = prefs(ctx).let { if (it.contains("holidays")) it.getString("holidays", "") == "co" else Locale.getDefault().country == "CO" || TimeZone.getDefault().id == "America/Bogota" }
    fun set(ctx: Context, on: Boolean) = prefs(ctx).edit().putString("holidays", if (on) "co" else "no").apply()

    fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7; val m = (a + 11 * h + 22 * l) / 451; val n = h + l - 7 * m + 114
        return LocalDate.of(y, n / 31, n % 31 + 1)
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<Int, Map<LocalDate, String>>()
    /** Los festivos de un año con su nombre, en orden. */
    fun colombia(y: Int): Map<LocalDate, String> = cache.getOrPut(y) {
        val e = easter(y); val out = ArrayList<Pair<LocalDate, String>>()
        fun fixed(m: Int, d: Int, name: String) { out += LocalDate.of(y, m, d) to name }
        fun monday(day: LocalDate, name: String) { out += day.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)) to name }
        fixed(1, 1, "Año Nuevo"); monday(LocalDate.of(y, 1, 6), "Reyes Magos"); monday(LocalDate.of(y, 3, 19), "San José")
        out += e.minusDays(3) to "Jueves Santo"; out += e.minusDays(2) to "Viernes Santo"; fixed(5, 1, "Día del Trabajo")
        monday(e.plusDays(39), "Ascensión del Señor"); monday(e.plusDays(60), "Corpus Christi"); monday(e.plusDays(68), "Sagrado Corazón")
        monday(LocalDate.of(y, 6, 29), "San Pedro y San Pablo")
        if (y >= 2026) monday(LocalDate.of(y, 7, 9), "Virgen de Chiquinquirá")   // Ley 2578 de 2026
        fixed(7, 20, "Día de la Independencia"); fixed(8, 7, "Batalla de Boyacá"); monday(LocalDate.of(y, 8, 15), "Asunción de la Virgen")
        monday(LocalDate.of(y, 10, 12), "Día de la Raza"); monday(LocalDate.of(y, 11, 1), "Todos los Santos"); monday(LocalDate.of(y, 11, 11), "Independencia de Cartagena")
        fixed(12, 8, "Inmaculada Concepción"); fixed(12, 25, "Navidad")
        out.sortedBy { it.first }.toMap(LinkedHashMap())
    }

    /** Los días festivos de un mes (vacío si está apagado). */
    fun days(ctx: Context, m: YearMonth): Set<Int> = if (!on(ctx)) emptySet() else colombia(m.year).keys.filter { it.monthValue == m.monthValue }.map { it.dayOfMonth }.toSet()

    /** «Lun 11 ene · Reyes Magos»: el que sigue desde hoy o, si se mira otro mes, el primero de ese mes. */
    fun label(ctx: Context, m: YearMonth, today: Long): String {
        if (!on(ctx)) return ""
        val t = LocalDate.ofEpochDay(today); val from = if (m == YearMonth.from(t)) t else m.atDay(1)
        val (d, name) = (colombia(from.year) + colombia(from.year + 1)).entries.firstOrNull { it.key >= from } ?: return ""
        if (m != YearMonth.from(t) && YearMonth.from(d) != m) return ""
        val day = if (d == t) I18n.tr(ctx, "Hoy") else d.format(DateTimeFormatter.ofPattern("EEE d MMM", I18n.locale(ctx))).replace(".", "").replaceFirstChar { it.uppercase(I18n.locale(ctx)) }
        return "$day · ${I18n.tr(ctx, name)}"
    }
}
