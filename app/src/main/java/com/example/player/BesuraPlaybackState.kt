package com.example.player

import com.example.data.model.Track

enum class PlayerState {
    IDLE,
    BUFFERING,
    READY,
    ENDED
}

data class BesuraPlaybackState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val playerState: PlayerState = PlayerState.IDLE,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: Int = 0, // 0 = OFF, 1 = ONE, 2 = ALL
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isConnecting: Boolean = false,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val hasNext: Boolean
        get() = queue.isNotEmpty() && currentIndex < queue.size - 1

    val hasPrevious: Boolean
        get() = queue.isNotEmpty() && currentIndex > 0
}
