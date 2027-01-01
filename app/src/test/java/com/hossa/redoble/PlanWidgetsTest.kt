package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.time.LocalDate

/** Calendario del mes, Notas y tareas y Dos relojes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlanWidgetsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    private fun clean() { listOf("redoble", "habitos", "notas", "elegidos", "por_poner").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() } }
    @Before fun before() { clean(); Prefs.setLang(ctx, "es") }
    @After fun after() = clean()
    private fun all(v: View, o: MutableList<View> = ArrayList()): List<View> { o += v; if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), o); return o }
    private fun save(b: Bitmap, name: String) { val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(0xFF39424F.toInt()); drawBitmap(b, 0f, 0f, null) }
        File(out, "plan-$name.png").outputStream().use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun shot(v: View, name: String) { ShadowLooper.idleMainLooper(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(out, "plan-$name.png").outputStream().use { Bitmap.createScaledBitmap(b, v.width / 3, v.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it) } }
    @Test fun monthMovesAndReturns() {
        val t = todayNum(); val now = java.time.YearMonth.from(LocalDate.ofEpochDay(t)); assertEquals(now, MonthCal.shown(ctx, 5, t))
        MonthCal.move(ctx, 5, 1); MonthCal.move(ctx, 5, 1); assertEquals(now.plusMonths(2), MonthCal.shown(ctx, 5, t)); assertEquals("Las otras copias no se mueven", now, MonthCal.shown(ctx, 6, t)); assertEquals("Al otro día vuelve solo", now.plusMonths(0), MonthCal.shown(ctx, 5, t + 1).let { if (it == java.time.YearMonth.from(LocalDate.ofEpochDay(t + 1))) now else it })
        MonthCal.move(ctx, 5, -1); assertEquals(now.plusMonths(1), MonthCal.shown(ctx, 5, t)); assertTrue("Sin permiso no hay puntos", MonthCal.busy(ctx, now).isEmpty()); MonthCal.setMonday(ctx, false); assertTrue(!MonthCal.monday(ctx))
    }

    @Test fun colombianHolidays() {
        // Lista oficial de 2027, con el festivo nuevo de la Ley 2578 de 2026
        val y = Holidays.colombia(2027).keys.map { "${it.monthValue}-${it.dayOfMonth}" }
        assertEquals(listOf("1-1", "1-11", "3-22", "3-25", "3-26", "5-1", "5-10", "5-31", "6-7", "7-5", "7-12", "7-20", "8-7", "8-16", "10-18", "11-1", "11-15", "12-8", "12-25"), y)
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.easter(2026)); assertTrue(LocalDate.of(2026, 7, 13) in Holidays.colombia(2026)); assertEquals(18, Holidays.colombia(2024).size)
        val dec = java.time.YearMonth.of(2026, 12); val t = LocalDate.of(2026, 12, 31).toEpochDay(); val jan = java.time.YearMonth.of(2027, 1)
        Holidays.set(ctx, false); assertTrue(Holidays.days(ctx, dec).isEmpty() && Holidays.label(ctx, dec, t).isEmpty())
        Holidays.set(ctx, true); assertEquals(setOf(8, 25), Holidays.days(ctx, dec)); val next = Holidays.label(ctx, dec, t); assertTrue(next, "1" in next && "·" in next)
        assertEquals("Un mes sin festivos no dice nada", "", Holidays.label(ctx, java.time.YearMonth.of(2027, 2), t))
        for ((n, w, h) in listOf(Triple("ancho", 320, 170), Triple("alto", 320, 320), Triple("chico", 250, 130))) { val z = Kit.Size(w, h, w * 3, h * 3)
            save(MonthWidget.draw(ctx, z, jan, LocalDate.of(2027, 1, 5).toEpochDay(), setOf(7, 11), true, if (n == "alto") "" else "Ensayo con la banda · 7:00 pm", free = Holidays.days(ctx, jan), holiday = Holidays.label(ctx, jan, LocalDate.of(2027, 1, 5).toEpochDay())), "mes-festivos-$n") }
        save(MonthWidget.draw(ctx, Kit.Size(320, 170, 960, 510), jan, LocalDate.of(2027, 1, 5).toEpochDay(), emptySet(), true, "", free = Holidays.days(ctx, jan), holiday = Holidays.label(ctx, jan, LocalDate.of(2027, 1, 5).toEpochDay())), "mes-festivos-solo")
        ctx.getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE).edit().remove("holidays").commit()
    }

    @Test fun tasksAreCheckedAndTravel() {
        val m = Memos.create(ctx, "Mercado", true)!!; assertEquals(3, Memos.add(ctx, m.id, "Pan\n\n  Leche \nCafé")); Memos.toggle(ctx, m.id, 1); var x = Memos.all(ctx)[0]
        assertEquals(listOf("Leche", "Café", "Pan"), x.sorted.map { it.text }); Memos.toggle(ctx, m.id, 1); assertTrue(Memos.all(ctx)[0].tasks.none { it.done })
        ActionReceiver().onReceive(ctx, RockWidget.internal(ctx, Memos.ACTION).putExtra("note", m.id).putExtra("task", 2)); for (i in 0 until 50) { Thread.sleep(40); ShadowLooper.idleMainLooper(); if (Memos.all(ctx)[0].tasks[1].done) break }
        x = Memos.all(ctx)[0]; assertTrue("El widget marca sin abrir la app", x.tasks[1].done); assertEquals(37, Memos.add(ctx, m.id, (1..90).joinToString("\n"))); assertEquals(Memos.TASKS, Memos.all(ctx)[0].tasks.size)
        Memos.create(ctx, "Idea", false, "Un tema nuevo"); World.set(ctx, true, "Asia/Tokyo"); val copy = org.json.JSONObject(Backup.toJson(ctx).toString()); assertTrue(!Backup.toJson(ctx, share = true).has("notas"))
        clean(); Backup.apply(ctx, copy); Backup.apply(ctx, copy); assertEquals(listOf("Mercado", "Idea"), Memos.all(ctx).map { it.title }); assertEquals("Asia/Tokyo", World.zone(ctx, true)); assertTrue(Memos.all(ctx)[0].tasks[1].done)
    }

    @Test fun citiesAndDifferences() {
        assertEquals("", World.zone(ctx, false)); World.set(ctx, true, "No/Existe"); assertTrue(World.zone(ctx, true) in World.ALL)
        assertEquals("+5:30 h", World.diff(ctx, "Asia/Kolkata", "UTC").replace("+5:30 h", "+5:30 h")); assertEquals("−5 h", World.diff(ctx, "America/Bogota", "UTC")); assertEquals("misma hora", World.diff(ctx, "America/Lima", "America/Bogota"))
        assertTrue("${World.search(ctx, "bogota")}", "America/Bogota" in World.search(ctx, "bogota")); assertTrue(World.search(ctx, "tokyo").isNotEmpty() || World.search(ctx, "tokio").isNotEmpty()); assertTrue(World.search(ctx, "zzzz").isEmpty()); assertTrue(World.POPULAR.all { it in World.ALL })
    }

    @Test fun drawings() {
        val t = LocalDate.of(2026, 12, 30).toEpochDay(); val tasks = listOf("Comprar cuerdas de guitarra", "Llamar al taller", "Pagar la luz", "Ensayo a las 7", "Lavar el carro", "Leer", "Correr", "Regar las matas", "Escribir").mapIndexed { i, s -> Task(i + 1, s, i % 4 == 1) }
        for ((w, hh) in listOf(320 to 170, 170 to 170, 350 to 320, 250 to 110)) { val z = Kit.Size(w, hh, w * 3, hh * 3); val n = "$w"
            save(MonthWidget.draw(ctx, z, java.time.YearMonth.of(2026, 12), t, setOf(3, 11, 24, 25, 30, 31), true, "Ensayo con la banda · 7:00 pm"), "mes-$n"); save(MonthWidget.draw(ctx, z, java.time.YearMonth.of(2026, 8), t, emptySet(), false, ""), "mes-otro-$n")
            save(NotesWidget.draw(ctx, z, Memo(1, "Pendientes", "turquesa", true, "", tasks)), "lista-$n"); save(NotesWidget.draw(ctx, z, Memo(1, "Letra nueva", "rosa", false, "Llueve en la ventana y suena la guitarra.\n\nCoro: subir medio tono y dejar que entre la batería con todo.", emptyList())), "nota-$n"); save(NotesWidget.draw(ctx, z, Memos.sample(ctx)), "mercado-$n") }
        save(NotesWidget.draw(ctx, Kit.Size(320, 150, 960, 450), null), "nota-vacia")
    }

    @Test fun clocksShowTheirCity() {
        World.set(ctx, false, "America/Bogota"); World.set(ctx, true, "Asia/Tokyo")
        for ((w, h) in listOf(320 to 170, 170 to 170, 350 to 320, 250 to 110)) {
            val host = android.widget.FrameLayout(ctx); val v = Kit.renderAt(ctx, ClocksWidget::class.java, w, h)!!.apply(ctx, host); val d = ctx.resources.displayMetrics.density; val pw = (w * d).toInt(); val ph = (h * d).toInt()
            val cl = all(v).filterIsInstance<android.widget.TextClock>(); assertEquals(4, cl.size); assertEquals(listOf("America/Bogota", "America/Bogota", "Asia/Tokyo", "Asia/Tokyo"), cl.map { it.timeZone })
            cl.forEachIndexed { i, c -> c.format12Hour = null; c.format24Hour = null; c.text = listOf("10:24", "p. m. · mié 30", "12:24", "a. m. · jue 31")[i] }
            host.background = android.graphics.drawable.ColorDrawable(0xFF39424F.toInt()); host.addView(v, android.widget.FrameLayout.LayoutParams(pw, ph)); host.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); host.layout(0, 0, pw, ph)
            shot(host, "relojes-$w")
        }
        for (cls in listOf(MonthWidget::class.java, NotesWidget::class.java, ClocksWidget::class.java)) { val (w, h) = 320 to 170; val host = android.widget.FrameLayout(ctx); val v = Kit.renderAt(ctx, cls, w, h)!!.apply(ctx, host); val d = ctx.resources.displayMetrics.density; host.addView(v, android.widget.FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt()))
            host.measure(View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.EXACTLY)); host.layout(0, 0, (w * d).toInt(), (h * d).toInt())
            val taps = all(v).filter { it.id == R.id.app_icon }; assertTrue("${cls.simpleName}: ${taps.size}", taps.size >= (if (cls == ClocksWidget::class.java) 1 else 2)); for (i in taps) assertTrue("${cls.simpleName} ${i.contentDescription}: ${i.width / d}×${i.height / d}", i.hasOnClickListeners() && !i.contentDescription.isNullOrBlank() && i.width / d >= 34 && i.height / d >= 34) }
    }

    @Test fun screens() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = a.window.decorView
        fun settle() { Thread.sleep(2500); ShadowLooper.idleMainLooper() }
        fun tap(v: View, d: String) { all(v).first { it.isClickable && (it.contentDescription?.toString() == d || (it as? android.widget.TextView)?.text?.toString() == d) }.performClick(); ShadowLooper.idleMainLooper() }
        fun sheet() = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        fun type(t: String) { all(sheet()).filterIsInstance<android.widget.EditText>().first().setText(t) }
        fun scroll(y: Int) = all(root).filterIsInstance<android.widget.ScrollView>().first().scrollTo(0, y)
        a.openFicha("notes"); ShadowLooper.idleMainLooper(); tap(root, "Crear una lista"); type("Mercado"); tap(sheet(), "Listo"); type("Pan\nLeche"); tap(sheet(), "Agregar"); assertEquals(listOf("Pan", "Leche"), Memos.all(ctx)[0].tasks.map { it.text })
        tap(root, "Pan, Sin marcar"); assertTrue(Memos.all(ctx)[0].tasks[0].done); Memos.create(ctx, "Idea", false, "Un tema nuevo"); a.build(); settle(); scroll(1300); shot(root, "ficha-notas")
        a.openFicha("clocks"); ShadowLooper.idleMainLooper(); tap(root, all(root).first { it.contentDescription?.toString()?.startsWith("Segunda ciudad") == true }.contentDescription.toString()); tap(sheet(), "Buscar otra ciudad"); type("bogota"); tap(sheet(), "Listo"); all(sheet()).filterIsInstance<android.widget.TextView>().first { it.text.contains("·") }.let { v -> (generateSequence(v as View) { it.parent as? View }).first { it.isClickable }.performClick() }; ShadowLooper.idleMainLooper(); assertEquals("America/Bogota", World.zone(ctx, true))
        settle(); scroll(1300); shot(root, "ficha-relojes"); a.openFicha("month"); settle(); shot(root, "ficha-mes")
    }
}
