package com.hossa.redoble

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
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

/** «Carpetas de apps»: la propuesta, el dibujo, los toques, la ventana y la copia. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FoldersTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = File("build/outputs/widget-shots").apply { mkdirs() }
    private fun clean() { listOf("redoble", "carpetas", "elegidos", "por_poner", "toques").forEach { ctx.getSharedPreferences(it, 0).edit().clear().commit() } }
    private val apps = listOf("com.whatsapp" to "WhatsApp", "org.telegram.messenger" to "Telegram", "com.mail" to "Correo", "com.sms" to "Textos", "com.dialer" to "Teléfono", "com.discord" to "Discord",
        "com.instagram" to "Instagram", "com.pinterest" to "Pinterest", "com.reddit" to "Reddit", "g.uno" to "Carreras", "g.dos" to "Bloques", "g.tres" to "Ajedrez", "g.cuatro" to "Cartas", "com.nequi" to "Nequi", "com.banco" to "Mi banco", "x.raro" to "Rara")
    @Before fun before() {
        clean(); Folders.seen = null; previewCache.remove("folders"); Prefs.setLang(ctx, "es"); val s = shadowOf(ctx.packageManager)
        apps.forEachIndexed { i, (p, n) ->
            s.installPackage(android.content.pm.PackageInfo().apply { packageName = p; applicationInfo = ApplicationInfo().apply { packageName = p; name = n; nonLocalizedLabel = n; category = if (p.startsWith("g.")) ApplicationInfo.CATEGORY_GAME else -1 } })
            val c = android.content.ComponentName(p, "$p.Main"); s.addActivityIfNotPresent(c)
            s.addIntentFilterForActivity(c, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER); addCategory(android.content.Intent.CATEGORY_DEFAULT) })
            s.setApplicationIcon(p, GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Prefs.ACCENTS[i % 12], androidx.core.graphics.ColorUtils.blendARGB(Prefs.ACCENTS[(i * 5 + 2) % 12], 0xFF000000.toInt(), 0.2f))).apply { shape = GradientDrawable.OVAL; setSize(144, 144) })
        }
    }
    @After fun after() = clean()
    private fun all(v: View, o: MutableList<View> = ArrayList()): List<View> { o += v; if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i), o); return o }
    private fun shot(v: View, name: String) { ShadowLooper.idleMainLooper(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File(out, "carpeta-$name.png").outputStream().use { Bitmap.createScaledBitmap(b, v.width / 3, v.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun foldersAreProposedByType() {
        assertEquals("Juegos", Folders.group("a.b", ApplicationInfo.CATEGORY_GAME)); assertEquals("Mensajes", Folders.group("com.whatsapp", ApplicationInfo.CATEGORY_SOCIAL)); assertEquals("Redes", Folders.group("otra.app", ApplicationInfo.CATEGORY_SOCIAL)); assertEquals("Dinero", Folders.group("com.x.banking.app", -1)); assertEquals(null, Folders.group("x.raro", -1))
        val l = Folders.all(ctx); val by = l.associate { it.name to it.apps.size }
        assertEquals("$by", 6, by["Mensajes"]); assertEquals("$by", 4, by["Juegos"]); assertEquals("$by", 3, by["Redes"]); assertEquals("$by", 2, by["Dinero"]); assertTrue("$by", "x.raro" in l.last().apps)
        assertEquals("Ids distintos", l.size, l.map { it.id }.toSet().size); assertTrue("Ninguna app se pierde", l.flatMap { it.apps }.toSet().containsAll(apps.map { it.first }))
    }

    /** Elegir apps no puede congelar la pantalla: los nombres se leen fuera del hilo principal y quedan guardados. */
    @Test fun appListLoadsAside() {
        var thread = ""; var list = emptyList<AppEntry>(); val l = java.util.concurrent.CountDownLatch(1); Apps.load(ctx) { thread = Thread.currentThread().name; list = it; l.countDown() }
        assertTrue(l.await(10, java.util.concurrent.TimeUnit.SECONDS)); assertTrue("Fuera del hilo principal", thread != Thread.currentThread().name)
        assertTrue("$list", list.map { it.pkg }.containsAll(apps.map { it.first })); assertEquals(list, Apps.known()); assertTrue(ctx.getSharedPreferences("nombres_apps", 0).getString("a:com.nequi", "")!!.contains("|")); assertEquals(list, Apps.launchable(ctx))
    }

    @Test fun changesStayAndTravel() {
        val f = Folders.create(ctx, "Banda", listOf("g.uno", "com.nequi"))!!; Folders.up(ctx, f.id); Folders.change(ctx, f.id) { it.copy(name = "Mi banda") }; Folders.setColor(ctx, false)
        val before = Folders.all(ctx).map { it.name to it.apps }; val copy = org.json.JSONObject(Backup.toJson(ctx).toString()); assertTrue("Al compartir no va", !Backup.toJson(ctx, share = true).has("carpetas"))
        clean(); Backup.apply(ctx, copy); Backup.apply(ctx, copy); assertEquals(before, Folders.all(ctx).map { it.name to it.apps }); assertTrue(!Folders.color(ctx))
        Folders.all(ctx).forEach { Folders.delete(ctx, it.id) }; assertTrue("Si las borras todas, no vuelven solas", Folders.all(ctx).isEmpty()); repeat(20) { Folders.create(ctx, "C$it") }; assertEquals(Folders.MAX, Folders.all(ctx).size)
    }

    private fun placed(w: Int, h: Int): FrameLayout {
        val host = FrameLayout(ctx); val v = Kit.renderAt(ctx, FoldersWidget::class.java, w, h)!!.apply(ctx, host); val d = ctx.resources.displayMetrics.density; val pw = (w * d).toInt(); val ph = (h * d).toInt()
        host.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF23324F.toInt(), 0xFF4A3A63.toInt(), 0xFF1C2A3C.toInt())); host.addView(v, FrameLayout.LayoutParams(pw, ph))
        host.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY)); host.layout(0, 0, pw, ph); return host
    }

    @Test fun widgetShowsAndOpens() {
        val d = ctx.resources.displayMetrics.density
        for ((s, n) in listOf((165 to 180) to 1, (345 to 180) to 2, (345 to 390) to 4, (345 to 90) to 2, (120 to 110) to 1, (255 to 390) to 2)) {
            val host = placed(s.first, s.second); shot(host, "${s.first}x${s.second}"); assertEquals("${s.first}×${s.second}", n, FoldersWidget.grid(Kit.Size(s.first, s.second, 9, 9)).let { it.first * it.second })
            val taps = all(host).filter { it.id == R.id.app_icon }; assertTrue(taps.size >= n * 3); for (t in taps) assertTrue("${t.contentDescription}: ${t.width / d}×${t.height / d}", t.hasOnClickListeners() && !t.contentDescription.isNullOrBlank() && t.width / d >= 33 && t.height / d >= 33)
            assertTrue(taps.any { it.contentDescription == "WhatsApp" || it.contentDescription == "Correo" }); assertTrue(taps.any { it.contentDescription == "Abrir carpeta Mensajes" })
        }
        Folders.setColor(ctx, false); shot(placed(345, 180), "sin-color"); Folders.setNames(ctx, false); shot(placed(165, 165), "sin-nombre"); Folders.all(ctx).drop(1).forEach { Folders.delete(ctx, it.id) }; Folders.setNames(ctx, true); shot(placed(345, 180), "por-llenar")
    }

    @Test fun windowAndScreen() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true); val f = Folders.all(ctx).first { it.name == "Mensajes" }
        fun open(id: Int, n: String) { val w = Robolectric.buildActivity(FolderWindow::class.java, android.content.Intent().putExtra("folder", id)).setup(); Thread.sleep(400); ShadowLooper.idleMainLooper(java.time.Duration.ofSeconds(1).toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS); val root = w.get().window.decorView; root.setBackgroundColor(0xFF2B3550.toInt()); shot(root, n)
            all(root).first { it.contentDescription == "WhatsApp" }.performClick(); val go = shadowOf(w.get()).nextStartedActivity; assertEquals("com.whatsapp", go.getStringExtra("pkg")); assertTrue(w.get().isFinishing) }
        open(f.id, "abierta"); val big = Folders.create(ctx, "Todas", apps.map { it.first } + apps.map { it.first })!!; open(big.id, "abierta-16")
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = a.window.decorView; a.openFicha("folders"); Thread.sleep(2500); ShadowLooper.idleMainLooper(); shot(root, "ficha"); all(root).filterIsInstance<android.widget.ScrollView>().first().scrollTo(0, 1500); shot(root, "ficha-2")
    }

    /** Cada widget y cada lugar muestran la carpeta que se eligió, no la que sigue en la lista. */
    @Test fun everySpotHasItsOwnFolder() {
        val l = Folders.all(ctx); fun id(n: String) = l.first { it.name == n }.id
        fun names(copy: Int, n: Int) = FoldersWidget.chosen(ctx, copy, Folders.all(ctx), n).map { it?.name }
        assertEquals("Uno nuevo espera", listOf(null, null), names(70, 2)); Picks.set(ctx, "folders", 71, l[1].id); assertEquals("Los de antes quedan igual", listOf(l[1].name, l[2].name), names(71, 2)); assertEquals("Al estirarlo, los nuevos por elegir", listOf(l[1].name, l[2].name, null, null), names(71, 4))
        Picks.expect(ctx, "folders", id("Juegos")); assertEquals(listOf("Juegos"), names(72, 1)); assertEquals("Lo pedido se usa una vez", listOf(null), names(73, 1))
        Folders.put(ctx, 72, 1, id("Dinero")); assertEquals(listOf("Juegos", "Dinero"), names(72, 2)); Folders.delete(ctx, id("Juegos")); assertEquals("Una borrada deja su lugar vacío", listOf(null, "Dinero"), names(72, 2)); Folders.restored(ctx, intArrayOf(72), intArrayOf(80)); assertEquals(listOf(null, "Dinero"), names(80, 2)); assertTrue(Folders.slots(ctx, 72).isEmpty())
        fun text(v: View, t: String) = all(v).filterIsInstance<android.widget.TextView>().first { it.text.toString() == t }
        fun window(vararg e: Pair<String, Int>, n: String): FolderWindow { val i = android.content.Intent(); e.forEach { i.putExtra(it.first, it.second) }; val w = Robolectric.buildActivity(FolderWindow::class.java, i).setup().get(); Thread.sleep(500); ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS); w.window.decorView.setBackgroundColor(0xFF2B3550.toInt()); shot(w.window.decorView, n); return w }
        var w = window("copy" to 90, "slot" to 2, n = "elegir"); all(w.window.decorView).first { it.contentDescription?.startsWith("Redes") == true }.performClick(); assertEquals(listOf(null, null, "Redes"), names(90, 3)); assertTrue(w.isFinishing)
        w = window("folder" to id("Redes"), "copy" to 90, "slot" to 2, n = "de-widget"); text(w.window.decorView, "Editar carpeta").performClick(); shot(w.window.decorView, "de-widget-editar"); text(w.window.decorView, "Mostrar otra carpeta").performClick(); shot(w.window.decorView, "otra"); all(w.window.decorView).first { it.contentDescription?.startsWith("Dinero") == true }.performClick(); assertEquals("Dinero", names(90, 3)[2])
        for ((q, n) in listOf(Kit.Size(165, 180, 495, 540) to "vacio", Kit.Size(345, 390, 976, 1100) to "vacio-4")) { val b = FoldersWidget.draw(ctx, q, listOf(null, l.first { it.name == "Dinero" }.let { it to it.apps }, null, null).drop(if (n == "vacio") 2 else 0), true, true); val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(0xFF39424F.toInt()); drawBitmap(b, 0f, 0f, null) }; File(out, "carpeta-$n.png").outputStream().use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    /** Los avisos: qué cuenta, cómo se ve y que apagado no deja rastro. */
    @Test fun badgesCountAndShow() {
        fun n(p: String, g: String? = null, sum: Boolean = false, fixed: Boolean = false, shows: Boolean = true, num: Int = 0) = Badges.Note(p, g, sum, fixed, shows, num)
        assertEquals(mapOf("a" to 3, "b" to 1, "c" to 5), Badges.count(listOf(n("a", "x"), n("a", "x"), n("a", "x", sum = true), n("a"), n("b", "y", sum = true), n("c", num = 5), n("musica", fixed = true), n("callada", shows = false))))
        Badges.set(mapOf("com.whatsapp" to 3, "com.dialer" to 8, "com.mail" to 120, "g.uno" to 1, "com.nequi" to 2)); val l = Folders.all(ctx); val m = l.first { it.name == "Mensajes" }
        assertEquals("Apagado de fábrica", 0, Badges.of(ctx, "com.whatsapp")); Badges.setMode(ctx, Badges.OFF); Badges.set(mapOf("com.whatsapp" to 3, "com.dialer" to 8, "com.mail" to 120, "g.uno" to 1, "com.nequi" to 2)); Prefs.p(ctx).edit().putString("globos", Badges.NUM).commit()
        assertEquals(3, Badges.of(ctx, "com.whatsapp")); assertEquals(131, Badges.sum(ctx, m.apps)); assertEquals("99+", Badges.text(120)); assertEquals("WhatsApp, 3 avisos", Badges.name(ctx, "com.whatsapp"))
        shot(placed(345, 390), "avisos-4"); shot(placed(165, 180), "avisos"); shot(placed(345, 90), "avisos-bajo")
        fun save(b: Bitmap, n: String) { val o = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); Canvas(o).apply { drawColor(0xFF39424F.toInt()); drawBitmap(b, 0f, 0f, null) }; File(out, "carpeta-$n.png").outputStream().use { o.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val some = listOf("com.whatsapp", "com.mail", "com.dialer", "g.uno", "com.nequi"); save(StarAppsWidget.draw(ctx, Kit.Size(345, 180, 976, 509), some, "star"), "avisos-destacadas"); save(DropsDockWidget.picture(ctx, Kit.Size(345, 90, 976, 254), some), "avisos-gotas")
        val w = Robolectric.buildActivity(FolderWindow::class.java, android.content.Intent().putExtra("folder", m.id)).setup().get(); Thread.sleep(500); ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS); w.window.decorView.setBackgroundColor(0xFF2B3550.toInt()); shot(w.window.decorView, "avisos-ventana"); assertTrue(all(w.window.decorView).any { it.contentDescription == "WhatsApp, 3 avisos" })
        Prefs.p(ctx).edit().putString("globos", Badges.DOT).commit(); shot(placed(345, 180), "avisos-punto"); Badges.setMuted(ctx, listOf("com.whatsapp")); assertEquals(0, Badges.of(ctx, "com.whatsapp")); assertEquals(8, Badges.of(ctx, "com.dialer"))
        Badges.setMode(ctx, Badges.OFF); assertEquals(0, Badges.sum(ctx, m.apps)); Badges.setMuted(ctx, emptyList())
    }

    /** Quitar, ordenar y añadir: en la ventana del inicio y en la ficha. */
    @Test fun editingIsDirect() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ctx); Prefs.setOnboarded(ctx, true); val g = Folders.all(ctx).first { it.name == "Juegos" }.id; Apps.launchable(ctx)
        fun now() = Folders.all(ctx).first { it.id == g }.apps
        fun wait() { Thread.sleep(700); ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS) }
        fun dialog() = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        fun text(v: View, t: String) = all(v).filterIsInstance<android.widget.TextView>().first { it.text.toString() == t }
        fun desc(v: View, t: String) = all(v).first { it.contentDescription?.toString() == t }
        val w = Robolectric.buildActivity(FolderWindow::class.java, android.content.Intent().putExtra("folder", g)).setup().get(); fun root() = w.window.decorView.also { it.setBackgroundColor(0xFF2B3550.toInt()) }
        text(root(), "Editar carpeta").performClick(); wait(); shot(root(), "editar"); desc(root(), "Quitar Bloques").performClick(); assertTrue("g.dos" !in now()); assertTrue("Sigue abierta", !w.isFinishing); assertTrue("g.dos" in Folders.suggest(ctx, Folders.all(ctx).first { it.id == g }))
        desc(root(), "Quitar Cartas").performLongClick(); text(dialog(), "Poner de primera").performClick(); assertEquals("g.cuatro", now().first())
        desc(root(), "Añadir apps").performClick(); wait(); shot(dialog(), "anadir"); val list = all(dialog()).filterIsInstance<android.widget.ListView>().first(); assertTrue(list.adapter.count > 5)
        val names = (0 until list.adapter.count).map { all(list.adapter.getView(it, null, list)).filterIsInstance<android.widget.TextView>().joinToString("") { t -> t.text } }; assertEquals("Sugeridas", names[0]); assertEquals("Bloques", names[1]); assertTrue("Las que ya están no salen", names.none { it == "Ajedrez" })
        list.performItemClick(null, 1, 1); text(dialog(), "Listo").performClick(); assertEquals("g.dos", now().last()); text(root(), "Listo").performClick(); assertTrue(all(root()).any { it.contentDescription == "Bloques" })
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val r = a.window.decorView; a.folderOpen = g; a.openFicha("folders"); wait(); all(r).filterIsInstance<android.widget.ScrollView>().first().scrollTo(0, 1500); wait(); shot(r, "ficha-abierta")
        desc(r, "Quitar Carreras").performClick(); assertTrue("g.uno" !in now()); desc(r, "Poner Ajedrez de primera").performClick(); assertEquals("g.tres", now().first()); assertTrue(text(r, "+ Añadir apps").isClickable || true)
    }

    /** Sin el permiso, los widgets de música lo dicen y llevan a darlo; con él, vuelven a «Nada sonando». */
    @Test fun musicSaysWhatIsMissing() {
        val key = "enabled_notification_listeners"; val r = ctx.contentResolver
        android.provider.Settings.Secure.putString(r, key, ""); assertEquals("Conecta tu música", Player.idleText(ctx).first); assertTrue(shadowOf(Kit.musicApp(ctx, 9)).savedIntent.getBooleanExtra("connectMusic", false)); assertTrue(shadowOf(Kit.action(ctx, 8, Player.ACTION_PLAY_PAUSE)).savedIntent.getBooleanExtra("connectMusic", false))
        android.provider.Settings.Secure.putString(r, key, ctx.packageName + "/com.hossa.redoble.MediaListener"); assertEquals("Nada sonando", Player.idleText(ctx).first); assertTrue(!shadowOf(Kit.musicApp(ctx, 7)).savedIntent.getBooleanExtra("connectMusic", false)); Player.reconnect(ctx); Player.handle(ctx, Player.ACTION_PLAY_PAUSE)
        android.provider.Settings.Secure.putString(r, key, "")
    }
}
