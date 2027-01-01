package com.hossa.redoble

import androidx.activity.viewModels

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.activity.enableEdgeToEdge
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    internal val io = Executors.newSingleThreadExecutor()
    internal val main = Handler(Looper.getMainLooper())

    internal lateinit var ui: Ui
    internal var scroll: ScrollView? = null
    internal var photo: Bitmap? = null
    @Volatile internal var photoSmall: Bitmap? = null
    internal var cityStatus: TextView? = null
    internal var cityDot: View? = null
    internal var customOpen = false
    internal var photoOpen = false
    internal var onbStep = 0
    /** Escenario elegido en el primer paso de la guía (para marcarlo). */
    internal var onbLook: String? = null
    /** En la guía, los estilos sueltos se muestran solo si se piden. */
    internal val thumbs = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()
    /** Miniaturas de los temas (se dibujan una sola vez, no en cada toque). */
    internal val themeThumbs = HashMap<Int, Bitmap>()
    internal val openSections: MutableSet<String> by lazy { Prefs.openSections(this).take(1).toMutableSet() }
    /** Para cerrar las demás secciones cuando se abre una (solo una abierta a la vez). */
    internal val folds = HashMap<String, (Boolean) -> Unit>()
    /** Vista previa fija (no se rehace en cada toque) y la columna de la pantalla. */
    internal var preview: PreviewParts? = null
    internal var mainCol: LinearLayout? = null
    /** Grupo de apps que se está editando (con widgets de Apps puestos) y si se ven los 20 lugares. */
    internal var appsGroup = 0
    internal var moreSlots = false
    internal var lastPreviewBg: Bitmap? = null

    // ---- navegación nueva (v19)
    /** "main", "ready" (Todo listo) o "w:<id>" (ficha de un widget). */
    internal var screen = "main"
    /** La nota o lista abierta en su ficha. */
    internal var noteOpen = 0
    internal var folderOpen = 0
    internal var addingCls: Class<*>? = null
    internal var addStartedAt = 0L
    internal var addBefore = 0
    internal val navStack = ArrayList<NavPlace>()
    internal var fondoDepth = false
    internal var previewPick: String? = null
    /** Copia del widget cuyo aspecto se edita en la ficha (-1 = todas). */
    /** Estado de la pantalla de Widgets (filtro, copia, capa): ver [WidgetsModel]. */
    internal val widgets: WidgetsModel by viewModels()
    internal var lookCopy: Int get() = widgets.state.value.copy; set(v) { if (v != lookCopy) widgets.copy(v) }
    /** Tarjetas que dependen del estado de Widgets, por nombre (las rehace [observeWidgetsState]). */
    internal val stateCards = HashMap<String, java.lang.ref.WeakReference<View>>()
    /** Capa elegida en el editor de «Mi widget». */
    internal var layerSel: String? get() = widgets.state.value.layer; set(v) = widgets.layer(v)
    /** «Mi widget»: qué hacer con la imagen que se elija (agregar la capa o cambiar la foto). */
    internal var onLayerImage: ((android.net.Uri) -> Unit)? = null
    internal val layerImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val f = onLayerImage; onLayerImage = null
        if (uri != null) f?.invoke(uri)
    }
    internal var cityField: android.widget.EditText? = null
    internal var citySave: (() -> Unit)? = null
    /** Estado de la pantalla de Estilo (la pestaña): ver [StyleModel]. */
    internal val style: StyleModel by viewModels()
    internal var styleTab: String get() = style.state.value.tab; set(v) = style.tab(v)
    /** Foto del estilo al entrar a Estilo, para «Deshacer cambios». */
    internal var styleSnap: String? = null
    internal var widgetFilter: String get() = widgets.state.value.filter; set(v) = widgets.filter(v)
    internal var stickyBox: android.widget.FrameLayout? = null
    internal var navBar: View? = null
    internal var rootView: LinearLayout? = null
    /** Aspecto que ya tiene pintado el fondo de la pantalla. */
    private var backdropOf: AppLook? = null
    /** Tema a la vista en la pantalla Temas (id de [Gallery.Look]); null = el que está en uso. */
    internal var themeSel: String? = null
    /** El tema que se está armando en «Crear un tema» (nada de esto está aplicado). */
    internal var draftLook: Gallery.Look? = null
    /** Fondo a la vista en la pantalla Fondos (clave de [Wall]); null = el que está en uso. */
    internal var wallSel: String? = null
    /** El video que se mueve en la muestra de Fondos (uno a la vez). */
    internal var wallVideo: VideoPreview? = null
    internal var lastBottomInset = 0
    /** Trabajos largos en curso y errores, por tarjeta (Profundidad, .mtz, videos…). */
    internal val busy = HashMap<String, String>()
    internal val failed = HashMap<String, String>()
    /** Widget que quedó pendiente de agregar mientras se daba el permiso de Xiaomi. */
    internal var pendingPin: Class<*>? = null
    internal var pausedAt = 0L
    internal var calForHeader = false

    internal val suggested = listOf(
        R.drawable.foto_bateria to "Batería",
        R.drawable.foto_neon to "Calle de neón",
        R.drawable.foto_vinilo to "Vinilo",
        R.drawable.foto_guitarra to "Guitarra acústica"
    )

    internal val photoFile get() = File(filesDir, "fondo.jpg")

    internal val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadPhoto(uri)
    }

    /** Reseña dentro de la app: una sola vez, al tercer día de uso, nunca durante la guía. */
    private fun maybeAskReview() {
        if (!Prefs.onboarded(this) || Prefs.reviewAsked(this)) return
        if (Prefs.markDayUsed(this) < 3) return
        Prefs.setReviewAsked(this)
        try {
            val rm = com.google.android.play.core.review.ReviewManagerFactory.create(this)
            rm.requestReviewFlow().addOnCompleteListener { t ->
                if (t.isSuccessful) try { rm.launchReviewFlow(this, t.result) } catch (e: Exception) { ErrorLog.quiet(e, "MainActivity:108") }
            }
        } catch (e: Exception) { ErrorLog.quiet(e, "MainActivity:110") }
    }

    /** Copia de los ajustes: guardar y restaurar un archivo elegido por el usuario. */
    internal val exportDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) io.execute {
            val ok = try { Backup.export(this, uri); true } catch (e: Exception) { ErrorLog.soft(this, e, "exportar"); false }
            onUi { toast(if (ok) "Copia guardada" else "No se pudo guardar la copia") }
        }
    }
    internal val importDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) io.execute {
            val n = try { Backup.import(this, uri) } catch (e: Exception) { ErrorLog.soft(this, e, "restaurar"); -1 }
            onUi {
                // Los widgets que tenías se vuelven a poner desde una lista: se abre de una vez
                if (n >= 0 && PlacedWidgets.pending(this).isNotEmpty()) { navStack.clear(); screen = "volver"; Prefs.setNavTab(this, 0) }
                afterRestore(n)
            }
        }
    }

    /** Tras restaurar una copia o un setup: se redibuja todo con los ajustes nuevos. */
    internal fun afterRestore(n: Int) {
        if (n < 0) { toast("Ese archivo no es una copia de Glassbloom"); return }
        WidgetUpdates.updateAll(this)
        Widgets.updateKind(this, Widgets.APPS)
        toast("Ajustes restaurados")
        preview = null; mainCol = null; photo = null
        recreate()
    }

    /** Video propio para el fondo animado (selector del sistema: no pide permisos). */
    internal val pickVideo = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        busy["video"] = I18n.tr(this, "Preparando tu video…"); failed.remove("video"); build()
        io.execute {
            val tmp = java.io.File(filesDir, "video_propio.tmp")
            val ok = try {
                var total = 0L
                contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val r = input.read(buf); if (r < 0) break
                            total += r; if (total > 80L * 1024 * 1024) throw java.io.IOException("muy grande")
                            out.write(buf, 0, r)
                        }
                    }
                } ?: throw java.io.IOException("sin video")
                tmp.renameTo(java.io.File(filesDir, "video_propio.mp4"))
            } catch (e: Exception) { tmp.delete(); ErrorLog.soft(this, e, "video propio"); false }
            onUi {
                busy.remove("video")
                if (!ok) { failed["video"] = I18n.tr(this, "Ese video es muy grande o no se pudo abrir (máximo 80 MB)."); build(); return@onUi }
                Prefs.setLiveScene(this, "propio"); Prefs.setWallStyle(this, "anim")
                WidgetUpdates.updateAll(this)
                val ours = android.app.WallpaperManager.getInstance(this).wallpaperInfo?.packageName == packageName
                if (ours) toast("Fondo aplicado: Mi video") else launchLiveWallpaper()
                build()
            }
        }
    }

    /** Permiso opcional de la agenda (solo al activar «Próximo evento»). */
    internal val calendarPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // Un solo permiso de agenda para todo (PC-4); solo el interruptor del Completo enciende su línea
        if (calForHeader) Prefs.setShowAgenda(this, ok)
        calForHeader = false
        calAfter?.invoke(ok); calAfter = null
        if (!ok) toast("Sin permiso de la agenda no se ven tus eventos")
        Poster.forget(); WidgetUpdates.updateAll(this); PosterWidget.updateAll(this); build()
    }

    /** Ubicación aproximada para la ciudad del clima (solo al tocar «Usar mi ubicación»). */
    internal val locationPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) useMyLocation() else setStatus(Ui.ALERT, null, "Sin permiso de ubicación. Puedes escribir tu ciudad.")
    }

    /** Android 13+: permiso para que se vea la notificación del widget en vivo. */
    internal val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (Prefs.onboarded(this)) build() }
    /** Foto o captura con el QR de un diseño compartido. */
    internal val qrPick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        io.execute {
            val code = Gallery.readQr(this, uri)?.let { Backup.CODE.find(it)?.value }
            onUi {
                if (code == null) toast("No encontré un código de Glassbloom en esa imagen")
                else {
                    val n = try { Backup.applyCode(this, code) } catch (e: Exception) { -1 }
                    if (n < 0) toast("Ese código no es válido") else afterRestore(n)
                }
            }
        }
    }

    /** Batería de audífonos (Android 12+ pide el permiso de dispositivos cercanos). */
    internal val btPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) { Prefs.setBtBattery(this, false); toast("Sin ese permiso no se puede leer la batería de los audífonos") }
        HeadlineWidget.updateAll(this); build()
    }
    internal var calAfter: ((Boolean) -> Unit)? = null
    /** El único pedido de agenda de la app (PC-4): mismo texto y mismo camino desde cualquier lugar. */
    internal fun askCalendar(after: ((Boolean) -> Unit)? = null) {
        if (Extras.hasCalendar(this)) { after?.invoke(true); return }
        calAfter = after
        calendarPerm.launch(android.Manifest.permission.READ_CALENDAR)
    }
    /** Foto para la Profundidad. */
    internal val depthPick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        busy["depth"] = I18n.tr(this, "Recortando el sujeto de tu foto…"); failed.remove("depth"); build()
        DepthStore.make(this, uri) { ok, subject ->
            if (!alive()) return@make
            busy.remove("depth")
            when {
                !ok -> failed["depth"] = I18n.tr(this, "No se pudo abrir esa foto. Prueba otra.")
                subject -> toast("¡Listo! Ahora aplícalo como fondo")
                else -> toast("No encontré un sujeto: la hora irá encima de la foto")
            }
            build()
        }
    }

    internal fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()  // Android 15+ lo exige; los márgenes se ajustan en build()
        super.onCreate(savedInstanceState)
        observeWidgetsState()   // las tarjetas de Widgets se rehacen solas cuando cambia su estado
        observeStyleState()     // en Estilo, cambiar de pestaña rehace solo su contenido
        savedInstanceState?.let { b ->
            screen = b.getString("screen", "main"); styleTab = b.getString("styleTab", "estilo")
            b.getStringArrayList("navStack")?.forEach { e -> e.split("|").takeIf { it.size == 4 }?.let { p ->
                navStack.add(NavPlace(p[0], p[1].toIntOrNull() ?: 0, p[2], p[3].toIntOrNull() ?: 0)) } }
        }
        // Si la última vez se cerró o se trabó: primero la pantalla de rescate, con el informe
        if (savedInstanceState == null && Prefs.onboarded(this) && Rescue.check(this)) rescue = true
        // La foto se lee fuera del hilo principal para no trabar la apertura
        // reducida a ~4 MP por si una versión anterior guardó una foto más grande.
        if (photoFile.exists()) io.execute {
            val bmp = try {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(photoFile.path, o)
                var s = 1
                while ((o.outWidth.toLong() / s) * (o.outHeight.toLong() / s) > 4_000_000L) s *= 2
                BitmapFactory.decodeFile(photoFile.path, BitmapFactory.Options().apply { inSampleSize = s })
            } catch (e: Throwable) { null }
            onUi {
                photo = bmp
                // Solo se reconstruye si la foto se ve en pantalla (evita construir dos veces)
                if (Prefs.onboarded(this) && Prefs.wallStyle(this) == "photo") build()
            }
        }
        if (Prefs.city(this).isNotBlank() && (Now.ms() - Prefs.weatherAt(this) > 30 * 60_000L ||
                Prefs.weatherTomorrow(this).contains(" a "))) {
            WeatherWorker.runNow(this)
            WeatherWorker.schedule(this)
            onUiDelayed(5000) { refreshCityStatus() }
        }
        Guard.schedule(this)
        // El permiso de notificaciones ya no se pide al abrir: solo al encender la función que lo usa (PC-3)
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    !Prefs.onboarded(this@MainActivity) && onbStep > 0 -> { onbStep--; build() }
                    screen != "main" || navStack.isNotEmpty() -> goBack()
                    Prefs.onboarded(this@MainActivity) && Prefs.navTab(this@MainActivity) != 0 -> goTab(0)
                    else -> { isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true }
                }
            }
        })
        // build() se hace en onResume (antes se construía dos veces al abrir)
        if (rescue) showRescue()
    }

    internal var rescue = false
    private fun showRescue() {
        Rescue.show(this) { safe ->
            rescue = false
            if (safe) { screen = "main"; Prefs.setNavTab(this, 0) }
            recreate()
        }
    }

    override fun onPause() {
        pausedAt = Now.ms(); Stall.stop()
        // Vista previa del selector de widgets con tu estilo (Android 15+), fuera del hilo principal
        val app = applicationContext
        Draw.post(app, "vistas previas") { Previews.publish(app) }
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }

    internal fun alive() = !isFinishing && !isDestroyed

    /** Vuelve al hilo principal solo si la pantalla sigue abierta. */
    internal fun onUi(block: () -> Unit) { main.post { if (alive()) block() } }
    internal fun onUiDelayed(ms: Long, block: () -> Unit) { main.postDelayed({ if (alive()) block() }, ms) }

    /** Al salir de la app se suelta el video de la vista previa (no gasta batería en segundo plano). */
    override fun onStop() {
        wallVideo?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }; wallVideo = null
        preview?.let { p -> p.video?.let { p.frame.removeView(it) }; p.video = null }
        super.onStop()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("screen", screen); out.putString("styleTab", styleTab)
        out.putStringArrayList("navStack", ArrayList(navStack.map { "${it.screen}|${it.tab}|${it.styleTab}|${it.y}" }))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        Stall.start(this); Player.reconnect(this)
        if (rescue) return
        if (screen == "p:carga") { val y = scroll?.scrollY ?: 0; build(); scroll?.post { scroll?.scrollTo(0, y) } }   // vuelve de dar un permiso
        // Catálogo de escenas de internet (cada 12 h como mucho); si trae escenas nuevas, se ven al momento en Estilo
        Catalog.refresh(this) { runOnUiThread { if (alive() && Prefs.navTab(this) == 2) build() } }
        try { Guard.check(this, fromWorker = false) } catch (e: Exception) { ErrorLog.quiet(e, "MainActivity:327") }
        // Tras actualizar la app: redibujar todos los widgets (HyperOS puede no avisar la actualización
        // y el launcher seguiría mostrando el dibujo de la versión anterior)
        try {
            val vc = packageManager.getPackageInfo(packageName, 0).longVersionCode
            if (Prefs.drawnVersion(this) != vc) { Prefs.setDrawnVersion(this, vc); WidgetUpdates.updateAll(this) }
        } catch (e: Exception) { ErrorLog.quiet(e, "MainActivity:333") }
        if (Apps.known() == null) onUiDelayed(1500) { Apps.load(this) }   // los nombres de las apps, listos para cuando los pidas
        if (intent?.getBooleanExtra("guard", false) == true) { intent.removeExtra("guard"); onUiDelayed(400) { openReady(); showGuard() } }
        maybeAskReview()
        try { Billing.start(this) } catch (e: Exception) { ErrorLog.quiet(e, "Billing.start") }
        if (intent?.getBooleanExtra("askCalendar", false) == true) {
            intent.removeExtra("askCalendar")
            askCalendar()
        }
        // Pestañas viejas (Estilo 0, Widget 1, Música 2, Más 3) → destinos nuevos
        intent?.getIntExtra("tab", -1)?.takeIf { it in 0..3 }?.let { t ->
            intent.removeExtra("tab"); screen = "main"
            Prefs.setNavTab(this, when (t) { 0 -> 2; 1 -> 1; 2 -> 3; else -> 4 }); openSections.clear()
        }
        // Tocar un widget abre su ficha (WG-7)
        intent?.getStringExtra("ficha")?.let { id -> intent.removeExtra("ficha"); screen = "w:$id"; Prefs.setNavTab(this, 1)
            // Desde «Editar» del widget en el inicio: su aspecto, de esa copia
            lookCopy = intent.getIntExtra("lookCopy", -1); intent.removeExtra("lookCopy")
            // Una copia hecha desde «Mis widgets»: se abre su diseño
            MyWidgets.linkOf(this, lookCopy)?.let { d -> screen = "d:$d"; lookCopy = d } }
        // Desde «Notas y tareas»: esa lista abierta y, con el «+», lista para escribir
        intent?.getIntExtra("folder", 0)?.takeIf { it > 0 }?.let { n -> intent.removeExtra("folder"); folderOpen = n }
        intent?.getIntExtra("note", 0)?.takeIf { it > 0 }?.let { n -> intent.removeExtra("note"); noteOpen = n
            if (intent.getBooleanExtra("addTask", false)) { intent.removeExtra("addTask"); onUiDelayed(400) { addTasks(n) } } }
        // Desde un widget de música sin permiso: la explicación y el botón para darlo
        if (intent?.getBooleanExtra("connectMusic", false) == true) { intent.removeExtra("connectMusic"); onUiDelayed(400) { if (!Player.enabled(this)) askNotificationAccess(ui) } }
        // Desde una gota vacía de «Accesos en gotas»: elegir la app de ese lugar sin pasos intermedios
        intent?.getIntExtra("pickApp", -1)?.takeIf { it >= 0 }?.let { slot ->
            intent.removeExtra("pickApp")
            onUiDelayed(350) { AppPicker(this, ui, slot, 0) { WidgetUpdates.updateAll(this); build() }.show() }
        }
        // Desde un widget o un aviso: abrir una sección (Cartel, clima, panel…)
        var opened = false
        intent?.getStringExtra("section")?.let { sec -> intent.removeExtra("section"); openSectionIn(sec); opened = true }
        // Desde la ventana del widget de Apps: la ficha de Apps con ese grupo
        intent?.getIntExtra("appsGroup", -1)?.takeIf { it >= 0 }?.let { g ->
            appsGroup = g; screen = "w:apps"; Prefs.setNavTab(this, 1)
            intent.removeExtra("appsGroup")
        }
        retryPendingPin()
        // El widget se redibuja fuera del hilo principal para que la app abra fluida
        val app = applicationContext
        io.execute { try { WidgetUpdates.updateAll(app) } catch (e: Exception) { ErrorLog.quiet(e, "MainActivity:363") } }
        BatteryMonitor.check(this)
        LiveService.start(this)
        if (!opened) try { build() } catch (e: Throwable) { ErrorLog.write(this, e, "pantalla"); rescue = true; showRescue(); return }
        // Enlace prisma://galeria/<id> (desde la galería web): abre ese escenario
        intent?.data?.takeIf { (it.scheme == "glassbloom" || it.scheme == "prisma") && it.host == "galeria" }?.let { d ->
            intent.data = null
            Gallery.find(d.lastPathSegment)?.let { openLook(it) }
        }
        if (intent?.getBooleanExtra("poster", false) == true) {
            intent.removeExtra("poster")
            val acc = ui.accent
            io.execute { val f = ShareArt.save(this, ShareArt.poster(this, "SEMANA ${TourLog.weekNumber()}", "SETLIST DE LA SEMANA",
                TourLog.week(this), acc), "afiche"); onUi { ShareArt.share(this, f, "Afiche de la semana") } }
        }
    }

    // ==================================================================
    // Construcción de la pantalla: tres bloques (Estilo, Contenido, Reproductor)
    // ==================================================================
    internal fun build() {
        val th = Themes.saved(this)
        applyUiMode()
        // El acento de la interfaz es el real del widget (CV-3); como texto se usa ui.accentText (contraste)
        val wth = try { Themes.widget(this) } catch (e: Exception) { th }
        val raw = if (wth.light && !Ui.light && wth.usesUserAccent.not() && !Prefs.ownAccent(this, wth.id))
            Color.parseColor(if (Ui.light) "#A8443A" else "#E58272") else wth.accent(this)
        val base = raw
        // En modo claro los acentos muy claros (plata, ámbar, cian) se oscurecen para que se lean
        val accent = if (Ui.light && androidx.core.graphics.ColorUtils.calculateLuminance(base) > 0.4)
            androidx.core.graphics.ColorUtils.blendARGB(base, Color.BLACK, 0.35f) else base
        ui = Ui(this, accent)
        if (scroll == null) setScreen(View(this), keepScroll = false)
        if (!Prefs.onboarded(this)) {
            stickyBox?.visibility = View.GONE; navBar?.visibility = View.GONE
            setScreen(onboardingView(), keepScroll = false)
            rootView?.let { ViewCompat.requestApplyInsets(it) }; return
        }

        val col = mainCol ?: LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { mainCol = it }
        // La vista previa del Completo se deja puesta (sacarla reinicia el video)
        val keepPv = if (screen == "w:full") preview?.card?.takeIf { it.parent === col } else null
        for (i in col.childCount - 1 downTo 0) if (col.getChildAt(i) !== keepPv) col.removeViewAt(i)
        col.setPadding(0, ui.dp(6), 0, ui.dp(24))
        val tab = Prefs.navTab(this).coerceIn(0, 4)
        // La vista previa en vivo solo vive en Estilo (fija arriba) o en la ficha del Completo
        if (screen == "main" && tab == 2) {
            stickyBox?.let { sb -> styleSticky(sb); sb.visibility = View.VISIBLE }
        } else {
            stickyBox?.let { sb -> sb.removeAllViews(); sb.visibility = View.GONE }
        }
        when {
            screen == "ready" -> readyView(col)
            screen == "crear" -> makerView(col)
            screen == "nuevo" -> newWidgetView(col)
            screen == "volver" -> putBackView(col)
            screen.startsWith("d:") -> designView(screen.removePrefix("d:").toIntOrNull() ?: 0, col)
            screen.startsWith("w:") -> fichaView(screen.removePrefix("w:"), col)
            screen.startsWith("p:") -> pageView(screen.removePrefix("p:"), col)
            tab == 0 -> homeView(col)
            tab == 1 -> widgetCenter(col)
            tab == 2 -> styleView(col)
            tab == 3 -> musicView(col)
            else -> settingsView(col)
        }
        col.addView(ui.text("Glassbloom " + BuildConfig.VERSION_NAME, ui.cond, 14f, Ui.MUTED).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ui.dp(6)
            })
        setScreen(col, keepScroll = true)
        navBar?.let { old ->
            val parent = old.parent as? android.view.ViewGroup
            val idx = parent?.indexOfChild(old) ?: -1
            val nb = bottomNav()
            if (parent != null && idx >= 0) { parent.removeViewAt(idx); parent.addView(nb, idx, LinearLayout.LayoutParams(-1, -2)) }
            navBar = nb
            applyNavInsets()
            rootView?.let { ViewCompat.requestApplyInsets(it) }
        }
    }

    /** Foto actual de la vista previa para la miniatura de la barra fija. */
    internal fun snapThumb(thumb: android.widget.ImageView? = null) {
        val t = thumb ?: findViewById<android.view.ViewGroup>(android.R.id.content)?.findViewWithTag<android.widget.ImageView>("pvThumb") ?: return
        val fr = preview?.frame ?: return
        if (fr.width <= 0) return
        try {
            val bmp = android.graphics.Bitmap.createBitmap(fr.width, fr.height, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            // El video no se copia con draw(): se pinta su cuadro actual primero
            preview?.video?.frame()?.let { c.drawBitmap(it, null, android.graphics.Rect(0, 0, fr.width, fr.height), null) }
            fr.draw(c); t.setImageBitmap(bmp)
        } catch (e: Exception) { ErrorLog.quiet(e, "MainActivity:451") }
    }

    /** Aplica el aspecto elegido de la app (y los íconos de la barra de estado). */
    internal fun applyUiMode() {
        Ui.setLook(AppLook.current(this))
        val light = Ui.light
        window.decorView.setBackgroundColor(Ui.INK)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    /** Pone la pantalla: parte fija arriba (Estilo), el contenido con scroll y la barra inferior. */
    internal fun setScreen(content: View, keepScroll: Boolean) {
        I18n.translateTree(this, content)
        stickyBox?.let { I18n.translateTree(this, it) }
        val y = if (keepScroll) scroll?.scrollY ?: 0 else 0
        val onb = !Prefs.onboarded(this)
        scroll?.let { sv ->
            if (sv.parent != null) {
                if (backdropOf != Ui.look) { rootView?.background = Ui.look.backdrop(); backdropOf = Ui.look }
                navBar?.visibility = if (onb) View.GONE else View.VISIBLE
                if (sv.getChildAt(0) === content) return
                sv.removeAllViews()
                (content.parent as? android.view.ViewGroup)?.removeView(content)
                sv.addView(content)
                val target = if (keepScroll) y else 0
                sv.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        sv.viewTreeObserver.removeOnPreDrawListener(this)
                        sv.scrollTo(0, target)
                        return true
                    }
                })
                return
            }
        }
        val sv = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = true
            addView(content)
        }
        val sticky = android.widget.FrameLayout(this).apply { visibility = View.GONE }
        val nav = View(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.look.backdrop(); backdropOf = Ui.look
            addView(sticky, LinearLayout.LayoutParams(-1, -2))
            addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(nav, LinearLayout.LayoutParams(-1, -2))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(b.left, b.top, b.right, 0)
            lastBottomInset = b.bottom
            // Con el teclado abierto, la barra inferior se esconde y el scroll deja espacio al teclado
            val kb = ime.bottom > 0
            navBar?.visibility = if (kb || !Prefs.onboarded(this)) View.GONE else View.VISIBLE
            sv.setPadding(0, 0, 0, if (kb) ime.bottom else if (navBar?.visibility == View.VISIBLE) 0 else b.bottom)
            applyNavInsets()
            insets
        }
        scroll = sv; stickyBox = sticky; navBar = nav; rootView = root
        setContentView(root)
        sv.post { sv.scrollTo(0, y) }
    }

    /** La barra inferior queda por encima de la barra de gestos del sistema. */
    internal fun applyNavInsets() {
        navBar?.setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4) + lastBottomInset)
    }

    internal fun topBar(): View {
        val brand = ui.text("Glassbloom", ui.anton, 34f, Ui.HEAD, 0.03f).apply {
            setShadowLayer(ui.dp(3).toFloat(), 0f, ui.dp(2).toFloat(), Color.parseColor(if (Ui.light) "#26000000" else "#E6000000"))
        }
        brand.post {
            val w = brand.paint.measureText(brand.text.toString())
            // En modo claro, metal oscuro (acero pavonado) para que no se pierda sobre el fondo claro
            val colors = if (Ui.light) intArrayOf(
                Color.parseColor("#3A342E"), Color.parseColor("#7A7168"), Color.parseColor("#5E564E"),
                Color.parseColor("#2A2521"), Color.parseColor("#14110E"), Color.parseColor("#7A5532"),
                Color.parseColor("#4A433C"), Color.parseColor("#8A8178"), Color.parseColor("#2A2521")
            ) else Graphics.METAL_COLORS
            brand.paint.shader = LinearGradient(0f, 0f, w, 0f, colors, Graphics.METAL_STOPS, Shader.TileMode.CLAMP)
            brand.invalidate()
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.BOTTOM
                addView(brand)
            })
            // Estado en un chip pequeño bajo el logo (secundario, no compite con la marca)
            val active = WidgetUpdates.hasWidgets(this@MainActivity)
            // Modo confiable: el chip dice si el widget está al día; si se congeló, lo avisa y lleva a arreglarlo
            val stale = active && Reliable.stale(this@MainActivity)
            val pending = if (active) Ready.pending(this@MainActivity) else 0
            if (active) addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = ui.rect(Ui.veil(0x0C), 12f, if (stale) Ui.ALERT else Ui.veil(0x1A), 1f)
                setPadding(ui.dp(10), ui.dp(8), ui.dp(12), ui.dp(8))
                minimumHeight = ui.dp(40)
                addView(ui.dot(if (stale) Ui.ALERT else if (pending > 0) ui.accentText else Ui.OK), LinearLayout.LayoutParams(ui.dp(7), ui.dp(7)))
                addView(ui.text(when {
                    stale -> I18n.tr(this@MainActivity, "Widget sin actualizar · toca para arreglar")
                    pending > 0 -> Reliable.label(this@MainActivity) + " · " + I18n.tr(this@MainActivity, if (pending == 1) "1 cosa por revisar" else "{} cosas por revisar").replace("{}", pending.toString()) + " ›"
                    else -> Reliable.label(this@MainActivity) + " · " + I18n.tr(this@MainActivity, "Todo en orden") },
                    ui.cond, 14f, if (stale || pending > 0) Ui.HEAD else Ui.MUTED).apply { setPadding(ui.dp(6), 0, 0, 0) })
                isClickable = true
                contentDescription = null
                setOnClickListener { if (stale) showReliable() else openReady() }
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = ui.dp(6) })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ui.dp(20), ui.dp(14), ui.dp(8), ui.dp(18))
            addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    /** Tema para los selectores de fecha y hora del sistema (oscuro o claro como la app). */
    internal fun pickerTheme(): Int = if (Ui.light) android.R.style.Theme_DeviceDefault_Light_Dialog_Alert else android.R.style.Theme_DeviceDefault_Dialog_Alert

    /** Contexto con el acento de Glassbloom para el calendario y el reloj (B7). */
    private fun pickerContext(): android.content.Context =
        android.view.ContextThemeWrapper(this, if (Ui.light) R.style.PrismaPickerLight else R.style.PrismaPicker)

    /** Limpia lo que se puede rehacer cuando Android pide memoria (vistas previas de widgets). */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) previewCache.clear()
    }

    /** Fecha en una hoja propia de Glassbloom (no el diálogo del sistema). */
    internal fun pickDate(initial: java.util.Calendar, minNow: Boolean = false, onPick: (Int, Int, Int) -> Unit) {
        val dp = android.widget.DatePicker(pickerContext()).apply {
            init(initial.get(java.util.Calendar.YEAR), initial.get(java.util.Calendar.MONTH), initial.get(java.util.Calendar.DAY_OF_MONTH), null)
            if (minNow) minDate = Now.ms() - 1000
        }
        ui.sheet("Elige la fecha", content = dp, actions = listOf("Listo" to { onPick(dp.year, dp.month, dp.dayOfMonth) }), dismissLabel = "Cancelar")
    }

    /** Hora en una hoja propia de Glassbloom. */
    internal fun pickTime(h: Int, m: Int, onPick: (Int, Int) -> Unit) {
        val tp = android.widget.TimePicker(pickerContext()).apply {
            setIs24HourView(android.text.format.DateFormat.is24HourFormat(this@MainActivity)); hour = h; minute = m
        }
        ui.sheet("Elige la hora", content = tp, actions = listOf("Listo" to { onPick(tp.hour, tp.minute) }), dismissLabel = "Cancelar")
    }

    /** Aviso propio (píldora abajo que se desvanece), con el estilo de la app. */
    internal fun toast(msg0: String) {
        val msg = I18n.tr(this, msg0)
        val host = findViewById<android.view.ViewGroup>(android.R.id.content)
        if (host == null || fullPreviewOpen) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); return }
        host.findViewWithTag<View>("pill")?.let { host.removeView(it) }
        val pill = ui.text(msg, ui.condMedium, 16f, Ui.HEAD).apply {
            tag = "pill"
            gravity = Gravity.CENTER
            background = ui.rect(Ui.PLATE_TOP, 24f, Ui.veil(0x24), 1f)
            setPadding(ui.dp(20), ui.dp(12), ui.dp(20), ui.dp(12))
            elevation = ui.dp(8).toFloat()
            alpha = 0f; translationY = ui.dp(16).toFloat()
        }
        val bottom = ViewCompat.getRootWindowInsets(host)?.getInsets(WindowInsetsCompat.Type.systemBars())?.bottom ?: 0
        host.addView(pill, android.widget.FrameLayout.LayoutParams(-2, -2,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = bottom + ui.dp(24) + (navBar?.takeIf { it.visibility == View.VISIBLE }?.height ?: 0); marginStart = ui.dp(24); marginEnd = ui.dp(24) })
        pill.animate().alpha(1f).translationY(0f).setDuration(Tokens.Motion.FAST).start()
        pill.postDelayed({
            pill.animate().alpha(0f).setDuration(Tokens.Motion.BASE).withEndAction { host.removeView(pill) }.start()
        }, 2500)
    }
    internal var fullPreviewOpen = false
    internal var tabsView: View? = null

    companion object {
        /** En qué pestaña vive cada sección. */
        /** Destino de cada sección: 0 Inicio, 1 Widgets, 2 Estilo, 3 Música, 4 Ajustes. */
        val TAB_OF = mapOf(
            "galeria" to 0, "tema" to 2, "fondo" to 2, "fondoWidget" to 2, "reglas" to 2, "acento" to 2,
            "profundidad" to 2, "iconos_tel" to 2,
            "diseno" to 1, "apps" to 1, "cabecera" to 1, "clima" to 1, "agenda" to 1,
            "w_pack" to 1, "w_clock" to 1, "w_apps" to 1, "cartel" to 1, "w_new" to 1,
            "reproductor" to 3, "musica_extras" to 3, "temporizador" to 3, "fondovivo" to 3, "semana" to 3,
            "w_player" to 1, "comparte" to 3, "conciertos" to 3,
            "apariencia" to 4, "rendimiento" to 4, "dream" to 4, "siempre" to 4, "reposo" to 4, "botones" to 4, "panel" to 4, "ayuda" to 4, "lab" to 4)
    }
}
