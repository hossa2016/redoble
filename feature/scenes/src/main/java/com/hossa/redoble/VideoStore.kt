package com.hossa.redoble

import com.hossa.redoble.scenes.R

import android.content.Context
import android.net.Uri
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Videos de fondo: los de cristal y la Fogata de luna vienen dentro de la app; los demás se descargan
 * la primera vez que se eligen (≈3 MB cada uno) y quedan guardados en el teléfono.
 * Si no hay internet, el fondo usa la Fogata de luna hasta que la descarga termine.
 */
object VideoStore {
    private val BUNDLED = mapOf(
        "vid_real_fogata" to R.raw.vid_real_fogata,
        "vid_acanalado" to R.raw.vid_acanalado, "vid_gotas" to R.raw.vid_gotas, "vid_pliegues" to R.raw.vid_pliegues,
        "vid_facetas" to R.raw.vid_facetas, "vid_anillos" to R.raw.vid_anillos, "vid_seda_lila" to R.raw.vid_seda_lila,
    )

    /** Fondos realistas (3-5 MB cada uno): commit fijo donde están guardados, huella y tamaño. */
    private const val PIN_REAL = "4dbed6729976fc7e1bf8377ecd95c7fbb6600bde"
    private val REAL: Map<String, Meta> by lazy { listOf(
        Triple("fogata", "02ca5038b23a02e901267c9d8de4d3ff3e887fc698ce3ca8a8ffb904f72e9f99", 3.2),
        Triple("lago", "62940e18bd8c282e1d9e378cd092779848d09b4aeb03def14efd3316765bb7c0", 3.2),
        Triple("brasas", "0f949f894cb480d4ccffcee6585d262b67ef6e01773e4c063328bbfa4c76da27", 3.1),
        Triple("ciudad", "c347800f7a4ef47fed9c0422673e80e8e40476e032b031499a00a6852763fa49", 2.6),
        Triple("lluviacafe", "0f54b0c3dc722a518763092b8f3b829edfca0243c35be9d312e450f54013ffe3", 3.2),
        Triple("ventana", "12f577b7b5d10ce59cd51ab565faab73b0344b4d4578a49066a3b2f865e65fbc", 3.2),
        Triple("vinilo", "5626f491edd8b3b958f893b6b69493960ce7503aa8b745c1559564ac8d82c268", 2.8),
        Triple("bateria2", "ffa6e5283957a38bf30ba078feb6f28307d0783b159b8b71f27e892284fcee6f", 3.2),
        Triple("guitarra", "5592cd15c30adbaf469306c68546f73c02ac81cffdbab93409d2fd77cb3636a2", 3.8),
        Triple("cuarzo", "127301d76d360dd83b4ae9eee8182683d22093b8b3830d9c81b4b4c568e731a0", 3.2),
        Triple("geoda", "b7567693654d26a79213b0e626d8d7366202e37c0a23c9a79006da50f276d9e5", 3.1),
        Triple("leon", "b6f23ebcf7edfd68bdc6b1be32f6d4f8727fa4cb4bb7b3146e25c0bc634c23a7", 3.1),
        Triple("tigre", "917689aa04476eebc9cca7767a7e04e8291b25a52f524e3c32b7e9297a626044", 3.1),
        Triple("pantera", "a19af1cade06bd3703b1dc707ff3a6c8f3c2ada5eee286c7f4e8823854874267", 3.0),
        Triple("lobo", "a3cde29ddd479b6b49e34feea83b31f597cc472bcb919739a089f95940af4292", 3.3),
        Triple("buho", "0e8c5076dad708372b4a5dd775bd3dc93f940259ce1429550388ee350aef1fda", 3.1),
        Triple("gato", "a5bf7df55ce0bcf1eeeaed0a7c38db9f529b25d6105733f88c6e08c7e64e5c6a", 3.0),
        Triple("artico", "3ba08a322d7494851d55248555f3efc156dd683d180569b523062c784dda9842", 3.1),
        Triple("zorro", "08836749ccaad926efa572300f18fbc2de8beb31c34d4a2ce2f706233dfca26d", 3.1),
        Triple("ciervo", "f33f8e57382723c4ebb7167ac3aa6e7e36b4fc31876365cf954ba83156ae81c4", 3.2),
        Triple("ballena", "0b59e716dfd55e78bbb90f7227793461f247b39958af8b29fdaf2399543d9cf6", 3.2),
        Triple("playa", "4e0863f8036c1f6748425ec4b02f435742266ed463aac6a729e467a503b334bc", 3.3),
        Triple("olivo", "1827ac237321250f0b8977438a03bf937a4b8580aca9bf187d94148e5532e09e", 3.2),
        Triple("ancla", "2940892d7ab8c861c5317cc00bf1e95cba6d59e7d20e1c09df32b62d55c708bf", 3.2),
        Triple("bote", "90e67128929ea61d08a0cea57b2ab4c53b5de5d9f4f996ecfa8672c9cb15009b", 3.3),
        Triple("niebla", "e6a892e82a4a49e5c3aa7f332446a61d802b6d9781121e3cc128979670d374d8", 3.2),
        Triple("muelle", "47409ef21162c141cfcadcabcba83349116c05e4164550e84100844e9624e201", 3.3),
        Triple("puente", "706d4100784875fe499bd2b620461672daaf559289d0c4c1ea93f27b9f4dfeb9", 3.3),
        Triple("luna", "9f840298a974e2fe29034c439cbdcd850b9d15f764441a5218efee6634811608", 3.0),
        Triple("casa", "d3aa3e8ccaed12cf5e806270b723ebc3fc98c69614f427b99de1bc42fc3f08c7", 3.6),
        Triple("torii", "f5228cde7518fe95525fca7a8e4216876db961fb8824e334386398dd4b988dfb", 3.2),
        Triple("tren", "b83c022f4613caf962212c3992020513f6e0d2cfff28c7c0adbbe90600e2a97a", 3.2),
        Triple("pozo", "865905d026bdde099df63f8940f4e6046b403cb7a1cbd7ca4bbdf89c1c471226", 3.1),
        Triple("faro2", "683eab1056e064c6c246ad2e49896e09583d765439dcbb746fa784cae058bdb4", 3.2),
        Triple("faro", "3e41ff1747afb8bc559daa84c96639f21e6e3f4b43c822f4333ae27833a05183", 3.3),
        Triple("castillo", "966669e7ac5d84114abaa30bc388025b1ecadab5b6df2545f0bed43a41b66419", 3.1),
        Triple("molino", "eec15012a56188870ca92bd91d855639793166d43fbef68757119a3c1117711b", 3.3),
        Triple("cabana", "a52a2b384e59f78f5d7a2ac09590cee55885f34226687f6ae6afbde82e122df2", 3.2),
        Triple("vagon", "4b37e61f85318d92a574b541f422190b24daad1c54d6c8368c677ccce082100e", 3.1),
        Triple("jardin", "c2f30615de7ef9195663e08cf507f9969af0753a2d18c7cd63fc054edec68630", 3.2),
        Triple("bicicleta", "6bf5c2aa1aeff1c9d349505decb55f01f1e8b90bd4c6b2c3ef4d593aea54d91c", 3.2),
        Triple("locomotora", "05c52cc6f44584ff2a77f47275151326653d390e701e73df281d494621191d78", 3.1),
        Triple("cafe", "395db6e2397b497cb9ae06a4273ea8af2c5ec25da887df6138b6d12817774dc2", 3.0),
        Triple("naranja", "fdcd61313a19f22d95f6d1e9b3217bc5be8f945835425763646efb85dbf77b7d", 3.3),
        Triple("deriva", "97ada90f4f3bbf634dd720464b02060ccbdd177b5f6f3c62165d9b11ca99647f", 3.3),
        Triple("verde", "3f5a6cc13abd62f908876368e18d75dbd12d6cf30ac1f27b8de637fe6718bf6e", 3.3),
        Triple("montana", "f8e7a403928a5c83e390363876918e08b2cde18381395ac76a636367ccb1c6f9", 3.2),
        Triple("cian", "214eb54fbb1d2529cbc29f191f9f09851274c64637340fac831832dd4c584217", 3.3),
        Triple("rojo", "d7c120b1dfb829c529d3162bc238865be877b371443b1e730ed0fc5b8051d783", 3.2),
        Triple("fortaleza", "757002b544b20f96b015ec870278d6dea73fb5542063d5912813d9c26ecb30d0", 3.2),
        Triple("cascadas", "f1e3a8bf68bba85d3cd689823b3f9eddfeefeebbcef7c7d461bdc354d72a15f3", 3.2),
        Triple("acantilado", "2b3456dc64a335e45f629a4dc06a5d24d41242933f5ac5429bafe8ad20d35761", 3.3),
        Triple("dragonhielo", "8fb75f1a19c903a600a15bf288325bf033164da0ccdb82ad97a40a2010f6631c", 3.2),
        Triple("dragonrayo", "d91e79683fe2713f6738fba7c2ab63c52550d1823c024b35d697507b42ecd8a3", 3.2),
        Triple("dragonlava", "b1d3481090f4bff97a57528fd0b5b241a839e29324f351d9c065febd9c399b5e", 3.2),
        Triple("sombra", "c5575e08fb7dcddcaee763ae25c3026665ad5789ceceea0431bfabffe0bf79b6", 3.2),
        Triple("guardian", "603a47fdbb0cfaeecb1797cb236f3b1b927a08afdc6a7875b2ede67924070c6c", 3.2),
        Triple("guerrera", "a493c8409a34d0efe6a3561cda0e17b29c2589903218266972a322106c89b4d8", 3.2),
        Triple("astronauta", "1245ac80bd96965297aa6a2683c4222c501dcf6234cde231fd3c619766318b99", 3.2),
        Triple("hangar", "73703ad1673519d075c3c76667b0e71e3a87dbe27432b68aa7ef67ae14ce6abb", 3.1),
        Triple("obelisco", "a574640a9e627c0ce159028eb720410104817ad59212d225531752450da0b651", 3.3),
        Triple("neonciudad", "9b6df6fe6fac2bfefbc50c856a816728ac49eb7e9988ef1d34067b8c075b3f76", 3.0),
        Triple("marte", "7620f9e0b816f756ecf47d8e16ced0cf39762576010dd769d9d9f5da6043d09e", 3.2),
        Triple("mascara", "0d2b53d6c44bb5be7688888cd54bc154d3e74bca628ab78e64f15360a3dbaeb4", 3.2),
        Triple("kraken", "460054e0799d53264b5ed91666dd2d95864a943d0101568a033dec1a102bf9e3", 3.3),
        Triple("bosque", "518d1b776b10ccf6238038a95af03a977959c5f1ecd7b790775cc2d0a35d8ea1", 3.1),
        Triple("pasillo", "d8eb52cbcf2ac258e382d497f42a256df48331d5596e8f0677f14e572d754ee3", 3.1),
        Triple("catedral", "201502532dde9ae9e9843dc93ca3bd40b9cdfac341ae9b61aee640dd51dbe576", 3.2),
        Triple("burbujas", "b7f54cb35a6261c40b483f6334bf175655f9ca793284129557b014f28a117099", 3.2),
        Triple("cinta", "d197c67a9466af9cafde06bd0ca6a9ae7506229aa7667d2a1cb371b53d9614b8", 3.2),
        Triple("nudo", "f6e03a529dfa31021158577a7e47e25828aeb94842202b4269ab786ff3ec4e3e", 3.2),
        Triple("ola", "041c9d9d832034f4b354f4c3b98fcf2669daa4058792d4b2030db7df5e1915d0", 3.3),
        Triple("espiral", "18bd9633a1a6ddab278b41a79e48bb2904f3e5355f718c967143755dbf116b5e", 3.2),
        Triple("norte", "bbcdba2fbf460d9b2bf56aab3aff8025721fbcd9399f834500778dc1ce3d77e2", 3.0),
        Triple("rubi", "a1b556152f0d78c653e4e21647c546fae34f0193ef41334ed8e5180aa67eb84b", 3.2),
        Triple("ambar", "9f2efc4fff8ea917c25d1ef011ba1fc3482a222f4a2d7d526ff4a86dcd42c315", 3.3),
        Triple("nebulosa", "6ddd1ce8543696cd6e41ca183ce4211e9ae8e5b3a32f09a21e34f48ab999c9f3", 3.3),
        Triple("blanco", "a8bef924195ec461d0349a517229e2dd70398cd6c8fe3a0cd064f0cbe199d8aa", 3.1),
        Triple("cobre", "c176d119215811e298765d076c3fc53a749abb2ba929b8f40a9930026108abe1", 3.1),
        Triple("angular", "c4eb9644910f99b15d3d6c4997df9f2b35db74065147e4929b650927daf7e549", 3.1),
        Triple("monoplaza", "d536af9a0d402b66c96bc5642437575149fba2e21ba8176df2007e7bdae8572e", 3.2),
        Triple("pickup", "6987a910b97b2bf9a3dc1999d36c7bbe2d45a04ebc51b20d605477059e1a5744", 3.2),
        Triple("todoterreno", "2734e412dd0ba55f3a2ecee7c774b38e3b3ef79978a846748b9b2d2906c89102", 3.1),
    ).associate { (n, sha, mb) -> "vid_real_$n" to Meta(sha, mb, PIN_REAL) } }
    /** Huella SHA-256 de cada video descargable: lo bajado se comprueba antes de usarlo. */
    val SHA256: Map<String, String> get() = REAL.mapValues { it.value.sha }
    private fun meta(name: String) = REAL[name] ?: extra[name]

    /** Video que no trae la app, anunciado por el catálogo: huella, tamaño y commit fijo. */
    class Meta(val sha: String, val mb: Double, val pin: String)
    @Volatile internal var extra: Map<String, Meta> = emptyMap()
    /** Nombres de video que la app ya conoce (incluidos o con huella propia). */
    fun knownNames(): Set<String> = BUNDLED.keys + REAL.keys
    private fun shaOf(name: String) = meta(name)?.sha
    private fun mbOf(name: String) = meta(name)?.mb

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
    /** Retirados: «Concierto» (destellaba demasiado) y, en la 19.41.0, los clips cuyo origen no se pudo comprobar. */
    private val RETIRED = listOf("concierto", "fogata", "chispas", "brasas", "luces", "copos", "cafe", "escenario", "ambar", "agua", "aurora", "bateria", "brasero",
        "ciudad", "cristal", "estallido", "hojas", "neon", "nieve", "ondas", "oro", "ventana").map { "vid_$it" }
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
        ?: file(ctx, name).takeIf { it.exists() && it.length() > 10_000 }?.let { Uri.fromFile(it) } ?: OLDER[name]?.let { uri(ctx, it) }
    /** Videos rehechos: mientras baja el nuevo se sigue viendo el anterior, que después se borra. */
    private val OLDER = mapOf("vid_real_bateria2" to "vid_real_bateria")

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
        // Sin huella conocida no se baja nada (así ningún catálogo puede pedir un archivo sin comprobar)
        val m = meta(name) ?: return false
        // Dos copias públicas del mismo archivo, fijadas a un commit: si una falla se prueba la otra
        val mirrors = listOf("https://raw.githubusercontent.com/hossa2016/redoble/${m.pin}/videos/",
            "https://cdn.jsdelivr.net/gh/hossa2016/redoble@${m.pin}/videos/")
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
                    OLDER[name]?.let { old -> file(ctx, old).delete(); mark(file(ctx, old)).delete() }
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
