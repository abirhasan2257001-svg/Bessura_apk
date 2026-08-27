package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.download.BesuraDownloadManager
import com.example.data.download.DownloadProgress
import com.example.data.model.GenreCategory
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.repository.BesuraMusicRepository
import com.example.player.BesuraPlaybackState
import com.example.player.BesuraPlayerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

val GENRE_CATEGORIES = listOf(
    GenreCategory("pop", "Pop", 0xFFE91E63, "MusicNote", "Pop Hits"),
    GenreCategory("hiphop", "Hip-Hop", 0xFFFF9800, "Equalizer", "Hip Hop Rap"),
    GenreCategory("rock", "Rock & Alternative", 0xFFF44336, "GraphicEq", "Rock Hits Classic"),
    GenreCategory("rnb", "R&B & Soul", 0xFF9C27B0, "Favorite", "R&B Soul Chill"),
    GenreCategory("electronic", "Electronic / EDM", 0xFF00BCD4, "ElectricBolt", "Electronic EDM Dance"),
    GenreCategory("indie", "Indie & Acoustic", 0xFF4CAF50, "NaturePeople", "Indie Folk Acoustic"),
    GenreCategory("chill", "Chill & Lo-Fi", 0xFF3F51B5, "Bedtime", "Lo-Fi Beats Chill Study"),
    GenreCategory("jazz", "Jazz & Blues", 0xFF795548, "Nightlife", "Jazz Blues Classic"),
    GenreCategory("classical", "Classical & Piano", 0xFF607D8B, "Piano", "Classical Piano Symphony")
)

class BesuraMainViewModel(
    private val repository: BesuraMusicRepository,
    private val playerController: BesuraPlayerController
) : ViewModel() {

    val playbackState: StateFlow<BesuraPlaybackState> = playerController.playbackState
    val downloadProgressMap: StateFlow<Map<String, DownloadProgress>> = repository.downloadManager.downloadProgressMap

    val favoriteTracks: StateFlow<List<Track>> = repository.favoriteTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedTracks: StateFlow<List<Track>> = repository.downloadedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<Track>> = repository.recentHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _trendingTracks = MutableStateFlow<List<Track>>(emptyList())
    val trendingTracks: StateFlow<List<Track>> = _trendingTracks.asStateFlow()

    private val _isTrendingLoading = MutableStateFlow(false)
    val isTrendingLoading: StateFlow<Boolean> = _isTrendingLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Track>>(emptyList())
    val searchResults: StateFlow<List<Track>> = _searchResults.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _selectedGenre = MutableStateFlow<GenreCategory?>(null)
    val selectedGenre: StateFlow<GenreCategory?> = _selectedGenre.asStateFlow()

    private val _genreTracks = MutableStateFlow<List<Track>>(emptyList())
    val genreTracks: StateFlow<List<Track>> = _genreTracks.asStateFlow()

    private val _isGenreLoading = MutableStateFlow(false)
    val isGenreLoading: StateFlow<Boolean> = _isGenreLoading.asStateFlow()

    private var searchJob: Job? = null
    private var suggestionJob: Job? = null

    init {
        loadTrending()
    }

    fun loadTrending() {
        viewModelScope.launch {
            _isTrendingLoading.value = true
            val result = repository.getTrendingSongs()
            result.onSuccess { tracks ->
                _trendingTracks.value = tracks
            }.onFailure {
                // If trending fails (e.g. offline), we fall back gracefully
            }
            _isTrendingLoading.value = false
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        suggestionJob?.cancel()

        if (query.isBlank()) {
            _searchResults.value = emptyList()
            _searchSuggestions.value = emptyList()
            _isSearching.value = false
            return
        }

        // Fetch autocomplete suggestions quickly
        suggestionJob = viewModelScope.launch {
            val suggestions = repository.getSearchSuggestions(query)
            if (_searchQuery.value == query) {
                _searchSuggestions.value = suggestions
            }
        }

        // Fast debounce for search results (200ms)
        searchJob = viewModelScope.launch {
            delay(200)
            executeSearch(query)
        }
    }

    fun executeSearch(query: String = _searchQuery.value) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return

        _searchQuery.value = trimmed
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _isSearching.value = true
            val result = repository.searchSongs(trimmed)
            result.onSuccess { tracks ->
                _searchResults.value = tracks
            }.onFailure {
                _searchResults.value = emptyList()
            }
            _isSearching.value = false
        }
    }

    fun selectGenre(genre: GenreCategory) {
        _selectedGenre.value = genre
        viewModelScope.launch {
            _isGenreLoading.value = true
            val result = repository.getSongsByGenre(genre.searchQuery)
            result.onSuccess { tracks ->
                _genreTracks.value = tracks
            }.onFailure {
                _genreTracks.value = emptyList()
            }
            _isGenreLoading.value = false
        }
    }

    fun clearGenreSelection() {
        _selectedGenre.value = null
        _genreTracks.value = emptyList()
    }

    // Playback Controls
    fun playTrack(track: Track, queue: List<Track> = listOf(track), startIndex: Int = -1) {
        playerController.playTrack(track, queue, startIndex)
    }

    fun togglePlayPause() {
        playerController.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        playerController.seekTo(positionMs)
    }

    fun skipNext() {
        playerController.skipToNext()
    }

    fun skipPrevious() {
        playerController.skipToPrevious()
    }

    fun toggleShuffle() {
        playerController.toggleShuffle()
    }

    fun toggleRepeat() {
        playerController.toggleRepeat()
    }

    fun playQueueIndex(index: Int) {
        playerController.playQueueIndex(index)
    }

    fun removeFromQueue(index: Int) {
        playerController.removeFromQueue(index)
    }

    fun clearPlayerError() {
        playerController.clearError()
    }

    // Favorites & Library
    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            repository.toggleFavorite(track)
        }
    }

    fun downloadTrack(track: Track) {
        repository.downloadTrack(track)
    }

    fun removeDownloadedTrack(trackId: String) {
        viewModelScope.launch {
            repository.removeDownloadedTrack(trackId)
        }
    }

    fun createPlaylist(name: String, description: String = "") {
        viewModelScope.launch {
            repository.createPlaylist(name, description)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun getTracksForPlaylist(playlistId: Long) = repository.getTracksForPlaylist(playlistId)

    companion object {
        fun provideFactory(
            repository: BesuraMusicRepository,
            playerController: BesuraPlayerController
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BesuraMainViewModel(repository, playerController) as T
            }
        }
    }
}
