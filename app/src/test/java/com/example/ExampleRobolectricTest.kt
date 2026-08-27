package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BesuraDatabase
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.data.model.Track
import com.example.player.BesuraPlaybackState
import com.example.player.PlayerState
import com.example.ui.screens.formatDuration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("BESURA", appName)
    }

    @Test
    fun `formatDuration formats milliseconds correctly`() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:30", formatDuration(30000L))
        assertEquals("3:45", formatDuration(225000L))
        assertEquals("60:00", formatDuration(3600000L))
    }

    @Test
    fun `playback state calculates progress and navigation correctly`() {
        val track1 = Track(id = "1", title = "Track 1", artist = "Artist 1")
        val track2 = Track(id = "2", title = "Track 2", artist = "Artist 2")
        val queue = listOf(track1, track2)

        val state = BesuraPlaybackState(
            currentTrack = track1,
            isPlaying = true,
            playerState = PlayerState.READY,
            currentPositionMs = 30000L,
            durationMs = 60000L,
            queue = queue,
            currentIndex = 0
        )

        assertEquals(0.5f, state.progress, 0.01f)
        assertTrue(state.hasNext)
        assertFalse(state.hasPrevious)
    }

    @Test
    fun `database inserts and queries tracks and playlists`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BesuraDatabase.getInstance(context)
        val trackDao = db.trackDao()
        val playlistDao = db.playlistDao()

        val trackEntity = TrackEntity(
            id = "test_1",
            title = "Test Song",
            artist = "Test Artist",
            album = "Test Album",
            durationMs = 180000L,
            artworkUrl = "https://example.com/art.jpg",
            streamUrl = "https://example.com/audio.mp3",
            isFavorite = true,
            isDownloaded = false,
            genre = "Pop"
        )
        trackDao.insertTrack(trackEntity)

        val retrievedTrack = trackDao.getTrackById("test_1")
        assertNotNull(retrievedTrack)
        assertEquals("Test Song", retrievedTrack?.title)
        assertTrue(retrievedTrack?.isFavorite == true)

        val playlistId = playlistDao.insertPlaylist(
            PlaylistEntity(name = "My Favorites", description = "Best tracks")
        )
        assertTrue(playlistId > 0)

        val allPlaylists: List<PlaylistEntity> = playlistDao.getAllPlaylists().first()
        assertTrue(allPlaylists.any { it.name == "My Favorites" })
    }
}
