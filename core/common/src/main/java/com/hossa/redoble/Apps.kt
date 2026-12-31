package com.hossa.redoble

import android.content.Context
import android.content.Intent
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

data class AppEntry(val label: String, val pkg: String)

object Apps {
    private val labels = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun label(ctx: Context, pkg: String): String = labels.getOrPut(pkg) {
        // Primero lo ya leído: preguntarle a Android obliga a abrir esa app
        ready?.firstOrNull { it.pkg == pkg }?.let { return@getOrPut it.label }
        val sp = ctx.getSharedPreferences("nombres_apps", Context.MODE_PRIVATE)
        if (sp.getString("lang", "") == Locale.getDefault().toLanguageTag()) sp.getString("a:$pkg", null)?.substringAfter('|')?.let { return@getOrPut it }
        val pm = ctx.packageManager
        try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
    }

    // Leer el nombre de una app obliga a Android a abrirla: con cien o más son varios segundos. Por eso va siempre en
    // segundo plano, y cada nombre queda guardado hasta que esa app se actualice.
    @Volatile private var ready: List<AppEntry>? = null
    private val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
    private fun query(ctx: Context) = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).filter { it.activityInfo.packageName != ctx.packageName }.distinctBy { it.activityInfo.packageName }

    /** Las apps que se pueden abrir y el tipo que declara cada una (sin nombres: rápido). */
    fun kinds(ctx: Context): Map<String, Int> = query(ctx).associate { it.activityInfo.packageName to (it.activityInfo.applicationInfo?.category ?: -1) }

    /** Las apps con su nombre, por orden alfabético. Tarda: nunca en el hilo principal (para eso está [load]). */
    @Synchronized fun launchable(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager; val lang = Locale.getDefault().toLanguageTag()
        val sp = ctx.getSharedPreferences("nombres_apps", Context.MODE_PRIVATE); val old = if (sp.getString("lang", "") == lang) sp.all else emptyMap<String, Any?>()
        val e = sp.edit().clear().putString("lang", lang); var fresh = false
        val collator = Collator.getInstance(Locale("es", "CO")).apply { strength = Collator.PRIMARY }
        val list = query(ctx).map { r ->
            // La carpeta de instalación cambia con cada actualización de esa app
            val pkg = r.activityInfo.packageName; val mark = Integer.toHexString(r.activityInfo.applicationInfo?.sourceDir.orEmpty().hashCode()) + "|"
            val name = (old["a:$pkg"] as? String)?.takeIf { it.startsWith(mark) }?.substring(mark.length) ?: run { fresh = true; try { r.loadLabel(pm).toString() } catch (x: Exception) { pkg } }
            e.putString("a:$pkg", mark + name); AppEntry(name, pkg)
        }.sortedWith { a, b -> collator.compare(a.label, b.label) }
        if (fresh || old.size != list.size + 1) e.apply()
        ready = list; return list
    }
    /** Lo último leído en esta sesión, o null si todavía no se ha leído. */
    fun known(): List<AppEntry>? = ready
    /** Lee la lista en segundo plano; [done] llega en ese otro hilo. */
    fun load(ctx: Context, done: (List<AppEntry>) -> Unit = {}) { val app = ctx.applicationContext; pool.execute { val l = try { launchable(app) } catch (e: Exception) { ready.orEmpty() }; done(l) } }

    /** Quita tildes y pasa a minúsculas para buscar. */
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)

    fun initial(label: String): String {
        val c = normalize(label).firstOrNull()?.uppercaseChar() ?: '#'
        return if (c in 'A'..'Z') c.toString() else "#"
    }
}
