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
}
