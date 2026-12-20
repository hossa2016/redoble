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
    class Look(val id: String, val name: String, val desc: String, val theme: Int, val scene: String,
               val preset: String, val accent: Int, val skin: String, val icons: Int = -1)

    val ALL = listOf(
        Look("garaje", "Garaje", "Rock crudo: batería entre humo, letra marcada y vinilo.", 0, "bateria", "completo", 0, "vinilo"),
        Look("lluvia", "Noche de lluvia", "Neón y lluvia en la ventana, reproductor grande.", 5, "neon", "musica", 7, "normal"),
        Look("fogata", "Fogata", "Tonos ámbar y fuego para la noche.", 2, "fogata", "completo", 3, "casete"),
        Look("estadio", "Estadio", "Reflectores sobre el público y carátula en todo.", 0, "escenario", "musica", 1, "normal"),
        Look("glaciar", "Glaciar", "Frío y limpio: aurora y vidrio azul.", 1, "aurora", "minimal", 8, "normal"),
        Look("bosque", "Bosque", "Esmeralda con hojas y gotas.", 3, "hojas", "completo", 5, "normal"),
        Look("gala", "Gala", "Lujo dorado con polvo de oro.", 6, "oro", "minimal", 3, "vinilo"),
        Look("cafe", "Café y lluvia", "Ventana con café humeante, apps a la mano.", 1, "cafe", "completo", 8, "casete"),
        Look("aqua", "Aqua", "Ámbar y vidrio, íconos de vidrio: para el Titular.", 2, "estallido", "minimal", 3, "normal", 3),
        Look("liquido", "Líquido", "Vidrio líquido sobre ondas azules e índigo.", Themes.LIQUIDO, "cristal", "completo", 8, "normal"),
        Look("neon_pixel", "Píxel neón", "Neón con lluvia e íconos que brillan: para el reloj Píxel.", 5, "neon", "completo", 7, "normal", 4),
    )

    /** Escenarios donde la escena y los colores siguen a la música. */
    val MUSICAL = setOf("garaje", "estadio", "lluvia", "neon_pixel")

    /** Aplica un escenario y devuelve cómo deshacerlo (todo lo que toca, aunque estuviera de fábrica). */
    fun apply(ctx: android.content.Context, l: Look): () -> Unit {
        val code = Backup.shareCode(ctx)
        val ws = Prefs.wallStyle(ctx); val sc = Prefs.liveScene(ctx); val ac = Prefs.accentIndex(ctx)
        val bg = Prefs.bgAccent(ctx); val sk = Prefs.playerSkin(ctx); val im = Prefs.iconMode(ctx)
        val stage = Prefs.liveStage(ctx); val cover = Prefs.coverAll(ctx)
        val undo = {
            Prefs.setLiveStage(ctx, stage); Prefs.setCoverAll(ctx, cover)
            Prefs.setIconMode(ctx, im); Graphics.clearIcons()
            try { Backup.applyCode(ctx, code) } catch (e: Exception) { ErrorLog.quiet(e, "Gallery:46") }
            Prefs.setWallStyle(ctx, ws); Prefs.setLiveScene(ctx, sc); Prefs.setAccentIndex(ctx, ac)
            Prefs.setBgAccent(ctx, bg); Prefs.setPlayerSkin(ctx, sk)
        }
        Prefs.applyPreset(ctx, l.preset)
        Prefs.setTheme(ctx, l.theme.coerceIn(0, Themes.ALL.size - 1))
        Prefs.setOwnAccent(ctx, Themes.ALL[l.theme.coerceIn(0, Themes.ALL.size - 1)].id, false)
        Prefs.setWallStyle(ctx, "anim"); Prefs.setLiveScene(ctx, l.scene)
        Prefs.setAccentIndex(ctx, l.accent.coerceIn(0, Prefs.ACCENTS.size - 1)); Prefs.setBgAccent(ctx, 0)
        Prefs.setPlayerSkin(ctx, l.skin)
        if (l.icons >= 0) { Prefs.setIconMode(ctx, l.icons); Graphics.clearIcons() }
        // Los escenarios musicales encienden lo que hace distinta a Prisma: el fondo sigue la canción
        if (l.id in MUSICAL) Prefs.setLiveStage(ctx, true)
        if (l.id == "estadio") Prefs.setCoverAll(ctx, true)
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

/** Escenarios listos: tarjetas con la escena; al tocar, se ven los detalles y se aplica. */
internal fun MainActivity.galleryPlate(): View {
    val card = ui.plateCard()
    card.addView(ui.sectionTitle("Escenarios listos", "Tema, fondo y diseño en un toque"))
    val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    Gallery.ALL.forEach { l ->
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
                VideoScenes.thumb(l.scene)?.let { addView(ImageView(this@galleryPlate).apply { importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO;
                    setImageResource(it); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, -1)) }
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

/** Abre la hoja de un escenario (desde la galería o desde un enlace prisma://galeria/<id>). */
internal fun MainActivity.openLook(l: Gallery.Look) {
    // Vista de cómo queda antes de aplicar (PE-7): la escena con el acento y el estilo
    val th = Themes.ALL.firstOrNull { it.id == l.theme } ?: Themes.saved(this)
    val look = FrameLayout(this).apply {
        clipToOutline = true; background = ui.rect(Ui.WELL, 16f)
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, ui.dp(16).toFloat()) }
        }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        VideoScenes.thumb(l.scene)?.let { addView(ImageView(this@openLook).apply { setImageResource(it); scaleType = ImageView.ScaleType.CENTER_CROP }, FrameLayout.LayoutParams(-1, -1)) }
        addView(LinearLayout(this@openLook).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            addView(ui.text(Kit.hm(this@openLook), ui.condLight, 54f, th.head).apply {
                setShadowLayer(ui.dp(6).toFloat(), 0f, 0f, android.graphics.Color.argb(160, 0, 0, 0)) })
            addView(View(this@openLook).apply { background = ui.rect(Themes.ALL[l.theme.coerceIn(0, Themes.ALL.size - 1)].let { t -> if (t.usesUserAccent) Prefs.ACCENTS[l.accent.coerceIn(0, Prefs.ACCENTS.size - 1)] else t.accentFixed() }, 2f) },
                LinearLayout.LayoutParams(ui.dp(40), ui.dp(5)))
            addView(ui.text(I18n.tr(this@openLook, th.name) + if (l.icons >= 0) " · " + I18n.tr(this@openLook, IconStyles.name(l.icons)) else "", ui.condSemi, 15f, th.head).apply {
                setPadding(0, ui.dp(8), 0, 0); setShadowLayer(ui.dp(4).toFloat(), 0f, 0f, android.graphics.Color.argb(160, 0, 0, 0)) })
        }, FrameLayout.LayoutParams(-1, -1))
        addView(miniCard(th), FrameLayout.LayoutParams(ui.dp(132), ui.dp(48), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, ui.dp(12), ui.dp(12)) })
        layoutParams = LinearLayout.LayoutParams(-1, ui.dp(220))
    }
    ui.sheet(l.name, l.desc, content = look, actions = listOf("Aplicar" to {
        val undo = Gallery.apply(this@openLook, l)
        WidgetUpdates.updateAll(this@openLook)
        build()
        val ours = try { android.app.WallpaperManager.getInstance(this@openLook).wallpaperInfo?.packageName == packageName } catch (e: Exception) { true }
        if (!ours) ui.sheet("Escenario aplicado", I18n.tr(this@openLook, "Para ver el fondo animado, ponlo como fondo de pantalla."),
            actions = listOf("Poner fondo animado" to { launchLiveWallpaper() }), dismissLabel = "Ahora no")
        undoBar(I18n.tr(this@openLook, "«{}» aplicado").replace("{}", I18n.tr(this@openLook, l.name))) {
            undo(); Graphics.clearIcons(); WidgetUpdates.updateAll(this@openLook); build()
        }
    }))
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
