package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.download.DownloadProgress
import com.example.data.model.Track
import com.example.ui.theme.BesuraGreen
import com.example.ui.theme.BesuraGreenLight
import com.example.ui.theme.BesuraTextMuted
import com.example.ui.theme.BesuraTextPrimary
import com.example.ui.theme.BesuraTextSecondary

@Composable
fun TrackItemView(
    track: Track,
    isPlaying: Boolean,
    isCurrentTrack: Boolean,
    downloadProgress: DownloadProgress?,
    onTrackClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onDownloadClick: () -> Unit,
    onAddToPlaylistClick: () -> Unit,
    onDeleteDownloadClick: (() -> Unit)? = null,
    onRemoveFromPlaylistClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onTrackClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("track_item_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Artwork
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            if (track.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = "Cover for ${track.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = BesuraTextMuted,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Playing overlay indicator
            if (isCurrentTrack) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    MiniWaveformAnimation(isPlaying = isPlaying)
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Title and Artist
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = track.title,
                color = if (isCurrentTrack) BesuraGreenLight else BesuraTextPrimary,
                fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.Medium,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                if (track.isDownloaded || (downloadProgress?.isCompleted == true)) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Downloaded Offline",
                        tint = BesuraGreen,
                        modifier = Modifier
                            .size(13.dp)
                            .padding(end = 4.dp)
                    )
                } else if (downloadProgress?.isDownloading == true) {
                    CircularProgressIndicator(
                        progress = { downloadProgress.progress / 100f },
                        strokeWidth = 2.dp,
                        color = BesuraGreen,
                        modifier = Modifier
                            .size(12.dp)
                            .padding(end = 4.dp)
                    )
                }

                Text(
                    text = track.artist,
                    color = BesuraTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Like Button
        IconButton(
            onClick = onFavoriteToggle,
            modifier = Modifier.size(36.dp).testTag("fav_button_${track.id}")
        ) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (track.isFavorite) "Liked" else "Like",
                tint = if (track.isFavorite) BesuraGreen else BesuraTextMuted,
                modifier = Modifier.size(20.dp)
            )
        }

        // More Options Menu
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(36.dp).testTag("more_button_${track.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More Options",
                    tint = BesuraTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                DropdownMenuItem(
                    text = { Text("Add to playlist", color = BesuraTextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylistClick()
                    }
                )

                if (track.isDownloaded || (downloadProgress?.isCompleted == true)) {
                    if (onDeleteDownloadClick != null) {
                        DropdownMenuItem(
                            text = { Text("Remove from Downloads", color = Color(0xFFEF4444)) },
                            onClick = {
                                menuExpanded = false
                                onDeleteDownloadClick()
                            }
                        )
                    }
                } else {
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (downloadProgress?.isDownloading == true) "Downloading (${downloadProgress.progress}%)"
                                else "Download for Offline",
                                color = BesuraTextPrimary
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDownloadClick()
                        },
                        enabled = downloadProgress?.isDownloading != true
                    )
                }

                if (onRemoveFromPlaylistClick != null) {
                    DropdownMenuItem(
                        text = { Text("Remove from this Playlist", color = Color(0xFFEF4444)) },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromPlaylistClick()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun MiniWaveformAnimation(isPlaying: Boolean) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.size(20.dp)
    ) {
        val bars = listOf(0.7f, 1.0f, 0.4f)
        bars.forEach { heightRatio ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 1.dp)
                    .width(3.dp)
                    .size(width = 3.dp, height = (16 * heightRatio).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(BesuraGreen)
            )
        }
    }
}
