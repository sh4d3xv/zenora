package com.zenora.music.ui.screens.detail

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.data.export.PlaylistExport
import com.zenora.music.domain.model.Track
import com.zenora.music.ui.components.Artwork
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.LocalTrackActions
import com.zenora.music.ui.components.TrackRow
import com.zenora.music.ui.components.ZenoraButton
import com.zenora.music.ui.components.ZenoraTopBar
import com.zenora.music.ui.components.glassSurface
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary

@Composable
fun PlaylistDetailScreen(
    onBack: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistDetailViewModel = hiltViewModel()
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val name by viewModel.name.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<Track?>(null) }
    var draftName by remember(name) { mutableStateOf(name) }

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ZenoraTopBar(
            title = name,
            subtitle = "${tracks.size} tracks",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = {
                        if (tracks.isEmpty()) return@IconButton
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/x-m3u"
                            putExtra(Intent.EXTRA_SUBJECT, name)
                            putExtra(Intent.EXTRA_TEXT, PlaylistExport.toM3u(name, tracks))
                        }
                        context.startActivity(
                            Intent.createChooser(send, "Share playlist")
                        )
                    }
                ) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = "Share playlist",
                        tint = TextSecondary
                    )
                }
                IconButton(onClick = { showRename = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = TextSecondary)
                }
                IconButton(onClick = { showDelete = true }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = TextSecondary)
                }
            }
        )

        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CollectionHeader(
                    artwork = tracks.firstOrNull()?.artworkUri,
                    title = name,
                    subtitle = "${tracks.size} tracks",
                    circular = false,
                    onPlayAll = { if (tracks.isNotEmpty()) viewModel.play(0) }
                )
            }
            if (tracks.isEmpty()) {
                item {
                    EmptyState(
                        title = "Empty playlist",
                        message = "Add tracks from your Library using the menu on any song."
                    )
                }
            } else {
                items(tracks, key = { it.id }) { track ->
                    TrackRow(
                        track = track,
                        onClick = { viewModel.play(tracks.indexOf(track)) },
                        onMore = { removeTarget = track },
                        modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                    )
                }
            }
        }
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename playlist") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    label = { Text("Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (draftName.isNotBlank()) viewModel.rename(draftName)
                    showRename = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Cancel") }
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete playlist?") },
            text = { Text("This removes the playlist, not the audio files on your device.") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    viewModel.delete(onBack)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Cancel") }
            }
        )
    }

    removeTarget?.let { track ->
        val index = tracks.indexOf(track)
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("Manage track") },
            text = {
                Text(
                    "\"${track.title}\" is at position ${index + 1} of ${tracks.size}."
                )
            },
            confirmButton = {
                Row {
                    TextButton(
                        enabled = index > 0,
                        onClick = {
                            viewModel.moveTrack(index, index - 1)
                            removeTarget = null
                        }
                    ) { Text("Move up") }
                    TextButton(
                        enabled = index >= 0 && index < tracks.lastIndex,
                        onClick = {
                            viewModel.moveTrack(index, index + 1)
                            removeTarget = null
                        }
                    ) { Text("Move down") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.removeTrack(track.id)
                    removeTarget = null
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            }
        )
    }
}

@Composable
fun AlbumDetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AlbumDetailViewModel = hiltViewModel()
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val openTrackActions = LocalTrackActions.current
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ZenoraTopBar(title = "Album", subtitle = viewModel.album, onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CollectionHeader(
                    artwork = tracks.firstOrNull()?.artworkUri,
                    title = viewModel.album,
                    subtitle = tracks.firstOrNull()?.artistOrUnknown.orEmpty(),
                    circular = false,
                    onPlayAll = { if (tracks.isNotEmpty()) viewModel.play(0) }
                )
            }
            items(tracks, key = { it.id }) { track ->
                TrackRow(
                    track = track,
                    onClick = { viewModel.play(tracks.indexOf(track)) },
                    onMore = { openTrackActions(track) },
                    modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                )
            }
        }
    }
}

@Composable
fun ArtistDetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArtistDetailViewModel = hiltViewModel()
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val openTrackActions = LocalTrackActions.current
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ZenoraTopBar(title = "Artist", subtitle = viewModel.artist, onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CollectionHeader(
                    artwork = tracks.firstOrNull()?.artworkUri,
                    title = viewModel.artist,
                    subtitle = "${tracks.size} tracks",
                    circular = true,
                    onPlayAll = { if (tracks.isNotEmpty()) viewModel.play(0) }
                )
            }
            items(tracks, key = { it.id }) { track ->
                TrackRow(
                    track = track,
                    onClick = { viewModel.play(tracks.indexOf(track)) },
                    onMore = { openTrackActions(track) },
                    modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                )
            }
        }
    }
}

@Composable
fun GenreDetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GenreDetailViewModel = hiltViewModel()
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val openTrackActions = LocalTrackActions.current
    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ZenoraTopBar(title = viewModel.genre, subtitle = "Genre", onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CollectionHeader(
                    artwork = tracks.firstOrNull()?.artworkUri,
                    title = viewModel.genre,
                    subtitle = "${tracks.size} tracks",
                    circular = false,
                    onPlayAll = { if (tracks.isNotEmpty()) viewModel.play(0) }
                )
            }
            items(tracks, key = { it.id }) { track ->
                TrackRow(
                    track = track,
                    onClick = { viewModel.play(tracks.indexOf(track)) },
                    onMore = { openTrackActions(track) },
                    modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                )
            }
        }
    }
}

@Composable
private fun CollectionHeader(
    artwork: String?,
    title: String,
    subtitle: String,
    circular: Boolean,
    onPlayAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Artwork(
            model = artwork,
            size = 190.dp,
            corner = 28.dp,
            circular = circular
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary
        )
        Spacer(Modifier.height(12.dp))
        ZenoraButton(label = "Play all", onClick = onPlayAll)
        Spacer(Modifier.height(6.dp))
    }
}
