package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Track
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.MiniPlayer
import com.example.ui.screens.CreatePlaylistDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.BesuraDarkSurface
import com.example.ui.theme.BesuraDeepBlack
import com.example.ui.theme.BesuraGreen
import com.example.ui.theme.BesuraTextMuted
import com.example.ui.theme.BesuraTextPrimary
import com.example.ui.theme.BesuraTextSecondary
import kotlinx.coroutines.launch

enum class MainTab {
    HOME,
    SEARCH,
    LIBRARY
}

@Composable
fun BesuraMainApp(
    viewModel: BesuraMainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // State collections
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val downloadProgressMap by viewModel.downloadProgressMap.collectAsStateWithLifecycle()
    val trendingTracks by viewModel.trendingTracks.collectAsStateWithLifecycle()
    val isTrendingLoading by viewModel.isTrendingLoading.collectAsStateWithLifecycle()
    val recentTracks by viewModel.recentTracks.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val genreTracks by viewModel.genreTracks.collectAsStateWithLifecycle()
    val isGenreLoading by viewModel.isGenreLoading.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var isNowPlayingExpanded by remember { mutableStateOf(false) }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    // Request notification permission for Android 13+
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Permission handled */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Intercept back button if Now Playing is expanded
    BackHandler(enabled = isNowPlayingExpanded) {
        isNowPlayingExpanded = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (!isNowPlayingExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BesuraDarkSurface)
                ) {
                    // Mini Player
                    if (playbackState.currentTrack != null) {
                        MiniPlayer(
                            playbackState = playbackState,
                            onExpand = { isNowPlayingExpanded = true },
                            onPlayPauseToggle = { viewModel.togglePlayPause() },
                            onSkipNext = { viewModel.skipNext() },
                            onFavoriteToggle = {
                                playbackState.currentTrack?.let { viewModel.toggleFavorite(it) }
                            }
                        )
                    }

                    // Bottom Navigation Bar
                    NavigationBar(
                        containerColor = BesuraDeepBlack,
                        contentColor = BesuraTextPrimary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        NavigationBarItem(
                            selected = currentTab == MainTab.HOME,
                            onClick = { currentTab = MainTab.HOME },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == MainTab.HOME) Icons.Default.Home else Icons.Outlined.Home,
                                    contentDescription = "Home"
                                )
                            },
                            label = {
                                Text(
                                    "Home",
                                    fontSize = 11.sp,
                                    fontWeight = if (currentTab == MainTab.HOME) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BesuraGreen,
                                selectedTextColor = BesuraGreen,
                                unselectedIconColor = BesuraTextMuted,
                                unselectedTextColor = BesuraTextMuted,
                                indicatorColor = BesuraDarkSurface
                            ),
                            modifier = Modifier.testTag("tab_home")
                        )

                        NavigationBarItem(
                            selected = currentTab == MainTab.SEARCH,
                            onClick = { currentTab = MainTab.SEARCH },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == MainTab.SEARCH) Icons.Default.Search else Icons.Outlined.Search,
                                    contentDescription = "Search"
                                )
                            },
                            label = {
                                Text(
                                    "Search",
                                    fontSize = 11.sp,
                                    fontWeight = if (currentTab == MainTab.SEARCH) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BesuraGreen,
                                selectedTextColor = BesuraGreen,
                                unselectedIconColor = BesuraTextMuted,
                                unselectedTextColor = BesuraTextMuted,
                                indicatorColor = BesuraDarkSurface
                            ),
                            modifier = Modifier.testTag("tab_search")
                        )

                        NavigationBarItem(
                            selected = currentTab == MainTab.LIBRARY,
                            onClick = { currentTab = MainTab.LIBRARY },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == MainTab.LIBRARY) Icons.Default.LibraryMusic else Icons.Outlined.LibraryMusic,
                                    contentDescription = "Your Library"
                                )
                            },
                            label = {
                                Text(
                                    "Your Library",
                                    fontSize = 11.sp,
                                    fontWeight = if (currentTab == MainTab.LIBRARY) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BesuraGreen,
                                selectedTextColor = BesuraGreen,
                                unselectedIconColor = BesuraTextMuted,
                                unselectedTextColor = BesuraTextMuted,
                                indicatorColor = BesuraDarkSurface
                            ),
                            modifier = Modifier.testTag("tab_library")
                        )
                    }
                }
            }
        },
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Main Tab Content
            when (currentTab) {
                MainTab.HOME -> {
                    HomeScreen(
                        trendingTracks = trendingTracks,
                        isTrendingLoading = isTrendingLoading,
                        recentTracks = recentTracks,
                        favoriteTracks = favoriteTracks,
                        playbackState = playbackState,
                        downloadProgressMap = downloadProgressMap,
                        onTrackClick = { track, queue ->
                            viewModel.playTrack(track, queue)
                        },
                        onFavoriteToggle = { track ->
                            viewModel.toggleFavorite(track)
                        },
                        onDownloadClick = { track ->
                            viewModel.downloadTrack(track)
                            scope.launch {
                                snackbarHostState.showSnackbar("Downloading \"${track.title}\" for offline playback...")
                            }
                        },
                        onAddToPlaylistClick = { track ->
                            trackForPlaylist = track
                        },
                        onGenreClick = { genre ->
                            currentTab = MainTab.SEARCH
                            viewModel.selectGenre(genre)
                        },
                        onRefreshTrending = {
                            viewModel.loadTrending()
                        }
                    )
                }

                MainTab.SEARCH -> {
                    SearchScreen(
                        searchQuery = searchQuery,
                        searchResults = searchResults,
                        searchSuggestions = searchSuggestions,
                        isSearching = isSearching,
                        selectedGenre = selectedGenre,
                        genreTracks = genreTracks,
                        isGenreLoading = isGenreLoading,
                        playbackState = playbackState,
                        downloadProgressMap = downloadProgressMap,
                        onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                        onSearchSubmit = { viewModel.executeSearch(it) },
                        onGenreSelected = { viewModel.selectGenre(it) },
                        onClearGenre = { viewModel.clearGenreSelection() },
                        onTrackClick = { track, queue ->
                            viewModel.playTrack(track, queue)
                        },
                        onFavoriteToggle = { track ->
                            viewModel.toggleFavorite(track)
                        },
                        onDownloadClick = { track ->
                            viewModel.downloadTrack(track)
                            scope.launch {
                                snackbarHostState.showSnackbar("Downloading \"${track.title}\" for offline playback...")
                            }
                        },
                        onAddToPlaylistClick = { track ->
                            trackForPlaylist = track
                        }
                    )
                }

                MainTab.LIBRARY -> {
                    LibraryScreen(
                        playlists = playlists,
                        favoriteTracks = favoriteTracks,
                        downloadedTracks = downloadedTracks,
                        historyTracks = recentTracks,
                        playbackState = playbackState,
                        downloadProgressMap = downloadProgressMap,
                        onTrackClick = { track, queue ->
                            viewModel.playTrack(track, queue)
                        },
                        onFavoriteToggle = { track ->
                            viewModel.toggleFavorite(track)
                        },
                        onDownloadClick = { track ->
                            viewModel.downloadTrack(track)
                            scope.launch {
                                snackbarHostState.showSnackbar("Downloading \"${track.title}\" for offline playback...")
                            }
                        },
                        onCreatePlaylist = { name, desc ->
                            viewModel.createPlaylist(name, desc)
                            scope.launch {
                                snackbarHostState.showSnackbar("Playlist \"$name\" created!")
                            }
                        },
                        onDeletePlaylist = { id ->
                            viewModel.deletePlaylist(id)
                            scope.launch {
                                snackbarHostState.showSnackbar("Playlist deleted")
                            }
                        },
                        onRemoveFromPlaylist = { playlistId, trackId ->
                            viewModel.removeTrackFromPlaylist(playlistId, trackId)
                        },
                        onRemoveDownload = { trackId ->
                            viewModel.removeDownloadedTrack(trackId)
                            scope.launch {
                                snackbarHostState.showSnackbar("Removed from offline downloads")
                            }
                        },
                        onAddToPlaylistClick = { track ->
                            trackForPlaylist = track
                        },
                        getPlaylistTracks = { id -> viewModel.getTracksForPlaylist(id) }
                    )
                }
            }

            // Expandable Now Playing Screen overlay
            AnimatedVisibility(
                visible = isNowPlayingExpanded && playbackState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                NowPlayingScreen(
                    playbackState = playbackState,
                    downloadProgress = playbackState.currentTrack?.let { downloadProgressMap[it.id] },
                    onCollapse = { isNowPlayingExpanded = false },
                    onPlayPauseToggle = { viewModel.togglePlayPause() },
                    onSeekTo = { viewModel.seekTo(it) },
                    onSkipNext = { viewModel.skipNext() },
                    onSkipPrevious = { viewModel.skipPrevious() },
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    onToggleRepeat = { viewModel.toggleRepeat() },
                    onFavoriteToggle = {
                        playbackState.currentTrack?.let { viewModel.toggleFavorite(it) }
                    },
                    onDownloadClick = {
                        playbackState.currentTrack?.let {
                            viewModel.downloadTrack(it)
                            scope.launch {
                                snackbarHostState.showSnackbar("Downloading \"${it.title}\"...")
                            }
                        }
                    },
                    onTrackSelectFromQueue = { idx -> viewModel.playQueueIndex(idx) },
                    onRemoveFromQueue = { idx -> viewModel.removeFromQueue(idx) },
                    onDismissError = { viewModel.clearPlayerError() }
                )
            }
        }
    }

    // Add to playlist modal dialog
    trackForPlaylist?.let { track ->
        AddToPlaylistDialog(
            track = track,
            playlists = playlists,
            onSelectPlaylist = { playlist ->
                viewModel.addTrackToPlaylist(playlist.id, track)
                scope.launch {
                    snackbarHostState.showSnackbar("Added to ${playlist.name}")
                }
                trackForPlaylist = null
            },
            onCreateNewPlaylist = {
                showCreatePlaylistDialog = true
            },
            onDismiss = { trackForPlaylist = null }
        )
    }

    // Create playlist dialog
    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name: String, desc: String ->
                viewModel.createPlaylist(name, desc)
                showCreatePlaylistDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar("Playlist \"$name\" created")
                }
            }
        )
    }
}
