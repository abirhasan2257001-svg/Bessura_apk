package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.download.DownloadProgress
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.player.BesuraPlaybackState
import com.example.ui.components.TrackItemView
import com.example.ui.theme.BesuraAccentBlue
import com.example.ui.theme.BesuraAccentPurple
import com.example.ui.theme.BesuraCardSurface
import com.example.ui.theme.BesuraDeepBlack
import com.example.ui.theme.BesuraElevatedSurface
import com.example.ui.theme.BesuraGreen
import com.example.ui.theme.BesuraGreenDark
import com.example.ui.theme.BesuraGreenLight
import com.example.ui.theme.BesuraSliderInactive
import com.example.ui.theme.BesuraTextMuted
import com.example.ui.theme.BesuraTextPrimary
import com.example.ui.theme.BesuraTextSecondary

enum class LibraryFilter {
    ALL,
    PLAYLISTS,
    LIKED_SONGS,
    DOWNLOADS,
    HISTORY
}

@Composable
fun LibraryScreen(
    playlists: List<Playlist>,
    favoriteTracks: List<Track>,
    downloadedTracks: List<Track>,
    historyTracks: List<Track>,
    playbackState: BesuraPlaybackState,
    downloadProgressMap: Map<String, DownloadProgress>,
    onTrackClick: (Track, List<Track>) -> Unit,
    onFavoriteToggle: (Track) -> Unit,
    onDownloadClick: (Track) -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onRemoveFromPlaylist: (Long, String) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    getPlaylistTracks: (Long) -> kotlinx.coroutines.flow.Flow<List<Track>>,
    modifier: Modifier = Modifier
) {
    var activeFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var showLikedSongsView by remember { mutableStateOf(false) }
    var showDownloadsView by remember { mutableStateOf(false) }

    when {
        selectedPlaylist != null -> {
            PlaylistDetailScreen(
                playlist = selectedPlaylist!!,
                getPlaylistTracks = getPlaylistTracks,
                playbackState = playbackState,
                downloadProgressMap = downloadProgressMap,
                onBack = { selectedPlaylist = null },
                onTrackClick = onTrackClick,
                onFavoriteToggle = onFavoriteToggle,
                onDownloadClick = onDownloadClick,
                onDeletePlaylist = {
                    onDeletePlaylist(selectedPlaylist!!.id)
                    selectedPlaylist = null
                },
                onRemoveTrack = { trackId ->
                    onRemoveFromPlaylist(selectedPlaylist!!.id, trackId)
                },
                onAddToPlaylistClick = onAddToPlaylistClick
            )
        }

        showLikedSongsView -> {
            CollectionDetailScreen(
                title = "Liked Songs",
                subtitle = "${favoriteTracks.size} songs",
                tracks = favoriteTracks,
                badgeIcon = Icons.Default.Favorite,
                badgeColor = BesuraGreen,
                playbackState = playbackState,
                downloadProgressMap = downloadProgressMap,
                onBack = { showLikedSongsView = false },
                onTrackClick = onTrackClick,
                onFavoriteToggle = onFavoriteToggle,
                onDownloadClick = onDownloadClick,
                onAddToPlaylistClick = onAddToPlaylistClick
            )
        }

        showDownloadsView -> {
            CollectionDetailScreen(
                title = "Downloads",
                subtitle = "${downloadedTracks.size} songs downloaded for offline listening",
                tracks = downloadedTracks,
                badgeIcon = Icons.Default.Download,
                badgeColor = BesuraAccentBlue,
                playbackState = playbackState,
                downloadProgressMap = downloadProgressMap,
                onBack = { showDownloadsView = false },
                onTrackClick = onTrackClick,
                onFavoriteToggle = onFavoriteToggle,
                onDownloadClick = onDownloadClick,
                onDeleteDownload = onRemoveDownload,
                onAddToPlaylistClick = onAddToPlaylistClick
            )
        }

        else -> {
            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .testTag("library_screen"),
                contentPadding = PaddingValues(bottom = 120.dp)
            ) {
                // Header Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Your Library",
                            color = BesuraTextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )

                        IconButton(
                            onClick = { showCreatePlaylistDialog = true },
                            modifier = Modifier.size(40.dp).testTag("create_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Create Playlist",
                                tint = BesuraTextPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                // Filter Chips Row
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        items(LibraryFilter.values()) { filter ->
                            val label = when (filter) {
                                LibraryFilter.ALL -> "All"
                                LibraryFilter.PLAYLISTS -> "Playlists"
                                LibraryFilter.LIKED_SONGS -> "Liked Songs"
                                LibraryFilter.DOWNLOADS -> "Downloads"
                                LibraryFilter.HISTORY -> "History"
                            }
                            val selected = activeFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { activeFilter = filter },
                                label = { Text(label, fontSize = 13.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BesuraGreen,
                                    selectedLabelColor = BesuraDeepBlack,
                                    containerColor = BesuraElevatedSurface,
                                    labelColor = BesuraTextSecondary
                                ),
                                shape = RoundedCornerShape(20.dp)
                            )
                        }
                    }
                }

                // Liked Songs pinned tile
                if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.LIKED_SONGS) {
                    item {
                        LibraryHeaderCard(
                            title = "Liked Songs",
                            subtitle = "${favoriteTracks.size} songs",
                            icon = Icons.Default.Favorite,
                            gradientColors = listOf(BesuraAccentPurple, BesuraGreen),
                            onClick = { showLikedSongsView = true }
                        )
                    }
                }

                // Downloads pinned tile
                if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.DOWNLOADS) {
                    item {
                        LibraryHeaderCard(
                            title = "Downloaded Music",
                            subtitle = "${downloadedTracks.size} songs (Offline Ready)",
                            icon = Icons.Default.CheckCircle,
                            gradientColors = listOf(BesuraAccentBlue, BesuraGreenDark),
                            onClick = { showDownloadsView = true }
                        )
                    }
                }

                // User Playlists Section
                if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.PLAYLISTS) {
                    item {
                        Text(
                            text = "PLAYLISTS",
                            color = BesuraTextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }

                    if (playlists.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp, horizontal = 20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No custom playlists yet. Tap + to create one!",
                                    color = BesuraTextMuted,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        items(playlists) { playlist ->
                            PlaylistRow(
                                playlist = playlist,
                                onClick = { selectedPlaylist = playlist }
                            )
                        }
                    }
                }

                // History Section
                if (activeFilter == LibraryFilter.HISTORY) {
                    item {
                        Text(
                            text = "RECENTLY PLAYED HISTORY (${historyTracks.size})",
                            color = BesuraTextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        )
                    }

                    if (historyTracks.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No history yet. Start playing tracks!",
                                    color = BesuraTextMuted,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        items(historyTracks) { track ->
                            TrackItemView(
                                track = track,
                                isPlaying = playbackState.isPlaying,
                                isCurrentTrack = playbackState.currentTrack?.id == track.id,
                                downloadProgress = downloadProgressMap[track.id],
                                onTrackClick = { onTrackClick(track, historyTracks) },
                                onFavoriteToggle = { onFavoriteToggle(track) },
                                onDownloadClick = { onDownloadClick(track) },
                                onAddToPlaylistClick = { onAddToPlaylistClick(track) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name, desc ->
                onCreatePlaylist(name, desc)
                showCreatePlaylistDialog = false
            }
        )
    }
}

@Composable
private fun LibraryHeaderCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    gradientColors: List<Color>,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = BesuraCardSurface
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Brush.linearGradient(gradientColors)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = BesuraTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    color = BesuraTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: Playlist,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(BesuraElevatedSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.QueueMusic,
                contentDescription = null,
                tint = BesuraTextMuted,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                color = BesuraTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (playlist.description.isNotBlank()) playlist.description else "Playlist • User created",
                color = BesuraTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
fun CollectionDetailScreen(
    title: String,
    subtitle: String,
    tracks: List<Track>,
    badgeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeColor: Color,
    playbackState: BesuraPlaybackState,
    downloadProgressMap: Map<String, DownloadProgress>,
    onBack: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onFavoriteToggle: (Track) -> Unit,
    onDownloadClick: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    onDeleteDownload: ((String) -> Unit)? = null
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        // Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(badgeColor.copy(alpha = 0.6f), BesuraDeepBlack)
                        )
                    )
                    .padding(16.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Action Buttons
        if (tracks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onTrackClick(tracks.first(), tracks) },
                        colors = ButtonDefaults.buttonColors(containerColor = BesuraGreen),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = BesuraDeepBlack,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play All", color = BesuraDeepBlack, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = {
                            val shuffled = tracks.shuffled()
                            onTrackClick(shuffled.first(), shuffled)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BesuraElevatedSurface),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = null,
                            tint = BesuraTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle", color = BesuraTextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No songs here yet",
                        color = BesuraTextMuted,
                        fontSize = 15.sp
                    )
                }
            }
        } else {
            items(tracks) { track ->
                TrackItemView(
                    track = track,
                    isPlaying = playbackState.isPlaying,
                    isCurrentTrack = playbackState.currentTrack?.id == track.id,
                    downloadProgress = downloadProgressMap[track.id],
                    onTrackClick = { onTrackClick(track, tracks) },
                    onFavoriteToggle = { onFavoriteToggle(track) },
                    onDownloadClick = { onDownloadClick(track) },
                    onAddToPlaylistClick = { onAddToPlaylistClick(track) },
                    onDeleteDownloadClick = if (onDeleteDownload != null) { { onDeleteDownload(track.id) } } else null
                )
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    getPlaylistTracks: (Long) -> kotlinx.coroutines.flow.Flow<List<Track>>,
    playbackState: BesuraPlaybackState,
    downloadProgressMap: Map<String, DownloadProgress>,
    onBack: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onFavoriteToggle: (Track) -> Unit,
    onDownloadClick: (Track) -> Unit,
    onDeletePlaylist: () -> Unit,
    onRemoveTrack: (String) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit
) {
    val tracks by getPlaylistTracks(playlist.id).collectAsState(initial = emptyList())
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        // Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(BesuraAccentPurple.copy(alpha = 0.5f), BesuraDeepBlack)
                        )
                    )
                    .padding(16.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                IconButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Playlist",
                        tint = Color(0xFFEF4444)
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = "PLAYLIST",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = playlist.name,
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${tracks.size} songs • ${playlist.description}",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Action Buttons
        if (tracks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onTrackClick(tracks.first(), tracks) },
                        colors = ButtonDefaults.buttonColors(containerColor = BesuraGreen),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = BesuraDeepBlack,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play All", color = BesuraDeepBlack, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = {
                            val shuffled = tracks.shuffled()
                            onTrackClick(shuffled.first(), shuffled)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BesuraElevatedSurface),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = null,
                            tint = BesuraTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Shuffle", color = BesuraTextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "This playlist is empty.\nSearch and add tracks using the 3-dots menu!",
                        color = BesuraTextMuted,
                        fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else {
            items(tracks) { track ->
                TrackItemView(
                    track = track,
                    isPlaying = playbackState.isPlaying,
                    isCurrentTrack = playbackState.currentTrack?.id == track.id,
                    downloadProgress = downloadProgressMap[track.id],
                    onTrackClick = { onTrackClick(track, tracks) },
                    onFavoriteToggle = { onFavoriteToggle(track) },
                    onDownloadClick = { onDownloadClick(track) },
                    onAddToPlaylistClick = { onAddToPlaylistClick(track) },
                    onRemoveFromPlaylistClick = { onRemoveTrack(track.id) }
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Playlist", color = BesuraTextPrimary) },
            text = { Text("Are you sure you want to delete \"${playlist.name}\"?", color = BesuraTextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeletePlaylist()
                }) {
                    Text("Delete", color = Color(0xFFEF4444))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = BesuraTextPrimary)
                }
            },
            containerColor = BesuraCardSurface
        )
    }
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Playlist", color = BesuraTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BesuraGreen,
                        unfocusedBorderColor = BesuraSliderInactive,
                        focusedTextColor = BesuraTextPrimary,
                        unfocusedTextColor = BesuraTextPrimary
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BesuraGreen,
                        unfocusedBorderColor = BesuraSliderInactive,
                        focusedTextColor = BesuraTextPrimary,
                        unfocusedTextColor = BesuraTextPrimary
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name.trim(), description.trim())
                    }
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = BesuraGreen)
            ) {
                Text("Create", color = BesuraDeepBlack, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = BesuraTextPrimary)
            }
        },
        containerColor = BesuraCardSurface
    )
}
