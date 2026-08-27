package com.example.data.repository

import com.example.data.download.BesuraDownloadManager
import com.example.data.local.BesuraDatabase
import com.example.data.local.PlayHistoryEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.source.MusicSourceProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class BesuraMusicRepository(
    private val database: BesuraDatabase,
    private val sourceProvider: MusicSourceProvider,
    val downloadManager: BesuraDownloadManager
) {
    private val trackDao = database.trackDao()
    private val playlistDao = database.playlistDao()
    private val historyDao = database.historyDao()
    private val downloadDao = database.downloadDao()

    val favoriteTracks: Flow<List<Track>> = trackDao.getFavoriteTracks().map { list ->
        list.map { it.toTrack() }
    }

    val downloadedTracks: Flow<List<Track>> = trackDao.getDownloadedTracks().map { list ->
        list.map { it.toTrack() }
    }

    val recentHistory: Flow<List<Track>> = historyDao.getRecentlyPlayedTracks().map { list ->
        list.map { it.toTrack() }
    }

    val playlists: Flow<List<Playlist>> = playlistDao.getAllPlaylists().map { list ->
        list.map { entity ->
            Playlist(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                coverUrl = entity.coverUrl,
                createdAt = entity.createdAt
            )
        }
    }

    fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>> {
        return playlistDao.getTracksForPlaylist(playlistId).map { list ->
            list.map { it.toTrack() }
        }
    }

    suspend fun searchSongs(query: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        val result = sourceProvider.search(query)
        result.onSuccess { tracks ->
            // Update tracks with local favorite & download state if present
            tracks.forEach { track ->
                val cached = trackDao.getTrackById(track.id)
                if (cached != null) {
                    trackDao.insertTrack(
                        TrackEntity.fromTrack(
                            track.copy(
                                isFavorite = cached.isFavorite,
                                isDownloaded = cached.isDownloaded,
                                localFilePath = cached.localFilePath
                            )
                        )
                    )
                }
            }
        }
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        when (sourceProvider) {
            is com.example.data.source.BesuraBackendSourceProvider -> sourceProvider.getSearchSuggestions(query)
            is com.example.data.source.YouTubeMusicSourceProvider -> sourceProvider.getSearchSuggestions(query)
            else -> emptyList()
        }
    }

    suspend fun getTrendingSongs(): Result<List<Track>> = withContext(Dispatchers.IO) {
        sourceProvider.getTrending()
    }

    suspend fun getSongsByGenre(genre: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        sourceProvider.getByGenre(genre)
    }

    suspend fun toggleFavorite(track: Track): Boolean = withContext(Dispatchers.IO) {
        val existing = trackDao.getTrackById(track.id)
        val newFavoriteState = !(existing?.isFavorite ?: track.isFavorite)

        val updatedEntity = if (existing != null) {
            existing.copy(isFavorite = newFavoriteState, updatedAt = System.currentTimeMillis())
        } else {
            TrackEntity.fromTrack(track.copy(isFavorite = newFavoriteState))
        }
        trackDao.insertTrack(updatedEntity)
        newFavoriteState
    }

    suspend fun recordPlayedTrack(track: Track) = withContext(Dispatchers.IO) {
        val existing = trackDao.getTrackById(track.id)
        if (existing == null) {
            trackDao.insertTrack(TrackEntity.fromTrack(track))
        }
        historyDao.insertHistory(PlayHistoryEntity(trackId = track.id))
    }

    suspend fun createPlaylist(name: String, description: String = "", coverUrl: String = ""): Long = withContext(Dispatchers.IO) {
        playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name,
                description = description,
                coverUrl = coverUrl
            )
        )
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) = withContext(Dispatchers.IO) {
        val existing = trackDao.getTrackById(track.id)
        if (existing == null) {
            trackDao.insertTrack(TrackEntity.fromTrack(track))
        }
        playlistDao.insertTrackToPlaylist(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = track.id
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) = withContext(Dispatchers.IO) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    fun downloadTrack(track: Track) {
        downloadManager.downloadTrack(track)
    }

    suspend fun removeDownloadedTrack(trackId: String) {
        downloadManager.removeDownloadedTrack(trackId)
    }
}
