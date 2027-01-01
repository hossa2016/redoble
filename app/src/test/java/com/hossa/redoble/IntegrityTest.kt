package com.hossa.redoble

import android.content.Context
import android.content.pm.PackageManager
import android.content.ComponentName
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pruebas de coherencia que corren antes de cada APK: temas, escenarios, traducciones,
 * botones del panel y fondos. Atrapan errores que no rompen la compilación pero sí la app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IntegrityTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    /** El id de cada tema es su posición: Prefs guarda el número y Gallery lo usa como índice. */
    @Test fun themeIdsMatchPosition() {
        Themes.ALL.forEachIndexed { i, t -> assertEquals("Tema ${t.name}", i, t.id) }
        assertEquals(Themes.LIQUIDO, Themes.ALL.indexOfFirst { it.name == "Líquido" })
    }

    /** Todos los fondos de tema se pueden dibujar (también el de Líquido). */
    @Test fun wallpapersRender() {
        for (t in Themes.ALL) {
            val b = Themes.wallpaper(t, 90, 160)
            assertEquals(90, b.width); assertEquals(160, b.height)
        }
    }

    /** Aspecto por copia: una copia puede tener el suyo; las demás siguen el del tipo; al quitarla se borra. */
    @Test fun perCopyLook() {
        WidgetLook.reset(ctx, "pixel"); WidgetLook.reset(ctx, "pixel", 7)
        WidgetLook.setOpacity(ctx, "pixel", 50)
        WidgetLook.setOpacity(ctx, "pixel", 20, 7)
        val all = WidgetLook.alpha(ctx, "pixel", 0)
        val seven = WidgetLook.withCopy(7) { WidgetLook.alpha(ctx, "pixel", 0) }
        val eight = WidgetLook.withCopy(8) { WidgetLook.alpha(ctx, "pixel", 0) }
        assertEquals("Una copia sin aspecto propio sigue al tipo", all, eight)
        assertTrue("La copia 7 tiene su propia opacidad", seven < all)
        WidgetLook.forget(ctx, 7)
        assertEquals(all, WidgetLook.withCopy(7) { WidgetLook.alpha(ctx, "pixel", 0) })
        WidgetLook.reset(ctx, "pixel")
    }

    /** El código para compartir lleva el aspecto de cada tipo de widget (no el de cada copia) y lo restaura. */
    @Test fun shareCodeCarriesWidgetLooks() {
        WidgetLook.reset(ctx, "band"); WidgetLook.reset(ctx, "band", 9)
        WidgetLook.setCorners(ctx, "band", 20); WidgetLook.setOpacity(ctx, "band", 40, 9)
        val code = Backup.shareCode(ctx)
        WidgetLook.reset(ctx, "band")
        assertTrue(!WidgetLook.custom(ctx, "band"))
        Backup.applyCode(ctx, code)
        assertTrue("Vuelven las esquinas del tipo", WidgetLook.custom(ctx, "band"))
        assertEquals(0.20f, WidgetLook.radiusFrac(ctx, "band"), 0.001f)
        assertTrue("El aspecto de una copia no viaja", !Backup.shareCode(ctx).let { java.util.zip.GZIPInputStream(android.util.Base64.decode(it.removePrefix("GLASSBLOOM:"), android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE).inputStream()).readBytes().toString(Charsets.UTF_8) }.contains("@9"))
        WidgetLook.reset(ctx, "band"); WidgetLook.forget(ctx, 9)
    }

    /** Catálogo de fondos: toda escena tiene categoría conocida y las favoritas se marcan y desmarcan. */
    @Test fun sceneCatalog() {
        val cats = VideoScenes.CATEGORIES.map { it.first }.toSet()
        VideoScenes.ALL.forEach { assertTrue("${it.id} sin categoría", VideoScenes.category(it.id) in cats) }
        val id = VideoScenes.ALL[3].id
        assertTrue(Prefs.toggleFavScene(ctx, id)); assertTrue(id in Prefs.favScenes(ctx))
        assertTrue(!Prefs.toggleFavScene(ctx, id)); assertTrue(id !in Prefs.favScenes(ctx))
    }

    /** Fondos realistas: cada uno con miniatura, grupo, huella para comprobarlo, tamaño y textos en los tres idiomas. */
    @Test fun realisticScenesComplete() {
        val real = VideoScenes.ALL.filter { VideoScenes.real(it.id) }
        assertTrue("Hay ${real.size}", real.size >= 40)
        val i18n = ctx.assets.open("i18n.tsv").bufferedReader().readLines().map { it.substringBefore('\t') }.toSet()
        for (r in real) {
            assertTrue("${r.id} sin miniatura", VideoScenes.thumb(r.id) != null)
            assertTrue("${r.id} sin huella", r.base in VideoStore.knownNames() && VideoStore.sizeMb(r) in 0.5..8.0)
            assertTrue("${r.id} sin traducir", r.name in i18n && r.desc in i18n)
        }
        assertEquals("Ids repetidos", VideoScenes.ALL.size, VideoScenes.ALL.map { it.id }.toSet().size)
    }

    /** Las escenas retiradas no se ofrecen, y lo guardado por versiones viejas pasa a una que sí existe. */
    @Test fun retiredScenesMoveOn() {
        val sp = ctx.getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE)
        val ids = VideoScenes.ALL.map { it.id }.toSet()
        for (old in listOf("concierto", "fogata", "brasero", "chispas", "brasas", "ciudad", "ventana", "cafe", "neon", "bateria", "escenario", "cristal", "oro", "luces",
            "estallido", "ambar", "ondas", "agua", "aurora", "nieve", "hojas", "nieve_luces", "ventana_oro", "agua_copos")) {
            assertTrue("$old sigue en la lista", old !in ids && "vid_$old" !in VideoStore.knownNames())
            sp.edit().putString("liveScene", old).putString("stageScene", old).putStringSet("favScenes", setOf(old)).commit()
            assertTrue("$old -> ${Prefs.liveScene(ctx)}", Prefs.liveScene(ctx) in ids && Prefs.stageScene(ctx) in ids && Prefs.favScenes(ctx).all { it in ids })
        }
        sp.edit().remove("liveScene").remove("stageScene").remove("favScenes").commit()
        assertTrue("Las de fábrica existen", Prefs.liveScene(ctx) in ids && Prefs.stageScene(ctx) in ids)
        assertTrue("La de fábrica viene dentro de la app", VideoStore.ready(ctx, VideoScenes.find(Prefs.liveScene(ctx))))
        assertEquals("selva", Gallery.find("bosque")?.id); assertEquals("fogata", Gallery.find("fogata")?.id)
    }

    /** La versión de la tienda no trae los autos parecidos a modelos reales; la del autor los tiene todos. */
    @Test fun twoCarLists() {
        val before = Edition.ownCars
        try {
            Edition.ownCars = false; fun cars() = VideoScenes.ALL.filter { VideoScenes.category(it.id) == "autos" }.map { it.id }.toSet()
            assertEquals(setOf("r_blanco", "r_cobre", "r_angular", "r_monoplaza", "r_pickup"), cars()); assertEquals("r_blanco", Gallery.find("velocidad")?.scene); assertEquals("r_blanco", Prefs.currentScene("r_cian")); val n = VideoScenes.ALL.size
            Edition.ownCars = true; assertEquals(12, cars().size); assertEquals(n + 7, VideoScenes.ALL.size); assertEquals("r_cian", Gallery.find("velocidad")?.scene); assertEquals("r_cian", Prefs.currentScene("r_cian"))
            realisticScenesComplete(); galleryLooksValid(); sceneCatalog()
        } finally { Edition.ownCars = before }
    }

    /** Cada escenario apunta a un tema que existe y su id no se repite. */
    @Test fun galleryLooksValid() {
        val ids = HashSet<String>()
        for (l in Gallery.ALL) {
            assertTrue("Escenario ${l.id} repetido", ids.add(l.id))
            assertTrue("Escenario ${l.id}: tema ${l.theme}", l.theme in Themes.ALL.indices)
            assertTrue("Escenario ${l.id}: fondo ${l.scene}", VideoScenes.ALL.any { it.id == l.scene })
            assertEquals("Escenario ${l.id} se confunde con otro", 1, Gallery.ALL.count { it.theme == l.theme && it.scene == l.scene })
        }
    }

    /** El archivo de traducciones: 3 columnas (es, en, pt), sin vacíos ni claves repetidas. */
    @Test fun translationsWellFormed() {
        val lines = ctx.assets.open("i18n.tsv").bufferedReader().readLines().filter { it.isNotBlank() && !it.trimStart().startsWith("#") }
        val bad = ArrayList<String>()
        for (l in lines) {
            val c = l.split('\t')
            if (c.size < 3 || c[1].isBlank() || c[2].isBlank()) bad += l.take(60)
        }
        assertTrue("Filas incompletas en i18n.tsv:\n" + bad.take(10).joinToString("\n"), bad.isEmpty())
    }

    /** La clave de Tasker es estable, de 8 caracteres, y nunca viaja en una copia de ajustes. */
    @Test fun automationTokenStaysPrivate() {
        val t = Prefs.automationToken(ctx)
        assertEquals(8, t.length)
        assertEquals(t, Prefs.automationToken(ctx))
        Prefs.setAutomation(ctx, true)
        val json = Backup.toJson(ctx).getJSONObject("prefs")
        for (k in Backup.PRIVATE) assertTrue("«$k» no debe ir en la copia", !json.has(k))
        // Tampoco en el archivo que respalda Android en la nube
        val cloud = ctx.getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE)
        assertTrue(!cloud.contains("autoToken") && !cloud.contains("automation"))
    }

    /** Una clave de Tasker que llega en una copia restaurada no se reutiliza ni deja Tasker permitido. */
    @Test fun restoredTaskerTokenIsNotReused() {
        val cloud = ctx.getSharedPreferences("redoble", android.content.Context.MODE_PRIVATE)
        cloud.edit().putString("autoToken", "viejo123").putBoolean("automation", true).commit()
        assertTrue(Prefs.automationToken(ctx) != "viejo123")
        assertTrue(!Prefs.automation(ctx))
        assertTrue(!cloud.contains("autoToken") && !cloud.contains("automation"))
    }

    /** Draw.sync corre el bloque en el hilo de dibujo y espera a que termine. */
    @Test fun drawSyncRunsOnDrawThread() {
        // Desde un hilo de trabajo (como un worker): espera y corre en el hilo de dibujo
        var where: String? = null
        val t = Thread { Draw.sync(ctx, "prueba") { where = Thread.currentThread().name } }
        t.start(); t.join(10_000)
        assertTrue("sync no corrió el bloque: $where", where == "prisma-dibujo")
    }

    /** «Batería» (la del teléfono) no puede traducirse como el instrumento. */
    @Test fun batteryIsNotDrums() {
        val row = ctx.assets.open("i18n.tsv").bufferedReader().readLines().first { it.startsWith("Batería\t") }
        assertTrue(row, row.split('\t')[1] == "Battery")
    }

    /** Modo de batería: Ahorro apaga la inclinación; Equilibrado es el de fábrica. */
    @Test fun batteryModeDefaults() {
        assertTrue(Prefs.batteryMode(ctx) == "equilibrado")
        assertTrue(!Prefs.tilt(ctx))
        Prefs.setBatteryMode(ctx, "todo"); assertTrue(Prefs.tilt(ctx))
        Prefs.setBatteryMode(ctx, "ahorro"); Prefs.setTilt(ctx, true); assertTrue(!Prefs.tilt(ctx))
        Prefs.setBatteryMode(ctx, "equilibrado")
    }

    /** Los receptores exportados ignoran órdenes que no son del sistema. */
    @Test fun bootReceiverIgnoresForeignActions() {
        BootReceiver().onReceive(ctx, android.content.Intent("com.otra.app.FORZAR"))
    }

    /** Cada video descargable tiene una huella SHA-256 válida (64 hex). */
    @Test fun videoHashesWellFormed() {
        assertTrue(VideoStore.SHA256.isNotEmpty())
        for ((name, h) in VideoStore.SHA256) assertTrue("Huella de $name", h.matches(Regex("[0-9a-f]{64}")))
    }

    /** Cada botón del panel que ofrece la app está declarado en el manifiesto. */
    @Test fun tilesDeclared() {
        for ((cls, _, _) in Tiles.ALL) {
            val info = try { ctx.packageManager.getServiceInfo(ComponentName(ctx, cls), 0) } catch (e: PackageManager.NameNotFoundException) { null }
            assertTrue("Falta ${cls.simpleName} en el manifiesto", info != null)
        }
    }

    /** El cambio de nombre: los códigos y copias de Prisma siguen sirviendo, y no queda el nombre viejo a la vista. */
    @Test fun oldNameStillImports() {
        Prefs.setAccentIndex(ctx, 4); val code = Backup.shareCode(ctx); assertTrue(code.startsWith("GLASSBLOOM:"))
        Prefs.setAccentIndex(ctx, 1); val old = code.replace("GLASSBLOOM:", "PRISMA:")
        assertEquals(old, Backup.CODE.find("Usa este: $old gracias")?.value); Backup.applyCode(ctx, old); assertEquals(4, Prefs.accentIndex(ctx))
        val full = Backup.toJson(ctx); Prefs.setAccentIndex(ctx, 1); Backup.apply(ctx, full); assertEquals(4, Prefs.accentIndex(ctx)); Prefs.setAccentIndex(ctx, 0)
        val seen = ctx.assets.open("i18n.tsv").bufferedReader().readLines().filter { Regex("prisma", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        assertTrue("Queda el nombre viejo: $seen", seen.isEmpty()); assertEquals("com.hossa.glassbloom", ctx.packageName); assertEquals("Glassbloom", ctx.getString(R.string.app_name))
    }
}
