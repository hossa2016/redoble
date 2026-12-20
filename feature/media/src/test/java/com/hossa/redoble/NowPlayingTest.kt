package com.hossa.redoble

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NowPlayingTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun cleansYouTubeTitles() {
        assertEquals("I'm Alive", NowPlaying.clean("I&#39;m Alive "))
        assertEquals("Indians", NowPlaying.clean("  Indians"))
    }

    @Test fun coverColorIsTheMostColorfulTone() {
        val red = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 30, 30)) }
        val c = NowPlaying.coverAccent(red, lightBg = false)!!
        assertTrue("Rojo", Color.red(c) > Color.green(c) + 60 && Color.red(c) > Color.blue(c) + 60)
        val gray = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(120, 120, 120)) }
        assertNull("Una carátula gris no impone color", NowPlaying.coverAccent(gray, lightBg = false))
    }

    @Test fun noPermissionMeansNothingPlaying() {
        // Sin acceso a notificaciones no se puede leer ninguna sesión
        assertNull(NowPlaying.controller(ctx))
        assertEquals(-1f, NowPlaying.progressOf(null))
        assertTrue(!NowPlaying.playingNow(ctx))
    }
}
