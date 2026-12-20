package com.hossa.redoble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Catálogo de escenas desde internet: agrega escenas al fondo animado sin publicar una versión.
 *
 * - Se baja de la versión `catalogo` del repositorio (`scenes.json` + `scenes.json.sig`).
 * - Solo se acepta si su firma (SHA256withRSA) coincide con [PUBLIC_KEY], la clave pública con la
 *   que se firma la app. La clave vieja de la app es pública y NO sirve para firmar el catálogo.
 * - Todo se valida (ids, nombres de archivo, categorías, tamaños) y cada miniatura o video se pide
 *   fijado a un commit y se comprueba con su SHA-256 (los videos, en [VideoStore]).
 * - Lo aceptado queda guardado: el fondo animado lo lee al arrancar aunque no haya internet.
 */
object Catalog {
    /** Clave pública RSA 4096 de la app (certificado «CN=Prisma Widgets», el de la rotación v3). */
    private const val PUBLIC_KEY =
        "MIICIjANBgkqhkiG9w0BAQEFAAOCAg8AMIICCgKCAgEAth0NiZlMNMa6bEht4+C96myAHFLeR4jhkdK3MvX9gcEbkC/z8C65wvdIMxSezHx1GJtj/oQ5po1n5lgm5iH6PjDhhccOQ4bnrZa86yu2MqVSwHS94t65hxYDqAfBLFW4LAmKG1ZP99TAmlCKTg2ZnPo23D10vpNxN5R3JebDrN1LyS5geI85Y5xkIaywhdPY9KNVAndMsCFec1tyEJoxQceTOK8A51pCYIKjH2fg1wUpfTnCE6L4DTQVLHXcPKB9932BzyEdA1Ajc/jfqekP1CIH0TuRGCd8kn4uc1r4s1LRO/FEi1VkU05rgeuKC+oAoQIWns5vnykb+n7XLSscSiKG/rk/XiPF8aFnUFGoQTYI11K22SaMj1+krmNS6dsTb0lt2ysMi/Ctw0tjWOLwWM7BMg9VfxhlOxgMetOJJUpxPJ92MCldpYOz0LnLA5kWYEPAkRU4199h5LyzFN2osgkuuup6jJ7aDvL1i48Mahy0fUzNcikSfwuIxmM1B8PBT0Rl7Q1UGCLxz8JOLfFPjq3C7VYN6oBAihlnaj5Asut5cW0oIbvVGsTEKbmHT4RLtOw3n89z8YffzCGZ63DdHN+7qjDaWhkD1bViaD/eKsASnwG/2UKoN03RgLHLFfHpcQZ7kGIuBqynhQzD12Zi8ekApWr2oBgH/3+jOb40WFUCAwEAAQ=="
    private const val BASE = "https://github.com/hossa2016/redoble/releases/download/catalogo/"
    private const val REFRESH_MS = 12 * 60 * 60 * 1000L
    private const val MAX_JSON = 256 * 1024
    private const val MAX_SCENES = 60
    private const val MAX_THUMB = 400 * 1024

    private val ID = Regex("^[a-z0-9_]{2,30}$")
    private val FILE = Regex("^[a-z0-9_]{1,40}$")
    private val PIN = Regex("^[0-9a-f]{40}$")
    private val HEX64 = Regex("^[0-9a-f]{64}$")

    /** Para las pruebas: otra clave (en la app siempre es [PUBLIC_KEY]). */
    @Volatile internal var keyOverride: java.security.PublicKey? = null

    private val io = Executors.newSingleThreadExecutor()
    private val thumbs = android.util.LruCache<String, Bitmap>(12)

    private fun dir(ctx: Context) = File(ctx.filesDir, "catalog").apply { mkdirs() }
    private fun thumbFile(ctx: Context, name: String) = File(File(dir(ctx), "thumbs").apply { mkdirs() }, "$name.jpg")

    // ------------------------------------------------------------------ Firma

    private fun key(): java.security.PublicKey = keyOverride ?: java.security.KeyFactory.getInstance("RSA")
        .generatePublic(java.security.spec.X509EncodedKeySpec(android.util.Base64.decode(PUBLIC_KEY, android.util.Base64.DEFAULT)))

    /** ¿La firma de [json] es de la clave de la app? */
    fun verify(json: ByteArray, sig: ByteArray): Boolean = try {
        java.security.Signature.getInstance("SHA256withRSA").run { initVerify(key()); update(json); verify(sig) }
    } catch (e: Exception) { false }

    // ------------------------------------------------------------------ Lectura y validación

    class Parsed(val scenes: List<VideoScenes.Info>, val videos: Map<String, VideoStore.Meta>, val thumbs: Map<String, Pair<String, String>>)

    /**
     * Lee y valida el catálogo. Descarta en silencio lo que no entiende o no cumple; null si el
     * formato no es el esperado o la app es más vieja que [minVersionCode].
     */
    fun parse(text: String, lang: String, versionCode: Int, builtinIds: Set<String>, knownVideos: Set<String>): Parsed? = try {
        val o = JSONObject(text)
        if (o.optInt("format") != 1 || versionCode < o.optInt("minVersionCode", 0)) null else {
            val videos = LinkedHashMap<String, VideoStore.Meta>()
            o.optJSONArray("videos")?.let { a ->
                for (i in 0 until minOf(a.length(), MAX_SCENES * 2)) {
                    val v = a.optJSONObject(i) ?: continue
                    val name = v.optString("name"); val sha = v.optString("sha256"); val pin = v.optString("pin")
                    val mb = v.optDouble("mb", -1.0)
                    if (FILE.matches(name) && HEX64.matches(sha) && PIN.matches(pin) && mb > 0 && mb <= 25 && name !in knownVideos)
                        videos[name] = VideoStore.Meta(sha, mb, pin)
                }
            }
            val ok = knownVideos + videos.keys
            val cats = VideoScenes.CATEGORIES.map { it.first }.toSet()
            val scenes = ArrayList<VideoScenes.Info>(); val th = LinkedHashMap<String, Pair<String, String>>()
            val a = o.optJSONArray("scenes")
            if (a != null) for (i in 0 until minOf(a.length(), MAX_SCENES)) {
                val s = a.optJSONObject(i) ?: continue
                val id = s.optString("id")
                if (!ID.matches(id) || id in builtinIds || id == "propio" || scenes.any { it.id == id }) continue
                val base = s.optString("base"); val over = s.optString("over").ifBlank { null }
                if (base !in ok || (over != null && over !in ok)) continue
                val cat = s.optString("category").takeIf { it in cats } ?: continue
                fun local(k: String, max: Int) = s.optJSONObject(k)?.let { m -> (m.optString(lang).ifBlank { m.optString("es") }).trim().take(max) }.orEmpty()
                val name = local("name", 40).ifBlank { continue }
                val t = s.optJSONObject("thumb")
                val tf = t?.optString("file").orEmpty(); val tsha = t?.optString("sha256").orEmpty(); val tpin = t?.optString("pin").orEmpty()
                val thumb = if (FILE.matches(tf) && HEX64.matches(tsha) && PIN.matches(tpin)) { th[tf] = tsha to tpin; tf } else null
                scenes += VideoScenes.Info(id, name, local("desc", 120), base, over, s.optBoolean("fire"), cat = cat, thumbFile = thumb)
            }
            Parsed(scenes, videos, th)
        }
    } catch (e: Exception) { ErrorLog.quiet(e, "Catalog.parse"); null }

    private fun versionCode(ctx: Context): Int = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()
    } catch (e: Exception) { 0 }

    private fun install(ctx: Context, json: ByteArray): Boolean {
        val p = parse(String(json, Charsets.UTF_8), I18n.lang(ctx), versionCode(ctx), VideoScenes.ALL.map { it.id }.toSet(), VideoStore.knownNames()) ?: return false
        VideoStore.extra = p.videos
        VideoScenes.remote = p.scenes
        pendingThumbs = p.thumbs
        return true
    }
    @Volatile private var pendingThumbs: Map<String, Pair<String, String>> = emptyMap()

    /** Al arrancar la app (también el proceso del fondo animado): lo guardado, si su firma vale. */
    fun loadCached(ctx: Context) {
        try {
            val j = File(dir(ctx), "scenes.json"); val s = File(dir(ctx), "scenes.json.sig")
            if (!j.isFile || !s.isFile || j.length() > MAX_JSON) return
            val json = j.readBytes()
            if (verify(json, s.readBytes())) install(ctx, json) else { j.delete(); s.delete() }
        } catch (e: Exception) { ErrorLog.quiet(e, "Catalog.loadCached") }
    }

    /**
     * Pide el catálogo (como mucho cada 12 h, o siempre con [force]) y baja las miniaturas que falten.
     * [changed] se llama desde el hilo de fondo solo si cambió algo visible.
     */
    fun refresh(ctx: Context, force: Boolean = false, changed: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        val stamp = File(dir(app), "checked")
        if (!force && System.currentTimeMillis() - stamp.lastModified() < REFRESH_MS) return
        io.execute {
            try {
                val before = VideoScenes.remote.map { it.id }
                val json = download(BASE + "scenes.json", MAX_JSON); val sig = download(BASE + "scenes.json.sig", 4096)
                var news = false
                if (json != null && sig != null && verify(json, sig)) {
                    val old = File(dir(app), "scenes.json").takeIf { it.isFile }?.readBytes()
                    if (old == null || !old.contentEquals(json)) {
                        if (install(app, json)) {
                            File(dir(app), "scenes.json").writeBytes(json); File(dir(app), "scenes.json.sig").writeBytes(sig)
                            news = VideoScenes.remote.map { it.id } != before
                        }
                    }
                    stamp.writeText(System.currentTimeMillis().toString()); stamp.setLastModified(System.currentTimeMillis())
                }
                if (fetchThumbs(app) || news) changed?.invoke()
            } catch (e: Exception) { ErrorLog.quiet(e, "Catalog.refresh") }
        }
    }

    /** Baja y comprueba las miniaturas que falten; true si bajó alguna. */
    private fun fetchThumbs(ctx: Context): Boolean {
        var got = false
        for ((name, v) in pendingThumbs) {
            val (sha, pin) = v
            val f = thumbFile(ctx, name)
            if (f.isFile) continue
            for (base in listOf("https://raw.githubusercontent.com/hossa2016/redoble/$pin/videos/thumbs/",
                "https://cdn.jsdelivr.net/gh/hossa2016/redoble@$pin/videos/thumbs/")) {
                val b = download("$base$name.jpg", MAX_THUMB) ?: continue
                if (sha256(b) == sha) { f.writeBytes(b); got = true; break }
            }
        }
        return got
    }

    /** Miniatura de una escena del catálogo (null si aún no está bajada). */
    fun thumb(ctx: Context, name: String): Bitmap? {
        thumbs.get(name)?.let { return it }
        val f = thumbFile(ctx, name); if (!f.isFile) return null
        return try { BitmapFactory.decodeFile(f.path)?.also { thumbs.put(name, it) } } catch (e: Exception) { null }
    }

    private fun sha256(b: ByteArray) = java.security.MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun download(url: String, max: Int): ByteArray? = try {
        val c = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 20_000; instanceFollowRedirects = true }
        try {
            if (c.responseCode != 200 || c.contentLengthLong > max) null
            else c.inputStream.use { inp ->
                val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16 * 1024); var n: Int; var total = 0
                while (inp.read(buf).also { n = it } > 0) { total += n; if (total > max) return@use null; out.write(buf, 0, n) }
                out.toByteArray()
            }
        } finally { c.disconnect() }
    } catch (e: Exception) { null }
}
