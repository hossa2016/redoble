package com.hossa.redoble

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.ColorUtils

/**
 * Lo que suena ahora, leído de las sesiones multimedia del sistema: qué app mostrar, si suena,
 * título y artista, avance, carátula (con caché en memoria y disco) y su color principal.
 * No dibuja nada: el dibujo de los widgets está en `Player` (:app).
 *
 * La app inyecta al arrancar [listener] (su NotificationListenerService) y [onArtLoaded]
 * (qué redibujar cuando llega una carátula descargada).
 */
object NowPlaying {
    /** El servicio de acceso a notificaciones de la app (para pedir las sesiones activas). */
    @Volatile var listener: Class<*>? = null
    /** App de música preferida por defecto (si está instalada). */
    const val DEFAULT_MUSIC_APP = "com.rockplayia.rockplay"

    /** Tu app de música preferida (paquete). Por defecto, la de rock si está instalada. */
    fun musicApp(ctx: Context): String = Prefs.p(ctx).getString("musicApp", null) ?: run {
        if (ctx.packageManager.getLaunchIntentForPackage(DEFAULT_MUSIC_APP) != null) DEFAULT_MUSIC_APP else ""
    }

    /** Se llama cuando termina de bajar una carátula. */
    @Volatile var onArtLoaded: ((Context) -> Unit)? = null

    /** ¿El usuario dio el permiso de acceso a notificaciones? */
    fun enabled(ctx: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    fun isActive(c: MediaController): Boolean {
        val s = c.playbackState?.state ?: PlaybackState.STATE_NONE
        return c.metadata != null && s != PlaybackState.STATE_NONE &&
            s != PlaybackState.STATE_STOPPED && s != PlaybackState.STATE_ERROR
    }

    fun isPlaying(c: MediaController): Boolean {
        val s = c.playbackState?.state ?: return false
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING ||
            s == PlaybackState.STATE_CONNECTING
    }

    /** La sesión a mostrar: primero tu app preferida sonando, luego cualquiera sonando, luego en pausa. */
    fun controller(ctx: Context): MediaController? {
        if (!enabled(ctx)) return null
        val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val all = try {
            msm.getActiveSessions(ComponentName(ctx, listener ?: return null))
        } catch (e: SecurityException) {
            return null
        }
        val fav = musicApp(ctx)
        var pool = all.filter { isActive(it) }
        if (Prefs.onlyMusicApp(ctx) && fav.isNotBlank()) pool = pool.filter { it.packageName == fav }
        return pool.firstOrNull { it.packageName == fav && isPlaying(it) }
            ?: pool.firstOrNull { isPlaying(it) }
            ?: pool.firstOrNull { it.packageName == fav }
            ?: pool.firstOrNull()
    }

    /** Pausa la música (temporizador «Bajar el Telón»). */
    fun pause(ctx: Context) {
        try { controller(ctx)?.transportControls?.pause() } catch (e: Exception) { ErrorLog.quiet(e, "Player:115") }
    }

    /** Títulos de YouTube vienen con códigos HTML (I&#39;m → I'm). */
    fun clean(s: String): String =
        if (s.contains('&')) android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim() else s.trim()

    // ---------------------------------------------------------------- carátula
    // Caché medida en bytes (unos 8 MB), no en cantidad de imágenes
    private val artCache = object : android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** Un solo hilo para bajar carátulas (no un hilo nuevo por canción). */
    private val artPool = java.util.concurrent.Executors.newSingleThreadExecutor()
    private const val ART_MAX_BYTES = 4 * 1024 * 1024
    private val loading = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * Carátula: primero la imagen que trae la sesión; si solo trae la dirección
     * (como RockPlay), se descarga en segundo plano y se redibuja el widget.
     */
    fun artFor(ctx: Context, md: MediaMetadata, download: Boolean = true): Bitmap? {
        md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?.let { return it }
        md.getBitmap(MediaMetadata.METADATA_KEY_ART)?.let { return it }
        md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)?.let { return it }
        md.description?.iconBitmap?.let { return it }
        val uri = listOf(
            md.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI),
            md.getString(MediaMetadata.METADATA_KEY_ART_URI),
            md.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI),
            md.description?.iconUri?.toString()
        ).firstOrNull { !it.isNullOrBlank() } ?: run {
            // RockPlay: el id de la canción es el del video de YouTube.
            val id = md.getString(MediaMetadata.METADATA_KEY_MEDIA_ID) ?: ""
            if (Regex("^[A-Za-z0-9_-]{11}$").matches(id)) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null
        } ?: return null
        artCache.get(uri)?.let { return it }
        val disk = java.io.File(ctx.cacheDir, "art_" + sha1(uri) + ".jpg")
        if (disk.exists()) android.graphics.BitmapFactory.decodeFile(disk.path)?.let { artCache.put(uri, it); return it }
        if (download && loading.add(uri)) {
            val app = ctx.applicationContext
            artPool.execute {
                val bmp = try { loadArt(app, uri) } catch (e: Throwable) { null }
                if (bmp != null) {
                    artCache.put(uri, bmp)
                    try { disk.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }; trimDisk(app) } catch (e: Exception) { ErrorLog.quiet(e, "Player:160") }
                    artVersion++
                    onArtLoaded?.invoke(app)
                }
                loading.remove(uri)
            }
        }
        return null
    }

    /** Sube cada vez que llega una carátula descargada (la firma del reproductor cambia). */
    @Volatile var artVersion = 0
        private set

    private fun sha1(s: String): String = java.security.MessageDigest.getInstance("SHA-1")
        .digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Carátulas en disco: como mucho 40; se borran las más viejas. */
    private fun trimDisk(ctx: Context) {
        val files = ctx.cacheDir.listFiles { f -> f.name.startsWith("art_") } ?: return
        if (files.size <= 40) return
        files.sortedBy { it.lastModified() }.take(files.size - 40).forEach { it.delete() }
    }

    /** Lee como mucho [ART_MAX_BYTES]: una carátula enorme o maliciosa no llena la memoria. */
    private fun readCapped(input: java.io.InputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf); if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > ART_MAX_BYTES) return null
        }
        return out.toByteArray()
    }

    private fun loadArt(ctx: Context, uri: String): Bitmap? {
        val bytes: ByteArray = if (uri.startsWith("https://")) {
            val con = java.net.URL(uri).openConnection() as java.net.HttpURLConnection
            con.connectTimeout = 8000; con.readTimeout = 8000
            con.instanceFollowRedirects = true
            (try { con.inputStream.use { readCapped(it) } } finally { con.disconnect() }) ?: return null
        } else {
            // Solo content:// de otra app (la de música). Nunca file:// ni los archivos propios de Glassbloom.
            val u = android.net.Uri.parse(uri)
            if (u.scheme != "content" || u.authority.orEmpty().startsWith(ctx.packageName)) return null
            ctx.contentResolver.openInputStream(u)?.use { readCapped(it) } ?: return null
        }
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 256) sample *= 2
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /**
     * Color principal de una carátula: el tono con más color (no el gris ni el negro),
     * ajustado para que se lea bien sobre el widget claro u oscuro.
     */
    private val accentCache = android.util.LruCache<Int, Int>(16)
    fun coverAccent(art: Bitmap, lightBg: Boolean): Int? {
        val key = art.hashCode() * 31 + (if (lightBg) 1 else 0)
        accentCache.get(key)?.let { return if (it == 0) null else it }
        val small = try { Bitmap.createScaledBitmap(art, 24, 24, true) } catch (e: Exception) { return null }
        val bins = FloatArray(24); val rs = FloatArray(24); val gs = FloatArray(24); val bs = FloatArray(24)
        val hsl = FloatArray(3); var total = 0f
        for (y in 0 until small.height) for (x in 0 until small.width) {
            val px = small.getPixel(x, y)
            ColorUtils.colorToHSL(px, hsl)
            val l = hsl[2]; val sat = hsl[1]
            total += 1f
            if (l < 0.1f || l > 0.93f || sat < 0.2f) continue
            val w = sat * (1f - kotlin.math.abs(l - 0.5f))
            val b = ((hsl[0] / 15f).toInt()).coerceIn(0, 23)
            bins[b] += w; rs[b] += Color.red(px) * w; gs[b] += Color.green(px) * w; bs[b] += Color.blue(px) * w
        }
        val best = bins.indices.maxByOrNull { bins[it] } ?: return null
        // Carátula casi sin color (blanco y negro): se queda el color del tema
        if (bins[best] < total * 0.04f) { accentCache.put(key, 0); return null }
        val w = bins[best]
        val avg = Color.rgb((rs[best] / w).toInt(), (gs[best] / w).toInt(), (bs[best] / w).toInt())
        ColorUtils.colorToHSL(avg, hsl)
        hsl[1] = hsl[1].coerceIn(0.45f, 0.85f)
        hsl[2] = if (lightBg) 0.40f else 0.62f
        val out = ColorUtils.HSLToColor(hsl)
        accentCache.put(key, out)
        return out
    }

    /** Avance de la canción (0..1) o -1 si no se sabe. Lo usan las pieles Vinilo y Casete. */
    fun progressOf(c: MediaController?): Float = progressOf(c?.playbackState, c?.metadata)
    private fun progressOf(st: PlaybackState?, md: MediaMetadata?): Float {
        st ?: return -1f
        val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        if (dur <= 0) return -1f
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING && st.lastPositionUpdateTime > 0)
            pos += ((android.os.SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        return (pos.toFloat() / dur).coerceIn(0f, 1f)
    }

    /** ¿Suena algo? (liviano: sin carátula ni colores) */
    fun isPlayingNow(ctx: Context): Boolean = controller(ctx)?.let { isPlaying(it) } ?: false

    /** Título y artista de lo que suena ahora (o lo último que sonó). */
    /** ¿Está sonando algo ahora mismo? (para la Pila inteligente) */
    fun playingNow(ctx: Context): Boolean = try { controller(ctx)?.let { isPlaying(it) } ?: false } catch (e: Exception) { false }

    fun track(ctx: Context): Pair<String, String>? {
        val c = try { controller(ctx) } catch (e: Exception) { null } ?: return null
        return trackOf(c.metadata ?: return null)
    }
    private fun trackOf(md: MediaMetadata): Pair<String, String>? {
        val title = clean(md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.description?.title?.toString() ?: "")
        val artist = clean(md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.description?.subtitle?.toString() ?: "")
        return if (title.isBlank()) null else Meta.split(title, artist)
    }

    /** Carátula de lo que suena (sin descargar). */
    fun art(ctx: Context): Bitmap? {
        val c = try { controller(ctx) } catch (e: Exception) { null } ?: return null
        return c.metadata?.let { artFor(ctx, it, download = false) }
    }

    /** Avance de lo que suena (0..1) o -1. */
    fun progress(ctx: Context): Float = try { progressOf(controller(ctx)) } catch (e: Exception) { -1f }

    // ------------------------------------------------------------------ Estado compartido

    /**
     * Foto de lo que se ve de la música: si dos fotos son iguales, ningún widget tiene por qué
     * redibujarse. El avance va en tramos de 5 s (así un salto en la canción sí cuenta).
     */
    data class Snapshot(
        val pkg: String? = null, val title: String? = null, val artist: String? = null,
        val playing: Boolean = false, val state: Int = PlaybackState.STATE_NONE, val positionStep: Long = 0,
        val artId: Int = 0, val artUri: String? = null, val artVersion: Int = 0,
    ) {
        val empty get() = pkg == null
    }

    /** La foto de una sesión (o vacía si no hay ninguna). */
    fun snapshotOf(c: MediaController?, artVersion: Int = this.artVersion): Snapshot {
        if (c == null) return Snapshot(artVersion = artVersion)
        val md = c.metadata
        return Snapshot(c.packageName, md?.getString(MediaMetadata.METADATA_KEY_TITLE), md?.getString(MediaMetadata.METADATA_KEY_ARTIST),
            isPlaying(c), c.playbackState?.state ?: PlaybackState.STATE_NONE, (c.playbackState?.position ?: 0L) / 5_000L,
            md?.getBitmap(MediaMetadata.METADATA_KEY_ART)?.generationId ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?.generationId ?: 0,
            md?.getString(MediaMetadata.METADATA_KEY_ART_URI) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI), artVersion)
    }

    private val _state = kotlinx.coroutines.flow.MutableStateFlow(Snapshot())
    /**
     * Lo que suena, como estado observable: emite solo cuando la foto cambia. La app lo escucha
     * una vez (al arrancar) para redibujar los widgets, el Escenario y el registro de giras.
     */
    val state: kotlinx.coroutines.flow.StateFlow<Snapshot> = _state

    /** Vuelve a leer la sesión y actualiza [state] (no emite si nada visible cambió). */
    fun refresh(ctx: Context) {
        val c = try { controller(ctx) } catch (e: Exception) { ErrorLog.quiet(e, "NowPlaying.refresh"); null }
        meta = c?.metadata; playback = c?.playbackState; ctrl = c
        refreshedAt = android.os.SystemClock.elapsedRealtime()
        _state.value = snapshotOf(c)
    }

    // Lo último leído de la sesión, para dibujar sin volver a preguntarle al sistema
    @Volatile private var meta: MediaMetadata? = null
    @Volatile private var ctrl: MediaController? = null
    @Volatile private var playback: PlaybackState? = null
    @Volatile private var refreshedAt = 0L
    /** Red de seguridad: si nadie avisó en 30 s (o nunca), se vuelve a leer. */
    private const val STALE_MS = 30_000L

    /** Lo que suena según el estado compartido (lo lee de nuevo solo si está viejo). */
    fun current(ctx: Context): Snapshot {
        if (refreshedAt == 0L || android.os.SystemClock.elapsedRealtime() - refreshedAt > STALE_MS) refresh(ctx)
        return _state.value
    }
    /**
     * La sesión que se está mostrando, sin volver a buscarla entre todas (la búsqueda es lo caro).
     * Para dibujar; los botones usan [controller], siempre en vivo.
     */
    fun currentController(ctx: Context): MediaController? { current(ctx); return ctrl }
    /** Título y artista limpios, del estado compartido. */
    fun currentTrack(ctx: Context): Pair<String, String>? { current(ctx); return meta?.let { trackOf(it) } }
    /** ¿Suena?, del estado compartido. */
    fun currentPlaying(ctx: Context): Boolean = current(ctx).playing
    /** Carátula (sin descargar), del estado compartido. */
    fun currentArt(ctx: Context): Bitmap? { current(ctx); return meta?.let { artFor(ctx, it, download = false) } }
    /** Avance 0..1 (o -1), calculado con la hora: no hace falta preguntarle al sistema. */
    fun currentProgress(ctx: Context): Float { current(ctx); return progressOf(playback, meta) }
}
