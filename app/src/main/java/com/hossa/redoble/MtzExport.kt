package com.hossa.redoble

import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Tema de íconos para Xiaomi/HyperOS (.mtz, experimental). Es un zip con:
 *   description.xml  (datos del tema)
 *   icons            (otro zip con un PNG por app: «paquete.png» y «actividad.png»)
 * Lo mismo que usan los temas de la tienda, solo con íconos.
 */
object MtzExport {
    fun build(ctx: Context): File {
        val mode = Prefs.iconMode(ctx)
        val pm = ctx.packageManager
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val acts = pm.queryIntentActivities(launch, 0)
        val icons = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                val done = HashSet<String>()
                fun put(name: String, png: ByteArray) {
                    if (!done.add(name)) return
                    zos.putNextEntry(ZipEntry(name)); zos.write(png); zos.closeEntry()
                }
                for (ri in acts) {
                    val pkg = ri.activityInfo.packageName
                    if (pkg == ctx.packageName) continue
                    val bmp = try { IconStyles.plated(ctx, pkg, mode) } catch (e: Exception) { null } ?: continue
                    val png = ByteArrayOutputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it); it.toByteArray() }
                    // Raíz (HyperOS reciente) y res/drawable-xxhdpi (MIUI y HyperOS anteriores)
                    for (dir in listOf("", "res/drawable-xxhdpi/")) {
                        put("$dir$pkg.png", png)
                        put(dir + ri.activityInfo.name + ".png", png)
                    }
                }
            }
            baos.toByteArray()
        }
        val dir = File(ctx.cacheDir, "temas").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }  // solo se guarda el último
        val name = "Prisma_" + IconStyles.name(mode).replace(" ", "_") + "_" +
            java.text.SimpleDateFormat("MMdd_HHmm", java.util.Locale.US).format(java.util.Date()) + "_" + (System.currentTimeMillis() % 100000) + ".mtz"
        val out = File(dir, name)
        FileOutputStream(out).use { fos ->
            ZipOutputStream(fos).use { zos ->
                zos.putNextEntry(ZipEntry("description.xml")); zos.write(description(ctx, mode).toByteArray()); zos.closeEntry()
                zos.putNextEntry(ZipEntry("icons")); zos.write(icons); zos.closeEntry()
            }
        }
        return out
    }

    private fun description(ctx: Context, mode: Int) = """<?xml version="1.0" encoding="utf-8"?>
<theme>
    <title>Prisma · ${IconStyles.name(mode)}</title>
    <author>Prisma Widgets</author>
    <designer>Prisma Widgets</designer>
    <version>${BuildConfig.VERSION_NAME}</version>
    <platform>2</platform>
    <description>Íconos con el estilo ${IconStyles.name(mode)} de Prisma Widgets</description>
    <defaults>0</defaults>
    <hasWallpaper>false</hasWallpaper>
    <hasLockWallpaper>false</hasLockWallpaper>
</theme>
"""

    /** Copia a Descargas/Prisma y devuelve la ruta (para la app Temas), o null si no se pudo. */
    fun toDownloads(ctx: Context, f: File): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        return try {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, f.name)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Prisma")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: return null
            ctx.contentResolver.openOutputStream(uri)?.use { os -> f.inputStream().use { it.copyTo(os) } }
            @Suppress("DEPRECATION")
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Prisma/" + f.name).absolutePath
        } catch (e: Exception) { null }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("mtz", Context.MODE_PRIVATE)

    /** Recuerda el último tema creado: (ruta para Temas, nombre del archivo). */
    fun remember(ctx: Context, f: File, downloadsPath: String?) = prefs(ctx).edit()
        .putString("cache", f.absolutePath).putString("path", downloadsPath ?: f.absolutePath).putString("name", f.name).apply()

    fun lastFile(ctx: Context): Pair<String, String>? {
        val p = prefs(ctx); val path = p.getString("path", null) ?: return null; val name = p.getString("name", null) ?: return null
        val cache = p.getString("cache", null)
        if (cache == null || !File(cache).exists()) return null
        return path to name
    }

    /** Intenta abrirlo con la app Temas de Xiaomi; si no se puede, explica cómo importarlo. */
    fun tryApply(a: MainActivity, path: String?) {
        if (path != null) {
            val apply = Intent().setComponent(ComponentName("com.android.thememanager", "com.android.thememanager.ApplyThemeForScreenshot"))
                .putExtra("api_called_from", "com.android.thememanager").putExtra("theme_file_path", path)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val ok = try { if (apply.resolveActivity(a.packageManager) != null) { a.startActivity(apply); true } else false } catch (e: Exception) { false }
            if (ok) { a.toast("Abriendo Temas de Xiaomi…"); return }
        }
        a.toast("Temas no lo abrió: mira «Cómo importarlo»")
    }

    fun share(a: MainActivity) {
        val cache = prefs(a).getString("cache", null)?.let { File(it) }?.takeIf { it.exists() } ?: return
        val uri = FileProvider.getUriForFile(a, a.packageName + ".files", cache)
        val send = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { a.startActivity(Intent.createChooser(send, I18n.tr(a, "Compartir tema"))) } catch (e: Exception) { ErrorLog.quiet(e, "MtzExport:126") }
    }
}
