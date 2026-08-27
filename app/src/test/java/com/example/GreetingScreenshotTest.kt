package com.example

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.data.model.Track
import com.example.player.BesuraPlaybackState
import com.example.player.PlayerState
import com.example.ui.components.MiniPlayer
import com.example.ui.components.TrackItemView
import com.example.ui.theme.BesuraDeepBlack
import com.example.ui.theme.BesuraTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [36])
class GreetingScreenshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun track_item_and_mini_player_screenshot() {
        val sampleTrack = Track(
            id = "test_track",
            title = "Blinding Lights",
            artist = "The Weeknd",
            album = "After Hours",
            durationMs = 200000L,
            isFavorite = true,
            isDownloaded = true,
            genre = "Synthwave / Pop"
        )

        val playbackState = BesuraPlaybackState(
            currentTrack = sampleTrack,
            isPlaying = true,
            playerState = PlayerState.READY,
            currentPositionMs = 45000L,
            durationMs = 200000L
        )

        composeTestRule.setContent {
            BesuraTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BesuraDeepBlack)
                        .padding(16.dp)
                ) {
                    TrackItemView(
                        track = sampleTrack,
                        isPlaying = true,
                        isCurrentTrack = true,
                        downloadProgress = null,
                        onTrackClick = {},
                        onFavoriteToggle = {},
                        onDownloadClick = {},
                        onAddToPlaylistClick = {}
                    )

                    MiniPlayer(
                        playbackState = playbackState,
                        onExpand = {},
                        onPlayPauseToggle = {},
                        onSkipNext = {},
                        onFavoriteToggle = {}
                    )
                }
            }
        }

        composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/besura_preview.png")
    }
}
