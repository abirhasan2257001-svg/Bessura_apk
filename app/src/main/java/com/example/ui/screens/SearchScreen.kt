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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.download.DownloadProgress
import com.example.data.model.GenreCategory
import com.example.data.model.Track
import com.example.player.BesuraPlaybackState
import com.example.ui.GENRE_CATEGORIES
import com.example.ui.components.TrackItemView
import com.example.ui.theme.BesuraCardSurface
import com.example.ui.theme.BesuraDeepBlack
import com.example.ui.theme.BesuraElevatedSurface
import com.example.ui.theme.BesuraGreen
import com.example.ui.theme.BesuraGreenDark
import com.example.ui.theme.BesuraSliderInactive
import com.example.ui.theme.BesuraTextMuted
import com.example.ui.theme.BesuraTextPrimary
import com.example.ui.theme.BesuraTextSecondary

@Composable
fun SearchScreen(
    searchQuery: String,
    searchResults: List<Track>,
    searchSuggestions: List<String> = emptyList(),
    isSearching: Boolean,
    selectedGenre: GenreCategory?,
    genreTracks: List<Track>,
    isGenreLoading: Boolean,
    playbackState: BesuraPlaybackState,
    downloadProgressMap: Map<String, DownloadProgress>,
    onQueryChanged: (String) -> Unit,
    onSearchSubmit: (String) -> Unit = {},
    onGenreSelected: (GenreCategory) -> Unit,
    onClearGenre: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onFavoriteToggle: (Track) -> Unit,
    onDownloadClick: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("search_screen")
    ) {
        // Search Header Bar
        if (selectedGenre == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Search",
                    color = BesuraTextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onQueryChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input_field"),
                    placeholder = {
                        Text(
                            text = "Search songs, artists, albums, or lyrics...",
                            color = BesuraTextMuted,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = BesuraTextSecondary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onQueryChanged("") }) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear",
                                    tint = BesuraTextSecondary
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BesuraElevatedSurface,
                        unfocusedContainerColor = BesuraCardSurface,
                        focusedBorderColor = BesuraGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = BesuraTextPrimary,
                        unfocusedTextColor = BesuraTextPrimary
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            onSearchSubmit(searchQuery)
                        }
                    )
                )

                // Live Autocomplete Suggestions
                if (searchQuery.isNotBlank() && searchSuggestions.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(searchSuggestions) { suggestion ->
                            Surface(
                                color = BesuraElevatedSurface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.clickable {
                                    focusManager.clearFocus()
                                    onQueryChanged(suggestion)
                                    onSearchSubmit(suggestion)
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TrendingUp,
                                        contentDescription = null,
                                        tint = BesuraGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = suggestion,
                                        color = BesuraTextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Body Content
        when {
            // Genre Detail View
            selectedGenre != null -> {
                GenreDetailView(
                    genre = selectedGenre,
                    tracks = genreTracks,
                    isLoading = isGenreLoading,
                    playbackState = playbackState,
                    downloadProgressMap = downloadProgressMap,
                    onBack = onClearGenre,
                    onTrackClick = onTrackClick,
                    onFavoriteToggle = onFavoriteToggle,
                    onDownloadClick = onDownloadClick,
                    onAddToPlaylistClick = onAddToPlaylistClick
                )
            }

            // Search Loading
            isSearching && searchResults.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = BesuraGreen)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Searching YouTube Music...",
                            color = BesuraTextSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // Search Results
            searchQuery.isNotBlank() -> {
                if (searchResults.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp, vertical = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No results found for \"$searchQuery\"",
                                color = BesuraTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Try searching for a different song title, artist, or album name.",
                                color = BesuraTextMuted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TOP RESULTS (${searchResults.size})",
                                    color = BesuraTextMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSearching) {
                                    CircularProgressIndicator(
                                        color = BesuraGreen,
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }

                        items(searchResults) { track ->
                            TrackItemView(
                                track = track,
                                isPlaying = playbackState.isPlaying,
                                isCurrentTrack = playbackState.currentTrack?.id == track.id,
                                downloadProgress = downloadProgressMap[track.id],
                                onTrackClick = { onTrackClick(track, searchResults) },
                                onFavoriteToggle = { onFavoriteToggle(track) },
                                onDownloadClick = { onDownloadClick(track) },
                                onAddToPlaylistClick = { onAddToPlaylistClick(track) }
                            )
                        }
                    }
                }
            }

            // Default: Browse Genres Grid
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Browse all",
                        color = BesuraTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(GENRE_CATEGORIES) { genre ->
                            GenreBrowseTile(
                                genre = genre,
                                onClick = { onGenreSelected(genre) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GenreBrowseTile(
    genre: GenreCategory,
    onClick: () -> Unit
) {
    val baseColor = Color(genre.colorHex)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        baseColor,
                        baseColor.copy(alpha = 0.7f)
                    )
                )
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(
            text = genre.name,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart)
        )
    }
}

@Composable
private fun GenreDetailView(
    genre: GenreCategory,
    tracks: List<Track>,
    isLoading: Boolean,
    playbackState: BesuraPlaybackState,
    downloadProgressMap: Map<String, DownloadProgress>,
    onBack: () -> Unit,
    onTrackClick: (Track, List<Track>) -> Unit,
    onFavoriteToggle: (Track) -> Unit,
    onDownloadClick: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit
) {
    val genreColor = Color(genre.colorHex)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp)
    ) {
        // Genre Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                genreColor,
                                genreColor.copy(alpha = 0.5f),
                                BesuraDeepBlack
                            )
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
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = "GENRE",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = genre.name,
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        // Action Buttons Row
        item {
            if (tracks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onTrackClick(tracks.first(), tracks) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BesuraGreen,
                            contentColor = BesuraDeepBlack
                        ),
                        shape = CircleShape
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play All",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play All", fontWeight = FontWeight.Bold)
                    }

                    IconButton(
                        onClick = {
                            val shuffled = tracks.shuffled()
                            onTrackClick(shuffled.first(), shuffled)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = BesuraGreen
                        )
                    }
                }
            }
        }

        // Tracks List or Loading
        if (isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = BesuraGreen)
                }
            }
        } else if (tracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No songs found for this genre.",
                        color = BesuraTextMuted,
                        fontSize = 14.sp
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
                    onAddToPlaylistClick = { onAddToPlaylistClick(track) }
                )
            }
        }
    }
}
