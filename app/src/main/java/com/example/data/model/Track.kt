package com.example.data.model

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val localFilePath: String? = null,
    val isDownloaded: Boolean = false,
    val isFavorite: Boolean = false,
    val genre: String = "Pop",
    val releaseDate: String = "",
    val sourceProvider: String = "iTunes"
) {
    val isLocal: Boolean
        get() = !localFilePath.isNullOrBlank()

    val effectivePlayableUri: String
        get() = if (isLocal) localFilePath!! else streamUrl
}

data class Playlist(
    val id: Long = 0,
    val name: String,
    val description: String = "",
    val coverUrl: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val trackCount: Int = 0
)

data class GenreCategory(
    val id: String,
    val name: String,
    val colorHex: Long,
    val iconName: String = "MusicNote",
    val searchQuery: String
)
