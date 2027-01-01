package com.hossa.redoble

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

object Prefs {
    /** Apps guardadas (hasta 2 filas de 4). */
    const val SLOTS = 8

    val ACCENTS = intArrayOf(
        Color.parseColor("#E24B4A"), // Rojo
        Color.parseColor("#378ADD"), // Azul
        Color.parseColor("#D3D1C7"), // Plata
        Color.parseColor("#B93A31"), // Rojo rock
        Color.parseColor("#E8A33D"), // Ámbar
        Color.parseColor("#5FD07A"), // Verde vúmetro
        Color.parseColor("#FF6A2B"), // Naranja fuego
        Color.parseColor("#C6F03D"), // Lima neón (antes Morado neón: mismo lugar para no mover los guardados)
        Color.parseColor("#3FD0E0"), // Cian eléctrico
        Color.parseColor("#9DB8A0"), // Salvia (antes Rojo neón: había 4 rojos; mismo lugar para no mover los guardados)
        Color.parseColor("#C9A97A"), // Arena (nuevo, al final; distinto de Plata)
        Color.parseColor("#B79CFF")  // Lila (al final, para no mover los guardados)
    )
    val NAMES = arrayOf("Carmín", "Azul", "Plata", "Rojo rock", "Ámbar", "Verde vúmetro",
        "Naranja fuego", "Lima neón", "Cian eléctrico", "Salvia", "Arena", "Lila")

    // Apps por defecto (solo se muestran si están instaladas)
    private val DEFAULT_APPS = listOf(
        listOf("com.android.chrome"),
        listOf("com.whatsapp"),
        listOf("com.google.android.youtube"),
        listOf("com.spotify.music", "com.google.android.apps.youtube.music"),
        listOf("com.android.camera", "com.google.android.GoogleCamera"),
        listOf("com.google.android.apps.messaging", "com.android.mms"),
        listOf("com.google.android.gm"),
        listOf("com.google.android.apps.maps")
    )

    /** Archivo de ajustes. Público para las funciones de la app que leen y además consultan otras piezas (PrefsApp.kt). */
    fun p(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("redoble", Context.MODE_PRIVATE)

    fun accentIndex(ctx: Context) = p(ctx).getInt("accent", 0)
    fun setAccentIndex(ctx: Context, i: Int) = p(ctx).edit().putInt("accent", i).apply()

    /** 0 = silueta (como ahora, en un solo tono), 1 = color original de cada app */
    fun iconMode(ctx: Context) = p(ctx).getInt("iconMode", 0)
    fun setIconMode(ctx: Context, v: Int) = p(ctx).edit().putInt("iconMode", v).apply()
    /** Íconos a color (original o cristal): usan el tamaño grande. */
    fun originalIcons(ctx: Context) = iconMode(ctx) == 1 || iconMode(ctx) == 3

    fun dim(ctx: Context) = p(ctx).getInt("dim", 40)
    fun setDim(ctx: Context, v: Int) = p(ctx).edit().putInt("dim", v).apply()

    /** 0 = recortar (llenar la pantalla), 1 = foto completa */
    fun wpMode(ctx: Context) = p(ctx).getInt("wpMode", 1)
    fun setWpMode(ctx: Context, v: Int) = p(ctx).edit().putInt("wpMode", v).apply()
    fun wpPos(ctx: Context) = p(ctx).getInt("wpPos", 50)
    fun setWpPos(ctx: Context, v: Int) = p(ctx).edit().putInt("wpPos", v).apply()
    fun wpZoom(ctx: Context) = p(ctx).getInt("wpZoom", 0)
    fun setWpZoom(ctx: Context, v: Int) = p(ctx).edit().putInt("wpZoom", v).apply()

    /** Reproductor: true = solo tu app de música; false = cualquier app de música. */
    fun onlyMusicApp(ctx: Context) = p(ctx).getBoolean("onlyRockPlay", false)
    fun setOnlyMusicApp(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("onlyRockPlay", v).apply()

    fun setMusicApp(ctx: Context, pkg: String) = p(ctx).edit().putString("musicApp", pkg).apply()

    // ---- Tema y distribución ----
    fun theme(ctx: Context) = p(ctx).getInt("theme", 0)
    /** Regla del Setlist del Día en pausa (firma de la regla que estaba activa al elegir a mano). */
    fun rulePause(ctx: Context) = p(ctx).getString("rulePause", "") ?: ""

    /** completo | musica | minimal | custom */
    /** Apps por fila en el widget: 3 o 4. */
    fun perRow(ctx: Context) = if (p(ctx).getInt("perRow", 3) == 4) 4 else 3
    fun setPerRow(ctx: Context, n: Int) = p(ctx).edit().putInt("perRow", n).apply()
    /** Filas de apps: 0, 1 o 2 (se guarda como antes: 0, 3 o 6). */
    fun appRows(ctx: Context) = appsCount(ctx).let { if (it <= 0) 0 else if (it <= 3) 1 else 2 }
    /** Lugares que se usan con la forma elegida (6 con 3 por fila, 8 con 4). */
    fun usedSlots(ctx: Context) = perRow(ctx) * 2
    fun preset(ctx: Context) = p(ctx).getString("preset", "completo") ?: "completo"
    val ELEMENTS = listOf("dia", "hora", "clima", "manana", "bateria", "player", "fecha")

    // ---- Editor visual (16.0): orden, tamaño, color y letra de cada parte del widget Completo ----
    val BLOCKS = listOf("head", "player", "apps")
    val HEAD_PARTS = listOf("dia", "hora", "fecha", "clima", "bateria")
    private fun order(ctx: Context, key: String, def: List<String>): List<String> {
        val got = (p(ctx).getString(key, null) ?: "").split(",").filter { it in def }.distinct()
        return got + def.filter { it !in got }
    }
    fun blockOrder(ctx: Context) = order(ctx, "ordenBloques", BLOCKS)
    fun headOrder(ctx: Context) = order(ctx, "ordenCabecera", HEAD_PARTS)
    fun setBlockOrder(ctx: Context, l: List<String>) = p(ctx).edit().putString("ordenBloques", l.joinToString(",")).apply()
    fun setHeadOrder(ctx: Context, l: List<String>) = p(ctx).edit().putString("ordenCabecera", l.joinToString(",")).apply()
    /** Tamaño de una parte: 0,7 a 1,5 (1 = el del tema). */
    fun partScale(ctx: Context, part: String) = p(ctx).getFloat("es_$part", 1f).coerceIn(0.7f, 1.5f)
    fun setPartScale(ctx: Context, part: String, v: Float) = p(ctx).edit().putFloat("es_$part", v).apply()
    /** Color de una parte (0 = el del tema). */
    fun partColor(ctx: Context, part: String) = p(ctx).getInt("ec_$part", 0)
    fun setPartColor(ctx: Context, part: String, v: Int) = p(ctx).edit().putInt("ec_$part", v).apply()
    /** Letra de una parte: nombre del Taller de Afiches ("tema" = la del widget). */
    fun partFont(ctx: Context, part: String) = p(ctx).getString("ef_$part", "tema") ?: "tema"
    fun setPartFont(ctx: Context, part: String, v: String) = p(ctx).edit().putString("ef_$part", v).apply()
    val EDIT_PARTS = listOf("dia", "hora", "fecha", "clima", "bateria", "player", "apps")
    /** ¿Hay algo cambiado en el editor visual? */
    fun editorTouched(ctx: Context): Boolean {
        val all = p(ctx).all
        return all.containsKey("ordenBloques") || all.containsKey("ordenCabecera") ||
            EDIT_PARTS.any { all.containsKey("es_$it") || all.containsKey("ec_$it") || all.containsKey("ef_$it") }
    }
    fun resetEditor(ctx: Context) {
        val e = p(ctx).edit().remove("ordenBloques").remove("ordenCabecera")
        EDIT_PARTS.forEach { e.remove("es_$it").remove("ec_$it").remove("ef_$it") }
        e.apply()
    }
    /** Lo que eligió el usuario, sin las reglas automáticas (p. ej. audífonos). */
    fun elRaw(ctx: Context, key: String) = p(ctx).getBoolean("el_$key", true)
    fun setEl(ctx: Context, key: String, v: Boolean) =
        p(ctx).edit().putBoolean("el_$key", v).putString("preset", "custom").apply()
    fun appsCount(ctx: Context) = p(ctx).getInt("appsCount", 6)
    fun setAppsCount(ctx: Context, n: Int) =
        p(ctx).edit().putInt("appsCount", n).putString("preset", "custom").apply()
    // ---- Colores de fondo ----
    /** Estilo: "orig" (como está), "fade" (desvanecido) o "solid" (fijo). */
    fun wallStyle(ctx: Context) = p(ctx).getString("wallStyle", "orig") ?: "orig"
    /** Fondo fijo de cristal elegido (con wallStyle "cristal"). */
    fun stillWall(ctx: Context) = p(ctx).getString("stillWall", "") ?: ""
    fun setStillWall(ctx: Context, id: String) = p(ctx).edit().putString("stillWall", id).apply()
    fun setWallStyle(ctx: Context, s: String) = p(ctx).edit().putString("wallStyle", s).apply()
    fun wallColor(ctx: Context) = p(ctx).getInt("wallColor", 0)
    fun setWallColor(ctx: Context, c: Int) = p(ctx).edit().putInt("wallColor", c).apply()
    fun widgetStyle(ctx: Context) = p(ctx).getString("widgetStyle", "orig") ?: "orig"
    fun setWidgetStyle(ctx: Context, s: String) = p(ctx).edit().putString("widgetStyle", s).apply()
    fun widgetColor(ctx: Context) = p(ctx).getInt("widgetColor", 0)
    fun setWidgetColor(ctx: Context, c: Int) = p(ctx).edit().putInt("widgetColor", c).apply()

    val DARK_TONES = listOf("#0E3B5C", "#0B4F57", "#0F4A33", "#5A1622", "#6B3A1E", "#6E5520", "#24343B", "#2A2A2E", "#3B2358", "#2A2A66")
        .map { android.graphics.Color.parseColor(it) }
    val LIGHT_TONES = listOf("#F2C6D2", "#D6DCE0", "#C6EBD9", "#C7E2F5", "#F7D3BC", "#F3EBD8", "#E4D9CC", "#CFDCC8", "#DCCBF5", "#CFD0F7")
        .map { android.graphics.Color.parseColor(it) }

    /**
     * Actualización en vivo (servicio en primer plano): batería al instante y hora
     * con la letra del tema. Apagado: sin notificación fija; la hora usa el reloj
     * del sistema y la batería se actualiza cada 15 minutos.
     */
    fun liveUpdates(ctx: Context): Boolean {
        val sp = p(ctx)
        // Instalaciones nuevas: apagada (sin servicio en primer plano). Quien ya usaba la app: encendida, como antes.
        if (!sp.contains("liveUpdates")) {
            // Se decide una sola vez y se guarda, para que elegir tema después no lo cambie
            val existing = sp.contains("theme") || sp.contains("preset")
            sp.edit().putBoolean("liveUpdates", existing).apply()
            return existing
        }
        return sp.getBoolean("liveUpdates", false)
    }
    fun setLiveUpdates(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("liveUpdates", v).apply()

    /** Reproductor justo debajo del clima (true) o abajo, junto a las apps (false). */
    fun playerTop(ctx: Context) = p(ctx).getBoolean("playerTop", false)
    fun setPlayerTop(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("playerTop", v).apply()

    /** Escena del fondo animado de video (fogata, brasero, chispas, ciudad, cafe, ventana). */
    /** Secciones de la configuración que el usuario dejó abiertas. */
    fun openSections(ctx: Context): Set<String> =
        p(ctx).getStringSet("openSections", null) ?: setOf("tema")   // la primera vez, Tema abierto
    fun setOpenSections(ctx: Context, v: Set<String>) = p(ctx).edit().putStringSet("openSections", HashSet(v)).apply()
    /** Pestaña de la configuración: 0 Estilo, 1 Contenido, 2 Widgets, 3 App. */
    fun settingsTab(ctx: Context): Int = p(ctx).getInt("settingsTab", 0).coerceIn(0, 3)
    fun setSettingsTab(ctx: Context, v: Int) = p(ctx).edit().putInt("settingsTab", v).apply()
    /** Aspecto de la app: "negro", "oscuro" (de fábrica), "colorido" o "claro". Lee la elección de versiones anteriores («uiMode»). */
    fun appLook(ctx: Context): String = p(ctx).getString("appLook", null) ?: if (p(ctx).getString("uiMode", "dark") == "light") "claro" else "oscuro"
    fun setAppLook(ctx: Context, v: String, light: Boolean) = p(ctx).edit().putString("appLook", v).putBoolean("appLookAuto", false)
        .apply { if (!light) putString("appLookDark", v) }.apply()
    /** Claro de día y oscuro de noche, según el teléfono. */
    fun appLookAuto(ctx: Context): Boolean = p(ctx).getBoolean("appLookAuto", p(ctx).getString("uiMode", "dark") == "system")
    fun setAppLookAuto(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("appLookAuto", on).apply()
    fun appLookDark(ctx: Context): String = p(ctx).getString("appLookDark", "oscuro") ?: "oscuro"
    /** Escenas favoritas del fondo animado (ids). */
    fun favScenes(ctx: Context): Set<String> = p(ctx).getStringSet("favScenes", emptySet())?.map { currentScene(it) }?.toSet() ?: emptySet()
    fun toggleFavScene(ctx: Context, id: String): Boolean {
        val s = favScenes(ctx).toMutableSet(); val on = s.add(id); if (!on) s.remove(id)
        p(ctx).edit().putStringSet("favScenes", s).apply(); return on
    }
    /** Filtro del catálogo: "" todas, "fav" favoritas o una categoría. */
    fun sceneFilter(ctx: Context) = p(ctx).getString("sceneFilter", "") ?: ""
    fun setSceneFilter(ctx: Context, v: String) = p(ctx).edit().putString("sceneFilter", v).apply()

    /** Escenas retiradas y la que ocupa su lugar (19.33.0 y 19.41.0). */
    private val RETIRED_SCENES = mapOf(
        "concierto" to "r_bateria", "fogata" to "r_fogata", "brasero" to "r_fogata", "chispas" to "r_brasas", "brasas" to "r_brasas",
        "ciudad" to "r_ventana", "ventana" to "r_ventana", "cafe" to "r_lluviacafe", "neon" to "r_ciudad", "bateria" to "r_bateria",
        "escenario" to "r_bateria", "cristal" to "pliegues", "oro" to "r_casa", "luces" to "anillos", "estallido" to "facetas",
        "ambar" to "facetas", "ondas" to "r_playa", "agua" to "r_playa", "aurora" to "r_ciervo", "nieve" to "r_artico",
        "hojas" to "r_jardin", "nieve_luces" to "r_artico", "ventana_oro" to "r_ventana", "agua_copos" to "r_playa")
    /** La escena vigente para un id guardado (ajustes, copias o códigos compartidos de versiones viejas). */
    fun currentScene(id: String): String = RETIRED_SCENES[id] ?: if (!Edition.ownCars && id in Edition.OWN_CARS) "r_blanco" else id

    fun liveScene(ctx: Context) = currentScene(p(ctx).getString("liveScene", "r_fogata") ?: "r_fogata")

    fun setOnboarded(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("onboarded", v).apply()

    /** Si sonaba música en el último redibujo (sobrevive aunque el proceso muera). */
    fun lastPlaying(ctx: Context) = p(ctx).getBoolean("lastPlaying", false)
    fun setLastPlaying(ctx: Context, v: Boolean) { if (lastPlaying(ctx) != v) p(ctx).edit().putBoolean("lastPlaying", v).apply() }

    /** Dibujar los textos con las letras del tema (como imagen). */
    fun themeFonts(ctx: Context) = p(ctx).getBoolean("themeFonts", true)
    fun setThemeFonts(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("themeFonts", on).apply()
    /**
     * Hora, día y fecha con la letra del tema. Apagado por defecto: así se usa el
     * reloj del sistema, que avanza solo aunque HyperOS cierre la app.
     */
    fun themeClock(ctx: Context) = p(ctx).getBoolean("themeClock", false)
    fun setThemeClock(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("themeClock", on).apply()
    /** Fondo del protector de pantalla: "wall" (el elegido, oscurecido), "black" o "orb" (esfera de cristal). */
    fun dreamBg(ctx: Context) = p(ctx).getString("dreamBg", "wall") ?: "wall"
    fun setDreamBg(ctx: Context, v: String) = p(ctx).edit().putString("dreamBg", v).apply()
    /** Tema que había antes de activar Líquido desde el panel (para volver a él). */
    /** Siempre activa: minutos sin cargador antes de apagarse sola (0 = sin límite). */
    fun aodMinutes(ctx: Context) = p(ctx).getInt("aodMinutes", 10)
    fun setAodMinutes(ctx: Context, v: Int) = p(ctx).edit().putInt("aodMinutes", v).apply()
    fun prevTheme(ctx: Context) = p(ctx).getInt("prevTheme", 0)
    fun setPrevTheme(ctx: Context, v: Int) = p(ctx).edit().putInt("prevTheme", v).apply()

    /** El reproductor toma el color de la carátula de cada canción. */
    fun coverColor(ctx: Context) = p(ctx).getBoolean("coverColor", true)
    fun setCoverColor(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("coverColor", on).apply()
    fun setPlayerLarge(ctx: Context, v: Boolean) =
        p(ctx).edit().putBoolean("playerLarge", v).putString("preset", "custom").apply()

    fun applyPreset(ctx: Context, name: String) {
        val off = when (name) {
            "musica" -> setOf("manana", "bateria")
            // Mínimo conserva el reproductor (compacto): es una app para melómanos
            "minimal" -> setOf("manana", "bateria")
            else -> emptySet()
        }
        val e = p(ctx).edit().putString("preset", name)
        ELEMENTS.forEach { e.putBoolean("el_$it", it !in off) }
        e.putInt("appsCount", if (name == "completo") 6 else 3)
        e.putBoolean("playerLarge", name == "musica")
        // Una plantilla parte de cero: también quita lo hecho en el editor
        e.remove("ordenBloques").remove("ordenCabecera").putBoolean("playerTop", false)
        EDIT_PARTS.forEach { e.remove("es_$it").remove("ec_$it").remove("ef_$it") }
        e.apply()
    }

    fun playerDismissed(ctx: Context) = p(ctx).getString("playerDismissed", "") ?: ""
    fun setPlayerDismissed(ctx: Context, v: String) = p(ctx).edit().putString("playerDismissed", v).apply()

    fun city(ctx: Context) = p(ctx).getString("city", "") ?: ""
    fun lat(ctx: Context) = p(ctx).getFloat("lat", Float.NaN)
    fun lon(ctx: Context) = p(ctx).getFloat("lon", Float.NaN)
    fun setCity(ctx: Context, name: String, lat: Double, lon: Double) =
        p(ctx).edit().putString("city", name).putFloat("lat", lat.toFloat())
            .putFloat("lon", lon.toFloat()).remove("wxNow").remove("wxTomorrow").remove("wxAt").apply()

    /** La ciudad sale de la ubicación del teléfono y la sigue al viajar. */
    fun cityAuto(ctx: Context) = p(ctx).getBoolean("cityAuto", false)
    fun setCityAuto(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("cityAuto", on).apply()

    fun weatherNow(ctx: Context) = p(ctx).getString("wxNow", "") ?: ""
    fun weatherTomorrow(ctx: Context) = p(ctx).getString("wxTomorrow", "") ?: ""
    fun weatherCode(ctx: Context) = p(ctx).getInt("wxCode", -1)
    fun weatherTemp(ctx: Context) = p(ctx).getInt("wxTemp", 0)
    fun weatherDesc(ctx: Context) = p(ctx).getString("wxDesc", "") ?: ""
    fun setWeatherExtra(ctx: Context, code: Int, temp: Int, desc: String) = p(ctx).edit()
        .putInt("wxCode", code).putInt("wxTemp", temp).putString("wxDesc", desc).apply()
    fun weatherAt(ctx: Context) = p(ctx).getLong("wxAt", 0L)
    /** Setlist del Día: reglas automáticas. */
    fun ruleRain(ctx: Context) = p(ctx).getBoolean("ruleRain", false)
    fun ruleNight(ctx: Context) = p(ctx).getBoolean("ruleNight", false)
    fun ruleHeadphones(ctx: Context) = p(ctx).getBoolean("ruleHeadphones", false)
    fun setRule(ctx: Context, key: String, v: Boolean) = p(ctx).edit().putBoolean(key, v).apply()
    fun ruleWeekend(ctx: Context) = p(ctx).getBoolean("ruleWeekend", false)
    fun ruleGig(ctx: Context) = p(ctx).getBoolean("ruleGig", false)
    fun ruleCalm(ctx: Context) = p(ctx).getBoolean("ruleCalm", false)
    fun weeklyPoster(ctx: Context) = p(ctx).getBoolean("weeklyPoster", true)
    fun setWeeklyPoster(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("weeklyPoster", on).apply()
    fun posterSent(ctx: Context) = p(ctx).getString("posterSent", "") ?: ""
    fun setPosterSent(ctx: Context, k: String) = p(ctx).edit().putString("posterSent", k).apply()
    /** Preferencias que nunca viajan en la copia en la nube ni al teléfono nuevo (clave de Tasker). */
    private fun local(ctx: Context): SharedPreferences {
        val l = ctx.getSharedPreferences("prisma_local", Context.MODE_PRIVATE)
        // Paso único: la clave y el permiso de Tasker salen del archivo que sí se respalda.
        // No se copian: pueden venir de una copia restaurada en otro teléfono. Se pide permitir Tasker
        // otra vez y la clave nueva se genera al pedirla.
        val old = p(ctx)
        if (old.contains("autoToken") || old.contains("automation")) old.edit().remove("autoToken").remove("automation").commit()
        return l
    }
    /** Atajos para Tasker: apagados hasta que la persona los permita. */
    fun automation(ctx: Context) = local(ctx).getBoolean("automation", false)
    fun setAutomation(ctx: Context, on: Boolean) = local(ctx).edit().putBoolean("automation", on).apply()
    /** Clave que Tasker debe enviar en el extra "token": otras apps no pueden mandar órdenes ni bloquearlas. */
    fun automationToken(ctx: Context): String = local(ctx).getString("autoToken", null) ?: run {
        val t = java.util.UUID.randomUUID().toString().replace("-", "").take(8)
        local(ctx).edit().putString("autoToken", t).apply(); t
    }
    /** Modo confiable: cuándo se dibujó el widget por última vez. */
    /** La actualización en vivo quedó pausada porque Android no dejó arrancarla desde segundo plano. */
    fun livePaused(ctx: Context) = p(ctx).getBoolean("livePaused", false)
    fun setLivePaused(ctx: Context, v: Boolean) { if (livePaused(ctx) != v) p(ctx).edit().putBoolean("livePaused", v).apply() }
    // Último dibujo: en memoria cada minuto, en disco cada 5 min (no 1.440 escrituras al día; el Guardián avisa a los 10)
    @Volatile private var lastDrawMem = 0L
    @Volatile private var lastDrawSaved = 0L
    fun lastDraw(ctx: Context) = maxOf(lastDrawMem, p(ctx).getLong("lastDraw", 0L))
    fun setLastDraw(ctx: Context) {
        val now = System.currentTimeMillis()
        lastDrawMem = now
        if (now - lastDrawSaved > 5 * 60_000L) { lastDrawSaved = now; p(ctx).edit().putLong("lastDraw", now).apply() }
    }
    /** Color de acento tomado del fondo (0 = apagado). */
    fun bgAccent(ctx: Context) = p(ctx).getInt("bgAccent", 0)
    fun setBgAccent(ctx: Context, c: Int) = p(ctx).edit().putInt("bgAccent", c).apply()
    /** Encore: fechas especiales "MM-dd;texto|…". */
    fun encore(ctx: Context) = p(ctx).getString("encore", "") ?: ""
    fun setEncore(ctx: Context, v: String) = p(ctx).edit().putString("encore", v).apply()
    /** Batería «hasta el 11» al llegar al 100 % cargando. */
    fun amp11(ctx: Context) = true  // «hasta el 11»: un guiño siempre activo
    fun setAmp11(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("amp11", v).apply()
    /** Días distintos en que se abrió la app (para pedir la reseña una sola vez, al tercer día). */
    fun markDayUsed(ctx: Context): Int {
        val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        val set = HashSet(p(ctx).getStringSet("daysUsed", emptySet()) ?: emptySet())
        if (set.add(today)) p(ctx).edit().putStringSet("daysUsed", if (set.size > 5) HashSet(set.sorted().takeLast(5)) else set).apply()
        return set.size
    }
    fun reviewAsked(ctx: Context) = p(ctx).getBoolean("reviewAsked", false)
    fun setReviewAsked(ctx: Context) = p(ctx).edit().putBoolean("reviewAsked", true).apply()
    /** Taller de Afiches: letra propia ("tema" = la del tema). */
    fun workshopFont(ctx: Context) = p(ctx).getString("workshopFont", "tema") ?: "tema"
    fun setWorkshopFont(ctx: Context, v: String) = p(ctx).edit().putString("workshopFont", v).apply()
    /** Piel del reproductor: "normal", "vinilo" o "casete". */
    fun playerSkin(ctx: Context) = p(ctx).getString("playerSkin", "normal") ?: "normal"
    fun setPlayerSkin(ctx: Context, v: String) = p(ctx).edit().putString("playerSkin", v).apply()
    /** Idioma de la app y del widget: "auto" (el del teléfono), "es", "en" o "pt". */
    fun lang(ctx: Context) = p(ctx).getString("lang", "auto") ?: "auto"
    fun setLang(ctx: Context, v: String) = p(ctx).edit().putString("lang", v).apply()
    /** Bitácora de Gira: historial de escucha solo en el teléfono. */
    fun tourLog(ctx: Context) = p(ctx).getBoolean("tourLogOn", false)
    fun setTourLog(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("tourLogOn", v).apply()
    /** Hora en que «Bajar el Telón» pausa la música (0 = sin temporizador). */
    fun sleepAt(ctx: Context) = p(ctx).getLong("sleepAt", 0L)
    fun setSleepAt(ctx: Context, v: Long) = p(ctx).edit().putLong("sleepAt", v).apply()
    /** Escenario Vivo: con música, el fondo animado pasa a una escena de concierto. */
    fun liveStage(ctx: Context) = p(ctx).getBoolean("liveStage", false)
    fun setLiveStage(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("liveStage", v).apply()
    /** Versión de la app con la que se dibujaron los widgets por última vez. */
    // Glassbloom Plus (Plus.kt): compra en Play y prueba de 3 días
    fun plusOwned(ctx: Context) = p(ctx).getBoolean("plusOwned", false)
    fun setPlusOwned(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("plusOwned", v).apply()
    fun plusTrialStart(ctx: Context) = p(ctx).getLong("plusTrialStart", 0L)
    fun setPlusTrialStart(ctx: Context, v: Long) = p(ctx).edit().putLong("plusTrialStart", v).apply()

    fun drawnVersion(ctx: Context) = p(ctx).getLong("drawnVersion", 0L)
    fun setDrawnVersion(ctx: Context, v: Long) = p(ctx).edit().putLong("drawnVersion", v).apply()
    /** Intensidad del vidrio líquido: 0 Sutil, 1 Marcado (de fábrica), 2 Extremo. */
    fun glassLevel(ctx: Context) = p(ctx).getInt("glassLevel", 1)
    fun setGlassLevel(ctx: Context, v: Int) = p(ctx).edit().putInt("glassLevel", v.coerceIn(0, 2)).apply()
    /** Color del vidrio líquido: "fondo" (de fábrica), "neutro" o "azul" (GlassTint). */
    fun glassTint(ctx: Context): String = p(ctx).getString("glassTint", "fondo") ?: "fondo"
    fun setGlassTint(ctx: Context, v: String) = p(ctx).edit().putString("glassTint", v).apply()
    /** Modo de batería: "ahorro" (fondo quieto, sin inclinación ni hora en vivo), "equilibrado" (24 cuadros) o "todo". */
    fun batteryMode(ctx: Context): String = p(ctx).getString("batteryMode", "equilibrado") ?: "equilibrado"
    fun setBatteryMode(ctx: Context, v: String) = p(ctx).edit().putString("batteryMode", v).apply()
    /** La hora en vivo estaba encendida al pasar a Ligero (vuelve al salir). */
    fun liveBeforeLight(ctx: Context) = p(ctx).getBoolean("liveBeforeLight", false)
    fun setLiveBeforeLight(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("liveBeforeLight", v).apply()
    /** El fondo se mueve al inclinar el teléfono (usa el sensor de gravedad). Por defecto, solo en «Todo». */
    fun tilt(ctx: Context) = batteryMode(ctx) != "ahorro" && p(ctx).getBoolean("tilt", batteryMode(ctx) == "todo")
    fun setTilt(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("tilt", v).apply()
    /** Inicio: la invitación a «Recordar lo que escucho» se descartó. */
    fun pulseDismissed(ctx: Context) = p(ctx).getBoolean("pulseDismissed", false)
    fun setPulseDismissed(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("pulseDismissed", v).apply()
    /** Los colores del sistema siguen la carátula (a través del fondo animado). */
    fun systemFollowsSong(ctx: Context) = p(ctx).getBoolean("systemFollowsSong", false)
    fun setSystemFollowsSong(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("systemFollowsSong", v).apply()
    fun stageScene(ctx: Context) = currentScene(p(ctx).getString("stageScene", "r_bateria") ?: "r_bateria")
    fun setStageScene(ctx: Context, v: String) = p(ctx).edit().putString("stageScene", v).apply()
    /** El color de la carátula pinta todo el widget mientras suena música. */
    fun coverAll(ctx: Context) = p(ctx).getBoolean("coverAll", false)
    fun setCoverAll(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("coverAll", v).apply()
    /** Color de acento del sistema (Material You, Android 12+). */
    fun systemAccent(ctx: Context) = p(ctx).getBoolean("systemAccent", false) && android.os.Build.VERSION.SDK_INT >= 31
    fun setSystemAccent(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("systemAccent", v).apply()
    /** Cabecera: fecha estilo cartel, próxima alarma y próximo evento. */
    fun poster(ctx: Context) = p(ctx).getBoolean("poster", false)
    fun setPoster(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("poster", v).apply()
    fun showAlarm(ctx: Context) = p(ctx).getBoolean("showAlarm", false)
    fun setShowAlarm(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("showAlarm", v).apply()
    fun showAgenda(ctx: Context) = p(ctx).getBoolean("showAgenda", false)
    fun setShowAgenda(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("showAgenda", v).apply()
    /** Temperatura en grados Fahrenheit (si no, Celsius). */
    fun tempF(ctx: Context) = p(ctx).getBoolean("tempF", false)
    fun setTempF(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("tempF", v).remove("wxAt").apply()
    fun rockVoiceOld(ctx: Context) = p(ctx).getBoolean("rockVoice", false)
    fun setRockVoice(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("rockVoice", v).apply()
    /** Pronóstico de los próximos días: "día;código;mín;máx" separados por "|". */
    fun forecast(ctx: Context) = p(ctx).getString("wxForecast", "") ?: ""
    fun setForecast(ctx: Context, v: String) = p(ctx).edit().putString("wxForecast", v).apply()
    /** Amanecer y atardecer de hoy ("06:02", "18:11"). */
    fun sunTimes(ctx: Context) = (p(ctx).getString("wxSunrise", "") ?: "") to (p(ctx).getString("wxSunset", "") ?: "")
    fun setSunTimes(ctx: Context, rise: String, set: String) = p(ctx).edit().putString("wxSunrise", rise).putString("wxSunset", set).apply()
    fun setWeather(ctx: Context, now: String, tomorrow: String) = p(ctx).edit()
        .putString("wxNow", now).putString("wxTomorrow", tomorrow)
        .putLong("wxAt", System.currentTimeMillis()).apply()

    /** Clave de una app según el grupo: 0 = «Mis apps» (las de siempre), 1 y 2 = otros grupos. */
    private fun gk(group: Int, base: String) = if (group == 0) base else "g${group}_$base"

    fun app(ctx: Context, slot: Int, group: Int = 0): String {
        val prefs = p(ctx)
        val key = gk(group, "app$slot")
        if (prefs.contains(key)) return prefs.getString(key, "") ?: ""
        if (group != 0) return ""
        val pm = ctx.packageManager
        val found = DEFAULT_APPS.getOrNull(slot)
            ?.firstOrNull { pm.getLaunchIntentForPackage(it) != null } ?: ""
        prefs.edit().putString(key, found).apply()
        return found
    }

    /** Sube las apps a los primeros lugares (sin huecos); devuelve true si movió algo. */
    fun compactApps(ctx: Context, group: Int, count: Int): Boolean {
        val items = (0 until count).map { app(ctx, it, group) to label(ctx, it, group) }
        val filled = items.filter { it.first.isNotBlank() }
        val hasGap = items.indexOfFirst { it.first.isBlank() }.let { g -> g >= 0 && items.drop(g).any { it.first.isNotBlank() } }
        if (!hasGap) return false
        for (k in 0 until count) {
            val (pkg, lbl) = filled.getOrNull(k) ?: ("" to "")
            setApp(ctx, k, pkg, group); setLabel(ctx, k, lbl, group)
        }
        return true
    }

    /** Lee el lugar tal cual (sin poner apps por defecto en los lugares nunca usados). */
    fun rawApp(ctx: Context, slot: Int, group: Int = 0): String =
        p(ctx).getString(gk(group, "app$slot"), "") ?: ""

    fun setApp(ctx: Context, slot: Int, pkg: String, group: Int = 0) =
        p(ctx).edit().putString(gk(group, "app$slot"), pkg).remove(gk(group, "label$slot")).apply()

    /** Nombre corto opcional para el acceso; si no hay, se usa el nombre de la app. */
    fun label(ctx: Context, slot: Int, group: Int = 0): String? =
        p(ctx).getString(gk(group, "label$slot"), null)?.takeIf { it.isNotBlank() }
    fun setLabel(ctx: Context, slot: Int, name: String?, group: Int = 0) = p(ctx).edit().apply {
        val k = gk(group, "label$slot")
        if (name.isNullOrBlank()) remove(k) else putString(k, name.trim())
    }.apply()

    fun displayName(ctx: Context, slot: Int, group: Int = 0): String {
        val pkg = app(ctx, slot, group)
        return label(ctx, slot, group) ?: if (pkg.isBlank()) "" else Apps.label(ctx, pkg)
    }

    // ---------------------------------------------------------------- widgets por separado

    /** Lugares de cada grupo de apps (el widget de Apps muestra hasta 4 filas de 5). */
    const val GROUP_SLOTS = 20
    val GROUP_NAMES = listOf("Mis apps", "Grupo 2", "Grupo 3")

    /** Widget Hora y clima: qué datos muestra (la hora siempre). */
    fun cw(ctx: Context, el: String) = p(ctx).getBoolean("cw_$el", true)
    fun setCw(ctx: Context, el: String, on: Boolean) = p(ctx).edit().putBoolean("cw_$el", on).apply()

    /** Widget Reproductor: sin música, "last" (la última canción) o "none" («Nada sonando»). */
    fun pwIdle(ctx: Context) = p(ctx).getString("pwIdle", "last") ?: "last"
    fun setPwIdle(ctx: Context, v: String) = p(ctx).edit().putString("pwIdle", v).apply()
    fun lastSong(ctx: Context): Triple<String, String, String> = p(ctx).let {
        Triple(it.getString("lsTitle", "") ?: "", it.getString("lsArtist", "") ?: "", it.getString("lsPkg", "") ?: "")
    }
    fun setLastSong(ctx: Context, title: String, artist: String, pkg: String) {
        val (t, a, k) = lastSong(ctx)
        if (t != title || a != artist || k != pkg)
            p(ctx).edit().putString("lsTitle", title).putString("lsArtist", artist).putString("lsPkg", pkg).apply()
    }

    /** Cada copia del widget de Apps: grupo, nombres y tamaño (automático o a mano). */
    fun awGroup(ctx: Context, id: Int) = p(ctx).getInt("aw_${id}_group", 0).coerceIn(0, 2)
    /** Nombre propio de cada widget de Apps (para distinguir una copia de otra). */
    fun awName(ctx: Context, id: Int): String? = p(ctx).getString("aw_${id}_name", null)?.takeIf { it.isNotBlank() }
    fun setAwName(ctx: Context, id: Int, name: String?) = p(ctx).edit().apply {
        if (name.isNullOrBlank()) remove("aw_${id}_name") else putString("aw_${id}_name", name.trim())
    }.apply()
    fun awNames(ctx: Context, id: Int) = p(ctx).getString("aw_${id}_names", "auto") ?: "auto"
    fun awAuto(ctx: Context, id: Int) = p(ctx).getBoolean("aw_${id}_auto", true)
    fun awCols(ctx: Context, id: Int) = p(ctx).getInt("aw_${id}_cols", 4).coerceIn(1, 5)
    fun awRows(ctx: Context, id: Int) = p(ctx).getInt("aw_${id}_rows", 2).coerceIn(1, 4)
    fun setAw(ctx: Context, id: Int, group: Int, names: String, auto: Boolean, cols: Int, rows: Int) =
        p(ctx).edit().putInt("aw_${id}_group", group).putString("aw_${id}_names", names)
            .putBoolean("aw_${id}_auto", auto).putInt("aw_${id}_cols", cols).putInt("aw_${id}_rows", rows).apply()
    fun awExists(ctx: Context, id: Int) = p(ctx).contains("aw_${id}_group")
    /** Copia de seguridad restaurada: los ajustes pasan del número viejo del widget al nuevo. */
    fun moveAw(ctx: Context, from: Int, to: Int) {
        if (!awExists(ctx, from)) return
        setAw(ctx, to, awGroup(ctx, from), awNames(ctx, from), awAuto(ctx, from), awCols(ctx, from), awRows(ctx, from))
        setAwName(ctx, to, awName(ctx, from))
        clearAw(ctx, from)
    }
    fun clearAw(ctx: Context, id: Int) = p(ctx).edit().apply {
        listOf("group", "names", "auto", "cols", "rows", "name").forEach { remove("aw_${id}_$it") }
    }.apply()

    // ---------------------------------------------------------------- v18: widgets nuevos

    /** Cartel · Próximo show escrito a mano (título, lugar y fecha en milisegundos). */
    fun posterTitle(ctx: Context) = p(ctx).getString("pTitle", "") ?: ""
    fun posterPlace(ctx: Context) = p(ctx).getString("pPlace", "") ?: ""
    fun posterAt(ctx: Context) = p(ctx).getLong("pAt", 0L)
    /** Usar también la agenda para el Cartel (eventos con «concierto», «festival»…). */
    fun posterCalendar(ctx: Context) = p(ctx).getBoolean("pCal", true)

    /** Banda del día: cuántas veces se tocó «Otra» hoy. */
    fun bandSkip(ctx: Context): Int {
        val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        return if (p(ctx).getString("bandDay", "") == today) p(ctx).getInt("bandSkip", 0) else 0
    }
    fun nextBand(ctx: Context) {
        val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        p(ctx).edit().putString("bandDay", today).putInt("bandSkip", bandSkip(ctx) + 1).apply()
    }

    /** Pedalera: lo que Glassbloom pidió a la app de música (el estado real no siempre se puede leer). */
    fun pedalShuffle(ctx: Context) = p(ctx).getBoolean("pedShuffle", false)
    fun setPedalShuffle(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("pedShuffle", v).apply()
    /** 0 = sin repetir, 1 = repetir la canción, 2 = repetir todo. */
    fun pedalRepeat(ctx: Context) = p(ctx).getInt("pedRepeat", 0)
    fun setPedalRepeat(ctx: Context, v: Int) = p(ctx).edit().putInt("pedRepeat", v).apply()
    /** Canciones guardadas con el pedal BOOST ("título|artista", la más nueva primero). */
    fun liked(ctx: Context): List<String> = (p(ctx).getString("liked", "") ?: "").split("\n").filter { it.isNotBlank() }
    fun setLiked(ctx: Context, l: List<String>) = p(ctx).edit().putString("liked", l.take(200).joinToString("\n")).apply()

    /** Para dormir: minutos que se eligieron (para dibujar el anillo). */
    fun sleepTotal(ctx: Context) = p(ctx).getInt("sleepTotal", 30)
    fun setSleepTotal(ctx: Context, v: Int) = p(ctx).edit().putInt("sleepTotal", v).apply()

    /** Profundidad: posición de la hora (-1 = automática), letra y color. */
    fun depthY(ctx: Context) = p(ctx).getInt("depthY", -1)
    fun setDepthY(ctx: Context, v: Int) = p(ctx).edit().putInt("depthY", v).apply()
    fun depthFont(ctx: Context) = p(ctx).getString("depthFont", "anton") ?: "anton"
    fun setDepthFont(ctx: Context, v: String) = p(ctx).edit().putString("depthFont", v).apply()
    fun depthColor(ctx: Context) = p(ctx).getString("depthColor", "blanco") ?: "blanco"
    fun setDepthColor(ctx: Context, v: String) = p(ctx).edit().putString("depthColor", v).apply()
    fun depthDate(ctx: Context) = p(ctx).getBoolean("depthDate", true)
    fun setDepthDate(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("depthDate", v).apply()

    /** Batería de los audífonos y otros dispositivos Bluetooth en el Titular y el panel. */
    fun btBattery(ctx: Context) = p(ctx).getBoolean("btBattery", false)
    fun setBtBattery(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("btBattery", v).apply()

    /** Laboratorio: funciones experimentales encendidas. */
    fun labOn(ctx: Context) = p(ctx).getBoolean("labOn", false)
    fun setLabOn(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("labOn", v).apply()

    // ---------------------------------------------------------------- v19: navegación nueva
    /** Pestaña de abajo: 0 Inicio, 1 Widgets, 2 Estilo, 3 Música, 4 Ajustes. */
    fun navTab(ctx: Context) = p(ctx).getInt("navTab", 0)
    fun setNavTab(ctx: Context, v: Int) = p(ctx).edit().putInt("navTab", v).apply()
    /** Usar el color de acento propio también en los estilos que traen el suyo (Glaciar, Neón…). */
    /** Estilos con color propio en los que se usa el acento elegido (uno por estilo). */
    fun ownAccent(ctx: Context, theme: Int) = theme.toString() in (p(ctx).getString("ownAccentIds", "") ?: "").split(',')
    fun setOwnAccent(ctx: Context, theme: Int, v: Boolean) {
        val ids = (p(ctx).getString("ownAccentIds", "") ?: "").split(',').filter { it.isNotBlank() }.toMutableSet()
        if (v) ids += theme.toString() else ids -= theme.toString()
        p(ctx).edit().putString("ownAccentIds", ids.joinToString(",")).remove("ownAccent").apply()
    }
    /** Nombre propio de un grupo de apps («Trabajo», «Música»). */
    fun groupName(ctx: Context, g: Int): String = p(ctx).getString("gName$g", null)?.takeIf { it.isNotBlank() } ?: GROUP_NAMES.getOrElse(g) { "Grupo" }
    fun setGroupName(ctx: Context, g: Int, v: String) = p(ctx).edit().putString("gName$g", v.trim().take(18)).apply()
}
