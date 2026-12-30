package com.hossa.redoble

import com.hossa.redoble.scenes.R

import android.content.Context
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Videos de fondo: las de cristal y algunas más vienen dentro de la app y las demás se descargan
 * la primera vez que se eligen (≈1-3 MB cada una) y quedan guardadas en el teléfono.
 * Si no hay internet, el fondo usa la Fogata hasta que la descarga termine.
 */
object VideoStore {
    private val BUNDLED = mapOf(
        "vid_fogata" to R.raw.vid_fogata, "vid_chispas" to R.raw.vid_chispas, "vid_brasas" to R.raw.vid_brasas,
        "vid_luces" to R.raw.vid_luces, "vid_copos" to R.raw.vid_copos, "vid_cafe" to R.raw.vid_cafe,
        "vid_escenario" to R.raw.vid_escenario, "vid_ambar" to R.raw.vid_ambar,
        "vid_acanalado" to R.raw.vid_acanalado, "vid_gotas" to R.raw.vid_gotas, "vid_pliegues" to R.raw.vid_pliegues,
        "vid_facetas" to R.raw.vid_facetas, "vid_anillos" to R.raw.vid_anillos, "vid_seda_lila" to R.raw.vid_seda_lila,
    )
    /** Tamaño aproximado (MB) de cada video que se descarga, para avisar antes. */
    private val SIZE_MB = mapOf("vid_agua" to 1.2, "vid_aurora" to 0.7, "vid_bateria" to 2.0, "vid_brasero" to 0.9,
        "vid_ciudad" to 0.6, "vid_cristal" to 1.5, "vid_estallido" to 2.3, "vid_hojas" to 0.4,
        "vid_neon" to 2.1, "vid_nieve" to 1.0, "vid_ondas" to 1.5, "vid_oro" to 1.5, "vid_ventana" to 1.0)
    // Dos copias públicas del mismo archivo, fijadas a un commit (no a una rama que puede
    // cambiar): si una falla se prueba la otra
    private const val PIN = "4243e175818364aef170a6136cf705b7c734315f"
    private val MIRRORS = listOf(
        "https://raw.githubusercontent.com/hossa2016/redoble/$PIN/videos/",
        "https://cdn.jsdelivr.net/gh/hossa2016/redoble@$PIN/videos/",
    )
    /** Huella SHA-256 de cada video: lo descargado se comprueba antes de usarlo. */
    val SHA256 = mapOf(
        "vid_agua" to "a43bdbe4d3ed737d7687429e2c492f767fc07887888f402482a092d108c4690a",
        "vid_aurora" to "2603895445dd98e7b6386484637768bad828558b8c7110b91e8d94a1a4c05735",
        "vid_bateria" to "eecf43f905b2bca0c1054a5712f50d60a857775d41e508f6f0403959d0f08cee",
        "vid_brasero" to "53d63e3d5ee7ef77e814ae17cb457d06fac4f1f70c590d14f772ae31848d8b2d",
        "vid_ciudad" to "6a792466de9adf6c8203e2457aecb26f4a4f1841b70c2b1c07129d1480db91a4",
        "vid_cristal" to "1b2b83880cf4500d6f242b5d6dfff638a77388bb4a31350e7a0e815ab6507ce8",
        "vid_estallido" to "399ea0773e4eb3a5083cac3f629844cea0e52a7241e2208b87309831e4938b10",
        "vid_hojas" to "2e71331cc9fece5ca285fafe8e1e1df34d6ad1fc4f90579eeab778278e0a3696",
        "vid_neon" to "ada70b0d3103b7da0f41d9a021e65af22d950577e1a5cc13161b691d79388273",
        "vid_nieve" to "95e7537cf47d6cd451d4902866cbb623e05b5600aaf234943fcc2cb88cbb7461",
        "vid_ondas" to "15efbbeffc3276ba2c4bae74a6aaf1686aa2565b12b9e60a4503256373d2cfe1",
        "vid_oro" to "764657ed17054b9b30f3a980659faf48762b7ccd4142c72f2f0699ef7432b422",
        "vid_ventana" to "4cd678aecb6b4e64c75d71bce348bd5319b9cc14d756330b0a7e6fbb271efcd1",
    )

    /** Video que no trae la app, anunciado por el catálogo: huella, tamaño y commit fijo. */
    class Meta(val sha: String, val mb: Double, val pin: String)
    @Volatile internal var extra: Map<String, Meta> = emptyMap()
    /** Nombres de video que la app ya conoce (incluidos o con huella propia). */
    fun knownNames(): Set<String> = BUNDLED.keys + SHA256.keys
    private fun shaOf(name: String) = SHA256[name] ?: extra[name]?.sha
    private fun mbOf(name: String) = SIZE_MB[name] ?: extra[name]?.mb

    private fun sha256(f: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { inp -> val buf = ByteArray(64 * 1024); while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
    private val io = Executors.newSingleThreadExecutor()
    private val running = HashSet<String>()
    private val listeners = mutableListOf<() -> Unit>()

    private fun dir(ctx: Context) = File(ctx.filesDir, "videos").apply { mkdirs() }
    private fun file(ctx: Context, name: String) = File(dir(ctx), "$name.mp4")

    fun has(ctx: Context, name: String) = name in BUNDLED || file(ctx, name).let { it.exists() && it.length() > 10_000 && checked(ctx, it, name) }

    /** Marca de «huella ya comprobada» junto al video. */
    private fun mark(f: File) = File(f.path + ".ok")

    /**
     * Videos bajados por versiones viejas (sin comprobar la huella): se comprueban una vez en segundo
     * plano. Mientras tanto se usan; si la huella no coincide se borran y se vuelven a pedir.
     */
    private fun checked(ctx: Context, f: File, name: String): Boolean {
        if (mark(f).exists() || shaOf(name) == null) return true
        val app = ctx.applicationContext
        if (synchronized(running) { running.add("verificar:$name") }) io.execute {
            try {
                if (sha256(f) == shaOf(name)) mark(f).createNewFile()
                else { f.delete(); synchronized(listeners) { listeners.toList() }.forEach { try { it() } catch (e: Exception) { ErrorLog.quiet(e, "VideoStore:77") } } }
            } catch (e: Exception) { ErrorLog.quiet(e, "VideoStore:78") }
            synchronized(running) { running.remove("verificar:$name") }
        }
        return true
    }
    /** Borra del teléfono los videos retirados de la app (en el hilo de descargas). */
    fun dropRetired(ctx: Context) {
        val app = ctx.applicationContext
        io.execute { try { for (n in RETIRED) for (ext in listOf(".mp4", ".mp4.ok", ".mp4.part")) File(dir(app), n + ext).delete() } catch (e: Exception) { ErrorLog.quiet(e, "VideoStore:retirados") } }
    }
    /** «Concierto» se retiró en la 19.33.0: daba hasta 12 destellos por segundo (el límite seguro es 3). */
    private val RETIRED = listOf("vid_concierto")
    /** MB que ocupan los videos bajados (los que vienen dentro de la app no cuentan). */
    fun downloadedMb(ctx: Context): Double = (dir(ctx).listFiles { f -> f.name.endsWith(".mp4") }?.sumOf { it.length() } ?: 0L) / 1_048_576.0

    /** Borra los videos bajados salvo los de [keep] (la escena en uso y la de Escenario Vivo). Se vuelven a bajar al elegirlas. */
    fun clearDownloads(ctx: Context, keep: Collection<VideoScenes.Info>): Int {
        val need = keep.flatMap { listOfNotNull(it.base, it.over) }.toSet()
        var n = 0
        dir(ctx).listFiles()?.forEach { f ->
            val name = f.name.removeSuffix(".ok").removeSuffix(".mp4").removeSuffix(".part")
            if (name !in need && f.delete() && f.name.endsWith(".mp4")) n++
        }
        return n
    }

    fun ready(ctx: Context, s: VideoScenes.Info) = s.id == "propio" || (has(ctx, s.base) && (s.over == null || has(ctx, s.over)))
    fun sizeMb(s: VideoScenes.Info) = (mbOf(s.base) ?: 0.0) + (s.over?.let { mbOf(it) } ?: 0.0)
    fun downloading(id: String) = synchronized(running) { id in running }

    /** Dirección para reproducir el video, o null si todavía no está en el teléfono. */
    fun uri(ctx: Context, name: String): Uri? = BUNDLED[name]?.let { Uri.parse("android.resource://${ctx.packageName}/$it") }
        ?: file(ctx, name).takeIf { it.exists() && it.length() > 10_000 }?.let { Uri.fromFile(it) }

    /** El fondo animado escucha aquí para cambiar de escena cuando termina una descarga. */
    fun listen(l: () -> Unit) = synchronized(listeners) { listeners += l }
    fun unlisten(l: () -> Unit) = synchronized(listeners) { listeners -= l }

    /**
     * Descarga lo que falte de la escena. [progress] recibe 0..100; [done] true si quedó lista.
     * Ambos se llaman desde el hilo de descarga.
     */
    fun fetch(ctx: Context, s: VideoScenes.Info, progress: ((Int) -> Unit)? = null, done: ((Boolean) -> Unit)? = null) {
        if (ready(ctx, s)) { done?.invoke(true); return }
        val app = ctx.applicationContext
        if (!synchronized(running) { running.add(s.id) }) { done?.let { io.execute { it(ready(app, s)) } }; return }
        io.execute {
            val names = listOfNotNull(s.base, s.over).filter { !has(app, it) }
            var ok = true
            names.forEachIndexed { i, n ->
                if (ok) ok = get(app, n) { p -> progress?.invoke((i * 100 + p) / names.size) }
            }
            synchronized(running) { running.remove(s.id) }
            done?.invoke(ok)
            if (ok) synchronized(listeners) { listeners.toList() }.forEach { try { it() } catch (e: Exception) { ErrorLog.quiet(e, "VideoStore:111") } }
        }
    }

    private fun get(ctx: Context, name: String, progress: (Int) -> Unit): Boolean {
        val out = file(ctx, name); val tmp = File(out.path + ".part")
        // Un video del catálogo se pide fijado a su propio commit
        val mirrors = extra[name]?.let { m -> listOf("https://raw.githubusercontent.com/hossa2016/redoble/${m.pin}/videos/",
            "https://cdn.jsdelivr.net/gh/hossa2016/redoble@${m.pin}/videos/") } ?: MIRRORS
        // Sin huella conocida no se baja nada (así ningún catálogo puede pedir un archivo sin comprobar)
        if (shaOf(name) == null) return false
        for (base in mirrors) {
            try {
                val c = (URL("$base$name.mp4").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
                }
                if (c.responseCode != 200) { c.disconnect(); continue }
                val total = c.contentLengthLong
                // Tope: lo esperado con margen (o unos 77 MB si no se conoce); nada llena el teléfono
                val cap = ((mbOf(name) ?: 50.0) * 1.5 * 1024 * 1024).toLong() + 2_000_000L
                if (total > cap) { c.disconnect(); continue }
                c.inputStream.use { inp -> tmp.outputStream().use { o ->
                    val buf = ByteArray(32 * 1024); var n: Int; var got = 0L; var last = -1
                    while (inp.read(buf).also { n = it } > 0) {
                        o.write(buf, 0, n); got += n
                        if (got > cap) throw java.io.IOException("video demasiado grande")
                        if (total > 0) { val p = (got * 100 / total).toInt(); if (p != last) { last = p; progress(p) } }
                    }
                } }
                c.disconnect()
                val expected = shaOf(name)
                if (tmp.length() > 10_000 && expected != null && sha256(tmp) == expected && tmp.renameTo(out)) {
                    try { mark(out).createNewFile() } catch (e: Exception) { ErrorLog.quiet(e, "VideoStore:138") }
                    return true
                }
            } catch (e: Exception) { ErrorLog.quiet(e, "VideoStore:141") }
            tmp.delete()
        }
        return false
    }

    /** Escenas que faltan por bajar (para «Descargar todos»). */
    fun missing(ctx: Context) = VideoScenes.ALL.filter { !ready(ctx, it) }
}
