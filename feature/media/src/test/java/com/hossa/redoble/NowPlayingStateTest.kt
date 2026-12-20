package com.hossa.redoble

import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** La foto de lo que suena cambia solo cuando cambia algo visible. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NowPlayingStateTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** Una sesión de música simulada (Robolectric: el controlador se llena con su sombra). */
    private fun session(title: String, state: Int, pos: Long = 0) = object {
        val controller = android.media.session.MediaController(ctx, MediaSession(ctx, "prueba").sessionToken).also { c ->
            val sh = org.robolectric.Shadows.shadowOf(c)
            sh.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Anthrax").build())
            sh.setPlaybackState(PlaybackState.Builder().setState(state, pos, 1f).build())
        }
    }

    @Test fun snapshotReadsTheSession() {
        val s = NowPlaying.snapshotOf(session("Indians", PlaybackState.STATE_PLAYING).controller)
        assertEquals("Indians", s.title); assertEquals("Anthrax", s.artist); assertTrue(s.playing)
        assertTrue(NowPlaying.snapshotOf(null).empty)
    }

    @Test fun onlyVisibleChangesCount() {
        val a = NowPlaying.snapshotOf(session("Indians", PlaybackState.STATE_PLAYING, 1_000).controller)
        val same = NowPlaying.snapshotOf(session("Indians", PlaybackState.STATE_PLAYING, 3_000).controller)
        assertEquals("1 s y 3 s caen en el mismo tramo: no se redibuja", a, same)
        assertNotEquals("Pausa", a, NowPlaying.snapshotOf(session("Indians", PlaybackState.STATE_PAUSED, 1_000).controller))
        assertNotEquals("Otra canción", a, NowPlaying.snapshotOf(session("Madhouse", PlaybackState.STATE_PLAYING, 1_000).controller))
        assertNotEquals("Salto en la canción", a, NowPlaying.snapshotOf(session("Indians", PlaybackState.STATE_PLAYING, 60_000).controller))
        assertNotEquals("Llegó la carátula", a, NowPlaying.snapshotOf(session("Indians", PlaybackState.STATE_PLAYING, 1_000).controller, artVersion = a.artVersion + 1))
    }

    @Test fun refreshWithoutPermissionStaysEmpty() {
        NowPlaying.refresh(ctx)
        assertTrue(NowPlaying.state.value.empty)
    }

    @Test fun currentReadsWithoutPermissionAsNothingPlaying() {
        assertEquals(null, NowPlaying.currentTrack(ctx))
        assertTrue(!NowPlaying.currentPlaying(ctx))
        assertEquals(null, NowPlaying.currentArt(ctx))
        assertEquals(-1f, NowPlaying.currentProgress(ctx))
    }
}
