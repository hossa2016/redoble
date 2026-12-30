package com.hossa.redoble

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** «Suavizar el fondo» y el porcentaje de batería que comparten todos los widgets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SoftenTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun offByDefaultAndTellsTheWallpaper() {
        assertEquals(Soften.OFF, Soften.level(ctx))
        var told = 0; val l = { told++; Unit }
        Soften.listen(l)
        Soften.setLevel(ctx, Soften.HIGH); assertEquals(Soften.HIGH, Soften.level(ctx)); assertEquals(1, told)
        Soften.unlisten(l); Soften.setLevel(ctx, 99); assertEquals(Soften.HIGH, Soften.level(ctx)); assertEquals(1, told)
        Soften.setLevel(ctx, Soften.OFF)
    }

    @Test fun batteryIsTheOneInTheStatusBar() {
        @Suppress("DEPRECATION")
        ctx.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 91).putExtra(BatteryManager.EXTRA_SCALE, 100))
        assertEquals(91, BatteryMonitor.level(ctx))
    }

    /** El pronóstico de Ámbar sobre una llama blanca: alrededor de las letras claras queda sombra que las separa del fondo. */
    @Test @Config(qualifiers = "xxhdpi") @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun forecastReadsOverFlames() {
        val th = Themes.ALL[2]; val d = ctx.resources.displayMetrics.density
        val ink = androidx.core.graphics.ColorUtils.blendARGB(th.dim, th.head, 0.9f)
        val max = (260 * d).toInt()
        val img = TextArt.weather(ctx, 3, 22, "Nublado", "Mañana 18°–29° · llovizna · Alarma 6:30", TextArt.spec("cristal"), true, th.head, ink, th.accent(ctx), max)
        val flame = android.graphics.Color.rgb(214, 204, 194)
        val b = android.graphics.Bitmap.createBitmap(img.width, img.height, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(b).apply { drawColor(flame); drawBitmap(img, 0f, 0f, null) }
        java.io.File("build/outputs/widget-shots").apply { mkdirs() }.let { java.io.File(it, "pronostico-ambar.png") }.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        org.junit.Assert.assertTrue("Se sale: ${img.width} de $max", img.width <= max + 2)
        var dark = 0
        for (y in b.height / 2 until b.height) for (x in b.width / 2 until b.width) if (android.graphics.Color.red(b.getPixel(x, y)) < 140) dark++   // con la sombra difusa sola daba 0
        org.junit.Assert.assertTrue("Sin sombra tras la letra pequeña: $dark", dark > b.width * b.height / 100)
    }
}
