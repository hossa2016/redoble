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

    private fun session(title: String, state: Int, pos: Long = 0) = MediaSession(ctx, "prueba").apply {
        setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, "Anthrax").build())
        setPlaybackState(PlaybackState.Builder().setState(state, pos, 1f).build())
        isActive = true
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
}
