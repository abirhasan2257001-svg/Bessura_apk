package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.Track
import com.example.data.source.YouTubeAudioExtractor
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume

class BesuraPlayerController(
    private val context: Context,
    private val audioExtractor: YouTubeAudioExtractor = YouTubeAudioExtractor()
) {
    companion object {
        private const val TAG = "BesuraPlayerController"
    }

    private val scope = CoroutineScope(Dispatchers.Main)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionUpdateJob: Job? = null
    private var resolveJob: Job? = null

    private val _playbackState = MutableStateFlow(BesuraPlaybackState())
    val playbackState: StateFlow<BesuraPlaybackState> = _playbackState.asStateFlow()

    private var onTrackPlayedListener: ((Track) -> Unit)? = null

    init {
        initializeController()
    }

    fun setOnTrackPlayedListener(listener: (Track) -> Unit) {
        onTrackPlayedListener = listener
    }

    private fun initializeController() {
        if (mediaController != null) return

        try {
            _playbackState.update { it.copy(isConnecting = true) }
            val sessionToken = SessionToken(
                context,
                ComponentName(context, BesuraPlaybackService::class.java)
            )

            controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
            controllerFuture?.addListener({
                try {
                    val controller = controllerFuture?.get()
                    if (controller != null) {
                        mediaController = controller
                        controller.addListener(PlayerListener())
                        _playbackState.update { it.copy(isConnecting = false) }
                        syncPlayerState()
                    }
                } catch (e: Throwable) {
                    _playbackState.update {
                        it.copy(
                            isConnecting = false,
                            errorMessage = "Unable to initialize audio player service: ${e.localizedMessage}"
                        )
                    }
                }
            }, MoreExecutors.directExecutor())
        } catch (e: Throwable) {
            _playbackState.update {
                it.copy(
                    isConnecting = false,
                    errorMessage = "Audio service initialization exception: ${e.localizedMessage}"
                )
            }
        }
    }

    private suspend fun ensureController(): MediaController? {
        if (mediaController != null) return mediaController

        return suspendCancellableCoroutine { continuation ->
            val sessionToken = SessionToken(
                context,
                ComponentName(context, BesuraPlaybackService::class.java)
            )
            val future = MediaController.Builder(context, sessionToken).buildAsync()
            future.addListener({
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(PlayerListener())
                    _playbackState.update { it.copy(isConnecting = false) }
                    syncPlayerState()
                    continuation.resume(controller)
                } catch (e: Exception) {
                    _playbackState.update {
                        it.copy(
                            isConnecting = false,
                            errorMessage = "Audio service error: ${e.localizedMessage}"
                        )
                    }
                    continuation.resume(null)
                }
            }, MoreExecutors.directExecutor())
        }
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track), startIndex: Int = -1) {
        resolveJob?.cancel()
        resolveJob = scope.launch {
            val finalQueue = if (queue.isNotEmpty()) queue.toMutableList() else mutableListOf(track)
            val finalIndex = if (startIndex >= 0 && startIndex < finalQueue.size) {
                startIndex
            } else {
                val found = finalQueue.indexOfFirst { it.id == track.id }
                if (found >= 0) found else 0
            }

            val targetTrack = finalQueue.getOrElse(finalIndex) { track }

            // Immediate UI feedback
            _playbackState.update {
                it.copy(
                    currentTrack = targetTrack,
                    queue = finalQueue,
                    currentIndex = finalIndex,
                    isConnecting = true,
                    isPlaying = false,
                    errorMessage = null
                )
            }

            val controller = ensureController()
            if (controller == null) {
                _playbackState.update {
                    it.copy(
                        isConnecting = false,
                        errorMessage = "Player service unavailable. Please retry."
                    )
                }
                return@launch
            }

            // Resolve direct audio stream URL if not available locally or already resolved
            val playableTrack = resolveTrackStream(targetTrack)
            finalQueue[finalIndex] = playableTrack

            if (playableTrack.streamUrl.isBlank() && (playableTrack.localFilePath.isNullOrBlank() || !File(playableTrack.localFilePath).exists())) {
                _playbackState.update {
                    it.copy(
                        isConnecting = false,
                        isPlaying = false,
                        errorMessage = "Failed to extract audio stream for '${targetTrack.title}'. Please try another song."
                    )
                }
                return@launch
            }

            try {
                controller.setMediaItem(playableTrack.toMediaItem())
                controller.prepare()
                controller.play()

                _playbackState.update {
                    it.copy(
                        currentTrack = playableTrack,
                        queue = finalQueue,
                        currentIndex = finalIndex,
                        isPlaying = true,
                        isConnecting = false,
                        errorMessage = null
                    )
                }

                onTrackPlayedListener?.invoke(playableTrack)
                startPositionUpdates()

                // Pre-extract next track in queue in background
                prefetchNextTrack(finalQueue, finalIndex)
            } catch (e: Exception) {
                Log.e(TAG, "Error playing track: ${e.message}", e)
                _playbackState.update {
                    it.copy(
                        isConnecting = false,
                        isPlaying = false,
                        errorMessage = "Playback error: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    private fun isDirectPlayableUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val u = url.trim().lowercase()
        if (!u.startsWith("http://") && !u.startsWith("https://") && !u.startsWith("file://") && !u.startsWith("/")) return false
        if (u.contains("youtube.com/watch") || u.contains("youtu.be/") || u.contains("music.youtube.com") || u.contains("m.youtube.com")) return false
        if (u.contains("itunes.apple.com") || u.contains("spotify.com") || u.contains("soundcloud.com")) return false
        return true
    }

    private suspend fun resolveTrackStream(track: Track): Track {
        if (!track.localFilePath.isNullOrBlank() && File(track.localFilePath).exists()) {
            return track
        }
        if (isDirectPlayableUrl(track.streamUrl)) {
            return track
        }

        Log.d(TAG, "Resolving audio stream for track: ${track.title} (${track.id})")
        val extractResult = audioExtractor.extractAudioStream(track.id, track.title, track.artist)
        return if (extractResult.isSuccess) {
            val stream = extractResult.getOrThrow()
            Log.d(TAG, "Audio stream resolved from ${stream.source}: ${stream.format}, bitrate: ${stream.bitrate}")
            track.copy(
                streamUrl = stream.streamUrl,
                durationMs = if (track.durationMs <= 0 || stream.durationMs > 0) stream.durationMs else track.durationMs
            )
        } else {
            Log.w(TAG, "Failed to resolve stream for ${track.id}: ${extractResult.exceptionOrNull()?.message}")
            track
        }
    }

    private fun prefetchNextTrack(queue: List<Track>, currentIndex: Int) {
        if (currentIndex + 1 < queue.size) {
            val nextTrack = queue[currentIndex + 1]
            if (nextTrack.streamUrl.isBlank() && nextTrack.localFilePath.isNullOrBlank()) {
                scope.launch(Dispatchers.IO) {
                    try {
                        audioExtractor.extractAudioStream(nextTrack.id, nextTrack.title, nextTrack.artist)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun play() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0, 0L)
            }
            controller.play()
            startPositionUpdates()
        }
    }

    fun pause() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            controller.pause()
            stopPositionUpdates()
            _playbackState.update { it.copy(isPlaying = false) }
        }
    }

    fun togglePlayPause() {
        val isPlaying = _playbackState.value.isPlaying
        if (isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun seekTo(positionMs: Long) {
        scope.launch {
            val controller = ensureController() ?: return@launch
            val safePos = positionMs.coerceIn(0L, controller.duration.coerceAtLeast(0L))
            controller.seekTo(safePos)
            _playbackState.update { it.copy(currentPositionMs = safePos) }
        }
    }

    fun skipToNext() {
        scope.launch {
            val state = _playbackState.value
            val nextIndex = state.currentIndex + 1
            if (state.queue.isNotEmpty() && nextIndex in state.queue.indices) {
                val nextTrack = state.queue[nextIndex]
                playTrack(nextTrack, state.queue, nextIndex)
            } else {
                val controller = ensureController() ?: return@launch
                if (controller.hasNextMediaItem()) {
                    controller.seekToNextMediaItem()
                    controller.play()
                }
            }
        }
    }

    fun skipToPrevious() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            if (controller.currentPosition > 3000L) {
                controller.seekTo(0L)
                return@launch
            }
            val state = _playbackState.value
            val prevIndex = state.currentIndex - 1
            if (state.queue.isNotEmpty() && prevIndex in state.queue.indices) {
                val prevTrack = state.queue[prevIndex]
                playTrack(prevTrack, state.queue, prevIndex)
            } else {
                controller.seekTo(0L)
            }
        }
    }

    fun toggleShuffle() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            val newShuffle = !controller.shuffleModeEnabled
            controller.shuffleModeEnabled = newShuffle
            _playbackState.update { it.copy(isShuffleEnabled = newShuffle) }
        }
    }

    fun toggleRepeat() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            val nextMode = when (controller.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            controller.repeatMode = nextMode
            _playbackState.update { it.copy(repeatMode = nextMode) }
        }
    }

    fun playQueueIndex(index: Int) {
        val state = _playbackState.value
        if (index in state.queue.indices) {
            val track = state.queue[index]
            playTrack(track, state.queue, index)
        }
    }

    fun removeFromQueue(index: Int) {
        scope.launch {
            val controller = ensureController() ?: return@launch
            val state = _playbackState.value
            if (index in state.queue.indices) {
                controller.removeMediaItem(index)
                val newQueue = state.queue.toMutableList().apply { removeAt(index) }
                val newCurrentIndex = controller.currentMediaItemIndex
                val currentTrack = newQueue.getOrNull(newCurrentIndex)
                _playbackState.update {
                    it.copy(
                        queue = newQueue,
                        currentIndex = newCurrentIndex,
                        currentTrack = currentTrack
                    )
                }
            }
        }
    }

    fun clearError() {
        _playbackState.update { it.copy(errorMessage = null) }
    }

    private fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val currentPos = controller.currentPosition.coerceAtLeast(0L)
                    val duration = controller.duration.coerceAtLeast(0L)
                    val buffered = controller.bufferedPosition.coerceAtLeast(0L)
                    _playbackState.update {
                        it.copy(
                            currentPositionMs = currentPos,
                            durationMs = if (duration > 0) duration else it.durationMs,
                            bufferedPositionMs = buffered
                        )
                    }
                }
                delay(250)
            }
        }
    }

    private fun stopPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = null
    }

    private fun syncPlayerState() {
        val controller = mediaController ?: return
        val currentMediaItem = controller.currentMediaItem
        val currentTrack = currentMediaItem?.let { itemToTrack(it) }
        val duration = controller.duration.coerceAtLeast(0L)
        val currentPos = controller.currentPosition.coerceAtLeast(0L)

        _playbackState.update {
            it.copy(
                isPlaying = controller.isPlaying,
                playerState = mapPlayerState(controller.playbackState),
                currentTrack = currentTrack ?: it.currentTrack,
                currentPositionMs = currentPos,
                durationMs = if (duration > 0) duration else it.durationMs,
                bufferedPositionMs = controller.bufferedPosition.coerceAtLeast(0L),
                currentIndex = controller.currentMediaItemIndex,
                isShuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = controller.repeatMode
            )
        }

        if (controller.isPlaying) {
            startPositionUpdates()
        }
    }

    private inner class PlayerListener : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playbackState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startPositionUpdates()
            } else {
                stopPositionUpdates()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val mapped = mapPlayerState(playbackState)
            _playbackState.update {
                it.copy(
                    playerState = mapped,
                    isPlaying = mediaController?.isPlaying ?: false
                )
            }
            if (playbackState == Player.STATE_READY) {
                val dur = mediaController?.duration ?: 0L
                if (dur > 0) {
                    _playbackState.update { it.copy(durationMs = dur) }
                }
            } else if (playbackState == Player.STATE_ENDED) {
                val state = _playbackState.value
                if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                    seekTo(0L)
                    play()
                } else {
                    skipToNext()
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val track = mediaItem?.let { itemToTrack(it) }
            val currentIndex = mediaController?.currentMediaItemIndex ?: -1
            _playbackState.update {
                it.copy(
                    currentTrack = track ?: (it.queue.getOrNull(currentIndex) ?: it.currentTrack),
                    currentIndex = currentIndex,
                    currentPositionMs = 0L
                )
            }
            track?.let { onTrackPlayedListener?.invoke(it) }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Player exception: ${error.errorCodeName} - ${error.message}")
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    playerState = PlayerState.IDLE,
                    errorMessage = "Playback error: ${error.localizedMessage ?: "Source unavailable"}"
                )
            }
            stopPositionUpdates()

            // Auto-recovery attempt: re-extract stream URL if current track exists
            val current = _playbackState.value.currentTrack
            if (current != null && current.localFilePath.isNullOrBlank()) {
                scope.launch {
                    Log.d(TAG, "Attempting auto-recovery for ${current.title} (${current.id})")
                    val freshTrack = resolveTrackStream(current.copy(streamUrl = ""))
                    if (freshTrack.streamUrl.isNotBlank() && freshTrack.streamUrl != current.streamUrl) {
                        playTrack(freshTrack, _playbackState.value.queue, _playbackState.value.currentIndex)
                    }
                }
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playbackState.update { it.copy(repeatMode = repeatMode) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playbackState.update { it.copy(isShuffleEnabled = shuffleModeEnabled) }
        }
    }

    private fun mapPlayerState(state: Int): PlayerState {
        return when (state) {
            Player.STATE_BUFFERING -> PlayerState.BUFFERING
            Player.STATE_READY -> PlayerState.READY
            Player.STATE_ENDED -> PlayerState.ENDED
            else -> PlayerState.IDLE
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val uri: Uri = if (!localFilePath.isNullOrBlank() && File(localFilePath).exists()) {
            Uri.fromFile(File(localFilePath))
        } else if (streamUrl.isNotBlank()) {
            Uri.parse(streamUrl)
        } else {
            Uri.EMPTY
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(if (artworkUrl.isNotBlank()) Uri.parse(artworkUrl) else null)
            .setGenre(genre)
            .setExtras(Bundle().apply {
                putString("track_id", id)
                putString("title", title)
                putString("artist", artist)
                putString("album", album)
                putString("artworkUrl", artworkUrl)
                putString("streamUrl", streamUrl)
                putString("localFilePath", localFilePath)
                putBoolean("isDownloaded", isDownloaded)
                putBoolean("isFavorite", isFavorite)
                putLong("durationMs", durationMs)
                putString("sourceProvider", sourceProvider)
            })
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setMediaUri(uri)
                    .build()
            )
            .setMediaMetadata(metadata)
            .build()
    }

    private fun itemToTrack(item: MediaItem): Track {
        val meta = item.mediaMetadata
        val extras = meta.extras
        return Track(
            id = item.mediaId,
            title = meta.title?.toString() ?: extras?.getString("title") ?: "Unknown Track",
            artist = meta.artist?.toString() ?: extras?.getString("artist") ?: "Unknown Artist",
            album = meta.albumTitle?.toString() ?: extras?.getString("album") ?: "YouTube Music",
            durationMs = extras?.getLong("durationMs") ?: 0L,
            artworkUrl = meta.artworkUri?.toString() ?: extras?.getString("artworkUrl") ?: "",
            streamUrl = extras?.getString("streamUrl") ?: item.requestMetadata.mediaUri?.toString() ?: "",
            localFilePath = extras?.getString("localFilePath"),
            isDownloaded = extras?.getBoolean("isDownloaded") ?: false,
            isFavorite = extras?.getBoolean("isFavorite") ?: false,
            genre = meta.genre?.toString() ?: "YouTube",
            sourceProvider = extras?.getString("sourceProvider") ?: "YouTube"
        )
    }

    fun release() {
        stopPositionUpdates()
        mediaController?.release()
        mediaController = null
        if (controllerFuture != null) {
            MediaController.releaseFuture(controllerFuture!!)
            controllerFuture = null
        }
    }
}

