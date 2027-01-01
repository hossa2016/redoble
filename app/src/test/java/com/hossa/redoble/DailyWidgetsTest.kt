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

/** Vinilo, Hábitos y Cuenta regresiva. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DailyWidgetsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    private fun clean() { listOf("redoble", "habitos", "cuentas", "marcos", "enfoque", "elegidos", "por_poner").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() } }
    @Before fun before() { clean(); Prefs.setLang(ctx, "es") }
    @After fun after() = clean()
    private fun all(v: View, o: MutableList<View> = ArrayList()): List<View> { o += v; if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), o); return o }
    private fun save(b: Bitmap, name: String) { val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(0xFF39424F.toInt()); drawBitmap(b, 0f, 0f, null) }
        File(out, "dia-$name.png").outputStream().use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun shot(v: View, name: String) { ShadowLooper.idleMainLooper(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(out, "dia-$name.png").outputStream().use { Bitmap.createScaledBitmap(b, v.width / 3, v.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun photo(): Bitmap = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888).apply { val c = Canvas(this); val p = android.graphics.Paint()
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, 400f, intArrayOf(0xFFFFD27A.toInt(), 0xFFFF7A59.toInt(), 0xFF27406E.toInt()), null, android.graphics.Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 600f, 400f, p); p.shader = null; p.color = 0xFFFFF3C4.toInt(); c.drawCircle(420f, 150f, 60f, p) }

    @Test fun streaksAndMarks() {
        val t = todayNum(); val h = Habits.create(ctx, "  Leer  ")!!; assertEquals("Leer", h.name); assertEquals(0, h.streak(t))
        for (d in listOf(1L, 2L, 3L, 6L, 7L, 8L, 9L)) Habits.toggle(ctx, h.id, t - d)
        var x = Habits.all(ctx)[0]; assertEquals("Hoy todavía no la rompe", 3, x.streak(t)); assertEquals(4, x.best())
        Habits.toggle(ctx, h.id); x = Habits.all(ctx)[0]; assertEquals(4, x.streak(t)); Habits.toggle(ctx, h.id); assertEquals("Otro toque lo quita", 3, Habits.all(ctx)[0].streak(t)); assertEquals("Mañana sin marcar, se pierde", 0, x.streak(t + 5))
        // El botón del widget marca sin abrir la app
        ActionReceiver().onReceive(ctx, RockWidget.internal(ctx, Habits.ACTION).putExtra("habit", h.id)); for (i in 0 until 50) { Thread.sleep(40); ShadowLooper.idleMainLooper(); if (t in Habits.all(ctx)[0].days) break }
        assertTrue(t in Habits.all(ctx)[0].days)
        repeat(20) { Habits.create(ctx, "h$it") }; assertEquals(Habits.MAX, Habits.all(ctx).size); assertNull(Habits.create(ctx, "uno más"))
    }

    @Test fun datesCountAndRepeat() {
        fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
        val t = day(2026, 12, 30)
        assertEquals(1, Count(1, "a", day(2026, 12, 31), false, "lila", "").left(t)); assertEquals(-5, Count(1, "a", day(2026, 12, 25), false, "lila", "").left(t))
        assertEquals("Navidad del año que viene", 360, Count(1, "a", day(2026, 12, 25), true, "lila", "").left(t)); assertEquals(0, Count(1, "a", day(1990, 12, 30), true, "lila", "").left(t))
        assertEquals("29 de febrero en año común", day(2027, 2, 28), Count(1, "a", day(2024, 2, 29), true, "lila", "").next(t))
        assertEquals("24" to "días", Counts.words(ctx, Count(1, "a", t + 24, false, "lila", ""), t)); assertEquals("1" to "día", Counts.words(ctx, Count(1, "a", t + 1, false, "lila", ""), t)); assertEquals("¡Hoy!" to "", Counts.words(ctx, Count(1, "a", t, false, "lila", ""), t))
        assertEquals("3" to "días atrás", Counts.words(ctx, Count(1, "a", t - 3, false, "lila", ""), t))
    }

    @Test fun eachWidgetShowsItsOwn() {
        val a = Habits.create(ctx, "A")!!; val b = Habits.create(ctx, "B")!!; val ids = listOf(a.id, b.id); val placed = intArrayOf(5, 6, 7)
        assertEquals(a.id, Picks.resolve(ctx, "habit", 5, ids, placed)); assertEquals("El segundo muestra otro", b.id, Picks.resolve(ctx, "habit", 6, ids, placed))
        Picks.expect(ctx, "habit", b.id); assertEquals("El pedido", b.id, Picks.resolve(ctx, "habit", 7, ids, placed)); assertEquals(a.id, Picks.resolve(ctx, "habit", 5, ids, placed))
        Picks.restored(ctx, "habit", intArrayOf(5, 6), intArrayOf(6, 9)); assertEquals(a.id, Picks.of(ctx, "habit", 6)); assertEquals(b.id, Picks.of(ctx, "habit", 9)); assertNull(Picks.resolve(ctx, "habit", 5, emptyList(), placed))
        // Viajan en la copia, con su foto
        val f = File(ctx.cacheDir, "p.jpg"); f.outputStream().use { photo().compress(Bitmap.CompressFormat.JPEG, 90, it) }; val img = LayerImages.save(ctx, android.net.Uri.fromFile(f))!!
        Habits.toggle(ctx, a.id); val c = Counts.create(ctx, "Viaje", todayNum() + 9, false, photo = img)!!
        val copy = org.json.JSONObject(Backup.toJson(ctx).toString()); assertTrue(!Backup.toJson(ctx, share = true).let { it.has("habitos") || it.has("fechas") })
        Counts.delete(ctx, c.id); assertNull("Su foto se borra con ella", LayerImages.load(ctx, img)); clean(); Backup.apply(ctx, copy); Backup.apply(ctx, copy)
        assertEquals(listOf("A", "B"), Habits.all(ctx).map { it.name }); assertTrue(todayNum() in Habits.all(ctx)[0].days); assertEquals(1, Counts.all(ctx).size); assertNotNull(LayerImages.load(ctx, Counts.all(ctx)[0].photo)); Counts.delete(ctx, Counts.all(ctx)[0].id)
    }

    @Test fun drawings() {
        val t = todayNum(); val h = Habits.sample(ctx); val f = File(ctx.cacheDir, "p.jpg"); f.outputStream().use { photo().compress(Bitmap.CompressFormat.JPEG, 90, it) }; val img = LayerImages.save(ctx, android.net.Uri.fromFile(f))!!
        for ((w, hh) in listOf(320 to 150, 170 to 170, 350 to 320, 110 to 110, 250 to 110)) { val z = Kit.Size(w, hh, w * 3, hh * 3); val n = "$w"
            save(HabitWidget.draw(ctx, z, h.copy(name = "Practicar un instrumento", color = "lila"), t), "habito-$n"); save(HabitWidget.draw(ctx, z, h.copy(days = h.days - t), t), "habito-falta-$n")
            save(CountWidget.draw(ctx, z, Counts.sample(ctx), t), "cuenta-$n"); save(CountWidget.draw(ctx, z, Count(1, "Concierto de Metallica en Bogotá", t + 124, false, "rojo", img), t), "cuenta-foto-$n"); save(CountWidget.draw(ctx, z, Count(1, "Nos conocimos", t - 1234, false, "rosa", ""), t), "cuenta-paso-$n")
            if (w >= 180) { save(VinylWidget.draw(ctx, z, "Midnight Groove" to "The Funk Lords", true, 0.45f, photo()), "vinilo-$n"); save(VinylWidget.draw(ctx, z, null, false, 0f, null), "vinilo-nada-$n") } }
        save(CountWidget.draw(ctx, Kit.Size(320, 150, 960, 450), Count(1, "Mi cumpleaños", t, true, "ambar", ""), t), "cuenta-hoy"); save(HabitWidget.draw(ctx, Kit.Size(320, 150, 960, 450), null, t), "habito-vacio"); LayerImages.delete(ctx, img)
    }

    /** El disco gira solo (lo pasa el sistema), cabe en la memoria de un widget y se queda quieto cuando toca. */
    @Test fun recordSpins() {
        val d = ctx.resources.displayMetrics; val limit = d.widthPixels.toLong() * d.heightPixels * 6
        for ((w, h) in listOf(320 to 150, 170 to 170, 350 to 320, 640 to 560)) {
            val sz = Kit.Size(w, h, minOf(w * 3, 1100), minOf(w * 3, 1100) * h / w); val px = VinylWidget.labelPx(ctx, sz); assertTrue("$w: $px", px in 48..200)
            assertTrue("Memoria $w×$h", sz.w.toLong() * sz.h * 8 + 4L * px * px * VinylWidget.FRAMES < limit)
            val host = android.widget.FrameLayout(ctx); val v = VinylWidget.views(ctx, sz, "Midnight Groove" to "The Funk Lords", true, 0.45f, photo(), px).apply(ctx, host); val pw = (w * d.density).toInt(); val ph = (h * d.density).toInt()
            host.setBackgroundColor(0xFF39424F.toInt()); host.addView(v, android.widget.FrameLayout.LayoutParams(pw, ph)); fun lay() { host.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); host.layout(0, 0, pw, ph) }
            val f = v.findViewById<android.widget.ViewFlipper>(R.id.spin); assertEquals(VinylWidget.FRAMES, f.childCount); assertTrue(f.isAutoStart); lay(); if (w <= 350) { shot(host, "gira-$w-a"); f.displayedChild = 6; lay(); shot(host, "gira-$w-b") }
        }
        val still = VinylWidget.views(ctx, Kit.Size(320, 150, 960, 450), null, false, -1f, null, 0).apply(ctx, android.widget.FrameLayout(ctx)); assertNull("Quieto, sin animador", still.findViewById<View>(R.id.spin))
        assertTrue(VinylWidget.spins(ctx)); VinylWidget.setSpin(ctx, false); assertTrue(!VinylWidget.spins(ctx)); VinylWidget.setSpin(ctx, true); Prefs.setBatteryMode(ctx, "ahorro"); assertTrue("En Ligero, quieto", !VinylWidget.spins(ctx)); Prefs.setBatteryMode(ctx, "equilibrado")
    }

    /** La luna, contra eclipses conocidos (ahí la fase es exacta). */
    @Test fun moonPhases() {
        fun at(s: String) = java.time.Instant.parse(s).toEpochMilli()
        for (s in listOf("2024-04-08T18:21:00Z", "2017-08-21T18:30:00Z")) { assertTrue(s, Moon.lit(Moon.angle(at(s))) < 0.002f); assertEquals(0, Moon.phase(Moon.angle(at(s)))) }
        for (s in listOf("2025-03-14T06:55:00Z", "2022-11-08T11:02:00Z")) { assertTrue(s, Moon.lit(Moon.angle(at(s))) > 0.998f); assertEquals(4, Moon.phase(Moon.angle(at(s)))) }
        assertEquals("Una semana después de la nueva, cuarto creciente", 2, Moon.phase(Moon.angle(at("2024-04-15T19:13:00Z")))); assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 0), listOf(3.0, 45.0, 92.0, 130.0, 179.0, 200.0, 268.0, 300.0, 357.0).map { Moon.phase(it) })
        assertEquals(15, Moon.toFull(at("2024-04-08T18:21:00Z"))); assertTrue(Moon.toFull(at("2025-03-13T06:55:00Z")) == 1)
    }

    private fun host(v: View, h: android.widget.FrameLayout, w: Int, hh: Int): View { val d = ctx.resources.displayMetrics.density; val pw = (w * d).toInt(); val ph = (hh * d).toInt(); h.setBackgroundColor(0xFF39424F.toInt()); h.addView(v, android.widget.FrameLayout.LayoutParams(pw, ph)); h.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); h.layout(0, 0, pw, ph); return h }

    /** Enfoque: pausa, sigue, termina, avisa y reparte los descansos. */
    @Test fun focusRounds() {
        try {
            shadowOf(ctx as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS); val m = 60_000L; var t = 1_797_742_800_000L; Now.fixed = t; 
            fun go(ms: Long) { t += ms; Now.fixed = t }
            assertEquals(25 * m, Focus.state(ctx).left); Focus.handle(ctx, Focus.GO); assertTrue(Focus.state(ctx).running); go(10 * m); Focus.handle(ctx, Focus.GO); assertEquals(15 * m, Focus.state(ctx).left); go(60 * m); assertTrue("En pausa no avanza", !Focus.settle(ctx))
            Focus.handle(ctx, Focus.GO); go(15 * m); Focus.handle(ctx, Focus.END); var s = Focus.state(ctx); assertTrue(!s.work && !s.running && s.left == 5 * m && s.done == 1)
            val nm = shadowOf(ctx.getSystemService(android.app.NotificationManager::class.java)); assertEquals(1, nm.allNotifications.size); Focus.handle(ctx, Focus.GO); assertEquals("Al seguir se quita el aviso", 0, nm.allNotifications.size); Focus.handle(ctx, Focus.SKIP); s = Focus.state(ctx); assertTrue(s.work && s.round == 2 && s.done == 1)
            repeat(4) { Focus.handle(ctx, Focus.SKIP) }; s = Focus.state(ctx); assertEquals(4, s.round); Focus.handle(ctx, Focus.SKIP); assertEquals("Después de la cuarta, el largo", 15 * m, Focus.state(ctx).left); Focus.handle(ctx, Focus.SKIP); assertEquals(1, Focus.state(ctx).round)
            Focus.handle(ctx, Focus.GO); go(5 * m); Focus.handle(ctx, Focus.RESET); assertEquals(25 * m, Focus.state(ctx).left); Focus.setPlan(ctx, "largo"); assertEquals(50 * m, Focus.state(ctx).left); Focus.handle(ctx, Focus.GO); go(200 * m); ctx.getSystemService(android.app.NotificationManager::class.java).cancelAll(); assertTrue(Focus.settle(ctx)); assertEquals("Muy tarde ya no avisa", 0, nm.allNotifications.size)
            Focus.setPlan(ctx, "normal"); go(86_400_000L); assertEquals("Otro día, de cero", 0, Focus.state(ctx).done)
            for ((w, h) in listOf(170 to 180, 110 to 110, 320 to 150, 250 to 110, 350 to 320)) { val z = Kit.Size(w, h, w * 3, h * 3)
                shot(host(FocusWidget.views(ctx, z, Focus.State(true, 2, 0, 25 * m, 1), 25 * m).apply(ctx, android.widget.FrameLayout(ctx)), android.widget.FrameLayout(ctx), w, h), "enfoque-$w")
                val v = FocusWidget.views(ctx, z, Focus.State(false, 2, t + 3 * m + 12_000, 0, 2), 5 * m).apply(ctx, android.widget.FrameLayout(ctx)); val c = all(v).filterIsInstance<android.widget.Chronometer>().single(); assertTrue(c.isCountDown); shot(host(v, android.widget.FrameLayout(ctx), w, h), "enfoque-corre-$w"); assertEquals(3, all(v).count { it.id == R.id.app_icon && it.hasOnClickListeners() }) }
        } finally { Now.fixed = null }
    }

    @Test fun yearAndPhone() {
        val u = java.time.ZoneId.of("UTC"); fun at(s: String) = java.time.Instant.parse(s).toEpochMilli()
        assertEquals(365, YearWidget.progress(at("2026-12-31T21:00:00Z"), u).first); assertEquals(366, YearWidget.progress(at("2028-06-01T00:00:00Z"), u).second); assertEquals("99,9 %", YearWidget.percent(ctx, 0.99999f)); assertEquals("0,0 %", YearWidget.percent(ctx, 0f))
        val g = 1_000_000_000L; val ok = PhoneState(512 * g, 148 * g, 12L * 1073741824, 3L * 1073741824 + 300_000_000, 72, 31.4f, false, 3 * 86_400_000L + 4 * 3_600_000L); val bad = PhoneState(128 * g, 4 * g, 8L * 1073741824, 900_000_000, 12, 44f, false, 5 * 3_600_000L)
        assertEquals("148 GB", PhoneWidget.size(ctx, 148 * g, 1e9)); assertEquals("3,3 GB", PhoneWidget.size(ctx, ok.ramFree, 1073741824.0)); assertEquals("3 d 4 h", PhoneWidget.up(ok.upMs))
        for ((w, h) in listOf(320 to 150, 170 to 180, 350 to 320, 110 to 110, 250 to 110)) { val z = Kit.Size(w, h, w * 3, h * 3); save(PhoneWidget.draw(ctx, z, ok).first, "telefono-$w"); save(PhoneWidget.draw(ctx, z, bad).first, "telefono-mal-$w")
            save(YearWidget.draw(ctx, z, at("2026-08-22T15:00:00Z"), false).first, "anio-$w"); save(YearWidget.draw(ctx, z, at("2026-08-22T15:00:00Z"), true).first, "anio-barra-$w") }
    }

    @Test fun retroAndSky() {
        val f = File(ctx.cacheDir, "p.jpg"); f.outputStream().use { photo().compress(Bitmap.CompressFormat.JPEG, 90, it) }; val img = LayerImages.save(ctx, android.net.Uri.fromFile(f))!!; val day = LocalDate.of(2026, 12, 31).toEpochDay()
        for ((w, hh) in listOf(320 to 150, 170 to 180, 350 to 320, 110 to 110)) { val z = Kit.Size(w, hh, w * 3, hh * 3)
            save(PhotoFrameWidget.draw(ctx, z, Framed(1, "Atardecer en la playa", img, "papel", day)), "foto-papel-$w"); save(PhotoFrameWidget.draw(ctx, z, Framed(1, "Con los de siempre", img, "camara", day)), "foto-camara-$w")
            var i = 0; for (s in listOf("2026-12-31T15:00:00Z", "2026-12-24T02:00:00Z", "2026-12-16T23:30:00Z")) save(MoonWidget.draw(ctx, z, java.time.Instant.parse(s).toEpochMilli(), if (i++ == 1) "" to "" else "05:59" to "17:54", false).first, "luna-$w-$i") }
        save(PhotoFrameWidget.draw(ctx, Kit.Size(170, 180, 510, 540), null), "foto-vacia")
        for (l in FlipClockWidget.LOOKS) { FlipClockWidget.setLook(ctx, l.first); for ((w, h) in listOf(320 to 150, 170 to 170, 110 to 180, 250 to 110)) { val host = android.widget.FrameLayout(ctx); val v = Kit.renderAt(ctx, FlipClockWidget::class.java, w, h)!!.apply(ctx, host); val d = ctx.resources.displayMetrics.density; val pw = (w * d).toInt(); val ph = (h * d).toInt()
            host.setBackgroundColor(0xFF39424F.toInt()); host.addView(v, android.widget.FrameLayout.LayoutParams(pw, ph)); host.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); host.layout(0, 0, pw, ph); shot(host, "tarjetas-${l.first}-$w") } }
        // La foto viaja en la copia y se borra con su widget
        val x = Frames.create(ctx, img, "Playa")!!; Frames.change(ctx, x.id) { it.copy(frame = "camara") }; val copy = org.json.JSONObject(Backup.toJson(ctx).toString()); assertTrue(!Backup.toJson(ctx, share = true).has("marcos"))
        Frames.delete(ctx, x.id); assertNull(LayerImages.load(ctx, img)); Backup.apply(ctx, copy); Backup.apply(ctx, copy); assertEquals(1, Frames.all(ctx).size); assertEquals("camara", Frames.all(ctx)[0].frame); assertNotNull(LayerImages.load(ctx, img)); Frames.delete(ctx, Frames.all(ctx)[0].id)
    }

    @Test fun widgetsAreTappable() {
        for (cls in listOf(VinylWidget::class.java, HabitWidget::class.java, CountWidget::class.java)) for ((w, h) in listOf(320 to 150, 250 to 110)) {
            val host = android.widget.FrameLayout(ctx); val v = Kit.renderAt(ctx, cls, w, h)!!.apply(ctx, host); val d = ctx.resources.displayMetrics.density; host.addView(v, android.widget.FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt()))
            host.measure(View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.EXACTLY)); host.layout(0, 0, (w * d).toInt(), (h * d).toInt())
            assertTrue(v.hasOnClickListeners() && !v.contentDescription.isNullOrBlank()); val taps = all(v).filter { it.id == R.id.app_icon }; assertEquals(when (cls) { VinylWidget::class.java -> 3; HabitWidget::class.java -> 1; else -> 0 }, taps.size)
            for (i in taps) assertTrue("${cls.simpleName} $w: ${i.width / d}×${i.height / d}", i.hasOnClickListeners() && !i.contentDescription.isNullOrBlank() && i.width / d >= 36 && i.height / d >= 36)
        }
    }

    @Test fun screens() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = a.window.decorView
        fun settle() { Thread.sleep(2500); ShadowLooper.idleMainLooper() }
        fun tap(v: View, d: String) { all(v).first { it.isClickable && (it.contentDescription?.toString() == d || (it as? android.widget.TextView)?.text?.toString() == d) }.performClick(); ShadowLooper.idleMainLooper() }
        fun sheet() = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        fun scroll(y: Int) = all(root).filterIsInstance<android.widget.ScrollView>().first().scrollTo(0, y)
        a.openFicha("habit"); ShadowLooper.idleMainLooper(); tap(root, "Crear un hábito"); tap(sheet(), "Tomar agua"); assertEquals("Tomar agua", Habits.all(ctx)[0].name)
        a.openFicha("habit"); val days = all(root).filter { it.isClickable && it.contentDescription?.toString()?.endsWith("Sin marcar") == true }; assertEquals(7, days.size); days[6].performClick(); ShadowLooper.idleMainLooper(); assertTrue(todayNum() in Habits.all(ctx)[0].days)
        settle(); shot(root, "ficha-habito"); scroll(1500); shot(root, "ficha-habito-2")
        a.openFicha("count"); ShadowLooper.idleMainLooper(); tap(root, "Crear una cuenta regresiva"); tap(sheet(), "Navidad"); Counts.all(ctx)[0].let { assertEquals("Navidad", it.name); assertTrue(it.yearly && it.left(todayNum()) in 0..366) }
        Counts.create(ctx, "Mi viaje", todayNum() + 24, false); a.build(); settle(); scroll(1300); shot(root, "ficha-cuenta"); a.openFicha("vinyl"); settle(); shot(root, "ficha-vinilo"); val pf = File(ctx.cacheDir, "q.jpg"); pf.outputStream().use { photo().compress(Bitmap.CompressFormat.JPEG, 90, it) }; Frames.create(ctx, LayerImages.save(ctx, android.net.Uri.fromFile(pf))!!, "Playa"); for (k in listOf("flip", "photo", "moon", "focus", "year", "phone")) { a.openFicha(k); settle(); shot(root, "ficha-$k") }; a.goTab(1); settle(); shot(root, "widgets")
    }
}
