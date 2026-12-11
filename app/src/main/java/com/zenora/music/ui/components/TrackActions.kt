/*
 * ZENORA — GPL-3.0
 * A single, reusable track action sheet so every list can offer the same
 * actions as the big clients: play next, queue, radio, favorite, add to a
 * playlist, jump to album/artist and share.
 */
package com.zenora.music.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.download.DownloadManager
import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.domain.download.DownloadState
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.provider.ProviderType
import com.zenora.music.playback.PlaybackConnection
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Opens the shared track action sheet for a given track. */
val LocalTrackActions = staticCompositionLocalOf<(Track) -> Unit> { {} }

@HiltViewModel
class TrackActionsViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val connection: PlaybackConnection,
    private val downloadManager: DownloadManager
) : ViewModel() {

    val favoriteIds: StateFlow<Set<String>> = musicRepository.favorites
        .map { tracks -> tracks.mapTo(mutableSetOf()) { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Offline state per track id; the sheet renders live download progress. */
    val downloads: StateFlow<Map<String, DownloadEntity>> = downloadManager.downloads
        .map { rows -> rows.associateBy { it.trackId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun playNext(track: Track) = connection.playNext(track)
    fun addToQueue(track: Track) = connection.addToQueue(track)
    fun startRadio(track: Track) = connection.startRadio(track)

    fun download(track: Track) = downloadManager.enqueue(track)
    fun cancelDownload(track: Track) = downloadManager.cancel(track.id)
    fun removeDownload(track: Track) = downloadManager.remove(track.id)

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { musicRepository.toggleFavorite(track) }
    }

    fun addToPlaylist(playlistId: Long, track: Track, onDone: (String) -> Unit) {
        viewModelScope.launch {
            playlistRepository.addTrack(playlistId, track.id)
            onDone("Added “${track.title}” to the playlist")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionsHost(
    track: Track?,
    onDismiss: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    viewModel: TrackActionsViewModel = hiltViewModel()
) {
    if (track == null) return
    val favorites by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showPlaylists by remember(track.id) { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(model = track.artworkUri, size = 56.dp, corner = 8.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 2
                    )
                    Text(
                        text = track.artist.ifBlank { "Unknown artist" },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            TrackActionRow(
                icon = Icons.Rounded.QueueMusic,
                label = "Play next",
                onClick = {
                    viewModel.playNext(track)
                    onDismiss()
                }
            )
            TrackActionRow(
                icon = Icons.Rounded.PlaylistPlay,
                label = "Add to queue",
                onClick = {
                    viewModel.addToQueue(track)
                    onDismiss()
                }
            )
            TrackActionRow(
                icon = Icons.Rounded.Radio,
                label = "Start radio",
                onClick = {
                    viewModel.startRadio(track)
                    onDismiss()
                }
            )
            val favorite = track.id in favorites
            TrackActionRow(
                icon = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (favorite) "Remove from favorites" else "Favorite",
                onClick = { viewModel.toggleFavorite(track) }
            )
            if (track.resolvedProviderType == ProviderType.YOUTUBE) {
                DownloadActionRow(
                    row = downloads[track.id],
                    onDownload = { viewModel.download(track) },
                    onCancel = { viewModel.cancelDownload(track) },
                    onRemove = { viewModel.removeDownload(track) }
                )
            }
            TrackActionRow(
                icon = Icons.Rounded.Add,
                label = "Add to playlist",
                onClick = { showPlaylists = !showPlaylists }
            )
            if (showPlaylists) {
                if (playlists.isEmpty()) {
                    Text(
                        text = "No playlists yet. Create one in the Library tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(start = 48.dp, top = 4.dp, bottom = 8.dp)
                    )
                } else {
                    playlists.forEach { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.addToPlaylist(playlist.id, track) { message ->
                                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                    }
                                    onDismiss()
                                }
                                .padding(start = 48.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${playlist.trackCount} tracks",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
            if (track.album.isNotBlank() || track.artist.isNotBlank()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
            if (track.album.isNotBlank()) {
                TrackActionRow(
                    icon = Icons.Rounded.Album,
                    label = "Go to album",
                    onClick = {
                        onAlbumClick(track.album)
                        onDismiss()
                    }
                )
            }
            if (track.artist.isNotBlank()) {
                TrackActionRow(
                    icon = Icons.Rounded.Person,
                    label = "Go to artist",
                    onClick = {
                        onArtistClick(track.artist)
                        onDismiss()
                    }
                )
            }
            TrackActionRow(
                icon = Icons.Rounded.Share,
                label = "Share",
                onClick = {
                    val text = buildString {
                        append(track.title)
                        if (track.artist.isNotBlank()) append(" — ").append(track.artist)
                        track.externalUrl?.takeIf { it.isNotBlank() }?.let {
                            append('\n').append(it)
                        }
                    }
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(
                        Intent.createChooser(send, "Share track")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun DownloadActionRow(
    row: DownloadEntity?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit
) {
    when {
        row == null || row.state == DownloadState.CANCELLED -> TrackActionRow(
            icon = Icons.Rounded.Download,
            label = "Download",
            onClick = onDownload
        )
        row.state == DownloadState.QUEUED -> TrackActionRow(
            icon = Icons.Rounded.Download,
            label = "Queued — tap to cancel",
            onClick = onCancel
        )
        row.state == DownloadState.RUNNING -> {
            val total = row.totalBytes
            val progress = if (total > 0L) {
                (row.bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            } else {
                null
            }
            val percent = if (total > 0L) {
                ((row.bytes * 100) / total).toInt().coerceIn(0, 100)
            } else {
                null
            }
            TrackActionRow(
                icon = Icons.Rounded.Download,
                label = "Downloading — tap to cancel",
                supporting = percent?.let { "$it%" } ?: "Starting…",
                progress = progress,
                onClick = onCancel
            )
        }
        row.state == DownloadState.DONE -> TrackActionRow(
            icon = Icons.Rounded.DownloadDone,
            label = "Remove download",
            supporting = "Available offline",
            onClick = onRemove
        )
        else -> TrackActionRow(
            icon = Icons.Rounded.Download,
            label = "Retry download",
            supporting = row.error ?: "Download failed",
            onClick = onDownload
        )
    }
}

@Composable
private fun TrackActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    supporting: String? = null,
    progress: Float? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
                if (supporting != null) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2
                    )
                }
            }
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 40.dp, end = 8.dp, bottom = 10.dp)
            )
        }
    }
}
