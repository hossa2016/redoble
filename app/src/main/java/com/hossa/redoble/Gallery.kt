package com.hossa.redoble

import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * Galería de escenarios: diseños completos (tema, fondo animado, plantilla, color y
 * reproductor) que se aplican con un toque. Se puede deshacer.
 */
object Gallery {
    data class Look(val id: String, val name: String, val desc: String, val theme: Int, val scene: String,
               val preset: String, val accent: Int, val skin: String, val icons: Int = -1, val own: Boolean = false,
               /** Solo los temas propios: su aspecto guardado, la imagen de su fondo (si no es una escena) y su foto. */
               val code: String? = null, val pic: java.io.File? = null, val sign: Long = 0L)

    private val FULL = listOf(
        Look("liquido", "Cristal", "Vidrio líquido y luces de amanecer detrás.", Themes.LIQUIDO, "acanalado", "completo", 8, "normal"),
        Look("burbujas", "Burbujas", "Pompas de vidrio sobre negro, con todo en lila.", Themes.LIQUIDO, "r_burbujas", "completo", 11, "normal", own = true),
        Look("fogata", "Fogata", "Tonos ámbar y fuego para la noche.", 2, "r_fogata", "completo", 3, "casete"),
        Look("oceano", "Océano", "Azul profundo con una ballena que flota despacio.", 1, "r_ballena", "minimal", 8, "normal"),
        Look("velocidad", "Velocidad", "Neón azul, lluvia y un auto listo para salir.", 5, "r_cian", "completo", 8, "normal"),
        Look("fortaleza", "Fortaleza", "Un castillo en la nieve con todo en ámbar.", 2, "r_fortaleza", "completo", 4, "normal"),
        Look("tormenta", "Tormenta", "Un dragón entre rayos y cristal azul.", 1, "r_dragonrayo", "completo", 8, "normal"),
        Look("sombra", "Sombra", "Negro profundo y unos ojos rojos entre el humo.", 0, "r_sombra", "completo", 0, "normal"),
        Look("neon", "Neón", "Una ciudad del futuro en azul y morado.", 5, "r_neonciudad", "completo", 11, "normal", own = true),
        Look("catedral", "Catedral", "Velas, vitrales rotos y rojo oscuro.", 0, "r_catedral", "completo", 3, "normal"),
        Look("selva", "Selva", "Esmeralda y una pantera que te mira en la noche.", 3, "r_pantera", "completo", 5, "normal"),
        Look("japon", "Noche japonesa", "Faroles cálidos y pétalos de cerezo.", 2, "r_casa", "completo", 4, "normal"),
        Look("tren", "Tren nocturno", "Lujo dorado y una locomotora bajo las estrellas.", 6, "r_tren", "minimal", 4, "vinilo"),
        Look("vinilo", "Vinilo", "Un disco girando y tu música en grande.", 0, "r_vinilo", "musica", 0, "vinilo"),
        Look("cafe", "Café y lluvia", "Ventana con café humeante, apps a la mano.", 1, "r_lluviacafe", "completo", 8, "casete"),
        Look("lila", "Lila", "Seda lila y rosa, con todo en ese tono.", Themes.LIQUIDO, "seda_lila", "completo", 11, "normal", own = true),
        Look("garaje", "Garaje", "Rock crudo: batería entre humo, letra marcada y vinilo.", 0, "r_bateria", "completo", 0, "vinilo"),
        Look("neon_pixel", "Píxel neón", "Neón con lluvia e íconos que brillan: para el reloj Píxel.", 5, "r_ciudad", "completo", 7, "normal", icons = 4),
    )

    /** En la versión de la tienda, «Velocidad» lleva el deportivo blanco. */
    private val STORE = FULL.map { if (it.id == "velocidad") it.copy(desc = "Luces azules y un deportivo blanco al anochecer.", scene = "r_blanco") else it }
    val ALL: List<Look> get() = if (Edition.ownCars) FULL else STORE

    /** Temas que ya no están (enlaces guardados de la galería web) y el que más se les parece. */
    private val OLD = mapOf("lluvia" to "neon_pixel", "estadio" to "garaje", "glaciar" to "oceano", "bosque" to "selva", "gala" to "tren", "aqua" to "liquido")
    fun find(id: String?): Look? = ALL.firstOrNull { it.id == (OLD[id] ?: id) }

    /** Los tuyos primero y después los de Glassbloom. */
    fun looks(ctx: android.content.Context): List<Look> = MyThemes.all(ctx) + ALL

    /** Escenarios donde la escena y los colores siguen a la música. */
    val MUSICAL = setOf("garaje", "vinilo", "neon_pixel")

    /** El tema que está puesto (mismo estilo y misma escena), o null si se cambió algo de eso. */
    fun current(ctx: android.content.Context): Look? = MyThemes.current(ctx) ?: if (Prefs.wallStyle(ctx) != "anim") null
        else ALL.firstOrNull { it.theme == Prefs.theme(ctx) && it.scene == Prefs.liveScene(ctx) }

    /** Aplica un escenario y devuelve cómo deshacerlo (todo lo que toca, aunque estuviera de fábrica). */
    fun apply(ctx: android.content.Context, l: Look): () -> Unit {
        val before = Backup.themeJson(ctx)
        val photo = java.io.File(ctx.filesDir, "fondo.jpg"); val old = java.io.File(ctx.cacheDir, "fondo_antes.jpg")
        val mine = l.code?.let { MyThemes.photo(ctx, l.id).takeIf { f -> f.exists() } }
        if (mine != null) { old.delete(); if (photo.exists()) photo.copyTo(old, overwrite = true); mine.copyTo(photo, overwrite = true) }
        val undo: () -> Unit = {
            Backup.applyTheme(ctx, before); Graphics.clearIcons()
            if (mine != null && old.exists()) old.copyTo(photo, overwrite = true)
        }
        // Un tema propio trae todo su aspecto guardado
        if (l.code != null) { Backup.applyTheme(ctx, l.code); Prefs.pauseRules(ctx); Graphics.clearIcons(); return undo }
        Prefs.applyPreset(ctx, l.preset)
        Prefs.setTheme(ctx, l.theme.coerceIn(0, Themes.ALL.size - 1))
        Prefs.setOwnAccent(ctx, Themes.ALL[l.theme.coerceIn(0, Themes.ALL.size - 1)].id, l.own)
        Prefs.setWallStyle(ctx, "anim"); Prefs.setLiveScene(ctx, l.scene)
        Prefs.setAccentIndex(ctx, l.accent.coerceIn(0, Prefs.ACCENTS.size - 1)); Prefs.setBgAccent(ctx, 0)
        Prefs.setPlayerSkin(ctx, l.skin)
        if (l.icons >= 0) { Prefs.setIconMode(ctx, l.icons); Graphics.clearIcons() }
        // Los escenarios musicales encienden lo que hace distinta a Glassbloom: el fondo sigue la canción
        if (l.id in MUSICAL) Prefs.setLiveStage(ctx, true)
        if (l.id == "vinilo") Prefs.setCoverAll(ctx, true)
        return undo
    }

    /** Código QR (blanco y negro) de un texto, para compartir el diseño como imagen. */
    fun qr(text: String, size: Int): Bitmap? = try {
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
            mapOf(com.google.zxing.EncodeHintType.MARGIN to 1, com.google.zxing.EncodeHintType.ERROR_CORRECTION to
                com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L))
        val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) Color.BLACK else Color.WHITE }
        Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
    } catch (e: Throwable) { null }
}

/** Temas en Inicio: tarjetas con la escena; al tocar una, se abre en la pantalla Temas. */
internal fun MainActivity.galleryPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Temas", "Tema, fondo y diseño en un toque"))
    val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    Gallery.looks(this).forEach { l ->
        strip.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true; isFocusable = true
            contentDescription = I18n.tr(this@galleryPlate, l.name) + ". " + I18n.tr(this@galleryPlate, l.desc)
            addView(FrameLayout(this@galleryPlate).apply {
                clipToOutline = true
                background = ui.rect(Ui.WELL, 14f, Ui.veil(0x22), 1f)
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, ui.dp(14).toFloat()) }
                }
                addView(ImageView(this@galleryPlate).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    scaleType = ImageView.ScaleType.CENTER_CROP; lookThumb(this, l) }, FrameLayout.LayoutParams(-1, -1))
                addView(View(this@galleryPlate).apply {
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = ui.dp(2).toFloat(); setColor(Prefs.ACCENTS[l.accent.coerceIn(0, Prefs.ACCENTS.size - 1)]) }
                }, FrameLayout.LayoutParams(ui.dp(28), ui.dp(4), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = ui.dp(10) })
                // Cómo queda el widget de hora sobre la escena (UX: ver antes de aplicar)
                addView(miniCard(Themes.ALL[l.theme.coerceIn(0, Themes.ALL.size - 1)]).apply { scaleX = 0.62f; scaleY = 0.62f },
                    FrameLayout.LayoutParams(ui.dp(120), ui.dp(54), Gravity.CENTER).apply { bottomMargin = ui.dp(12) })
            }, LinearLayout.LayoutParams(ui.dp(96), ui.dp(150)))
            addView(ui.text(l.name, ui.cond, 15f, Ui.HEAD).apply { gravity = Gravity.CENTER; ui.fitText(this, 15, 12) },
                LinearLayout.LayoutParams(ui.dp(96), -2).apply { topMargin = ui.dp(6) })
            setOnClickListener { openLook(l) }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = ui.dp(10) })
    }
    card.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) },
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
    return card
}

/** Abre un tema en la pantalla Temas (desde Inicio o desde un enlace prisma://galeria/<id>). */
internal fun MainActivity.openLook(l: Gallery.Look) { themeSel = l.id; styleTab = "estilo"; goTabKeep(2) }

/** Aplica el tema, ofrece poner el fondo animado si falta y deja «Deshacer» a mano. */
internal fun MainActivity.applyLook(l: Gallery.Look) {
    val undo = Gallery.apply(this, l)
    val ownPhoto = l.code != null && Prefs.wallStyle(this) == "photo"
    if (ownPhoto) reloadPhoto()
    WidgetUpdates.updateAll(this)
    build()
    // Un tema propio con fondo fijo: ese fondo se pone aparte (Android pide elegir dónde)
    if (Prefs.wallStyle(this) != "anim") {
        if (Prefs.wallStyle(this) != "depth") ui.sheet("Tema aplicado", "¿Poner también su fondo de pantalla?",
            actions = listOf("Poner su fondo" to { applyStillSheet({ w, h -> stillWallpaper(w, h) }) { build() } }), dismissLabel = "Ahora no")
    } else if (!ourWallpaper()) ui.sheet("Tema aplicado", "Para ver el fondo animado, ponlo como fondo de pantalla.",
        actions = listOf("Poner fondo animado" to { launchLiveWallpaper() }), dismissLabel = "Ahora no")
    undoBar(I18n.tr(this, "«{}» aplicado").replace("{}", I18n.tr(this, l.name))) {
        undo(); if (ownPhoto) reloadPhoto(); Graphics.clearIcons(); WidgetUpdates.updateAll(this); build()
    }
}

/** La foto del fondo cambió en el disco (al poner o quitar un tema con foto): se vuelve a leer. */
internal fun MainActivity.reloadPhoto() {
    photo = try { android.graphics.BitmapFactory.decodeFile(photoFile.path) } catch (e: Throwable) { ErrorLog.quiet(e, "reloadPhoto"); null }
    photoSmall = null
}

/** Miniatura de un tema: su escena o, en los propios con otro fondo, su imagen guardada. */
internal fun MainActivity.lookThumb(v: ImageView, l: Gallery.Look) {
    val key = "tema_" + l.id
    if (l.pic == null) { VideoScenes.setThumb(v, l.scene); return }
    val b = stageFrames.get(key) ?: try { android.graphics.BitmapFactory.decodeFile(l.pic.path)?.also { stageFrames.put(key, it) } } catch (e: Throwable) { null }
    v.setImageBitmap(b)
}

/** Lee un código PRISMA: de una foto o captura con QR (sin cámara ni permisos). */
fun Gallery.readQr(ctx: android.content.Context, uri: android.net.Uri): String? = try {
    // Primero solo el tamaño: una foto de 200 MP decodificada entera agota la memoria
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    val src = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
    src?.let { b0 ->
        val k = (1600f / maxOf(b0.width, b0.height)).coerceAtMost(1f)
        val b = if (k < 1f) Bitmap.createScaledBitmap(b0, (b0.width * k).toInt(), (b0.height * k).toInt(), true) else b0
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        val bin = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(
            com.google.zxing.RGBLuminanceSource(b.width, b.height, px)))
        com.google.zxing.qrcode.QRCodeReader().decode(bin, mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)).text
    }
} catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
