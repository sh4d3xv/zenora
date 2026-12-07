package com.zenora.music.ui.screens.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.domain.ScanState
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.Track
import com.zenora.music.ui.components.AlbumCard
import com.zenora.music.ui.components.ArtistCard
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.FilterPill
import com.zenora.music.ui.components.GlassIconButton
import com.zenora.music.ui.components.LiquidHeader
import com.zenora.music.ui.components.LocalTrackActions
import com.zenora.music.ui.components.PlaylistCard
import com.zenora.music.ui.components.SectionHeader
import com.zenora.music.ui.components.TrackRow
import com.zenora.music.ui.components.ZenoraButton
import com.zenora.music.ui.components.glassSurface
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary
import com.zenora.music.util.audioPermission
import com.zenora.music.util.formatDuration
import com.zenora.music.util.hasAudioPermission

private enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    IMPORTED("Imported")
}

private enum class SongSort(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    RECENT("Recent")
}

@Composable
fun LibraryScreen(
    onOpenPlayer: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val openTrackActions = LocalTrackActions.current
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val imported by viewModel.imported.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()

    var tab by remember { mutableStateOf(LibraryTab.SONGS) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    var permissionGranted by remember { mutableStateOf(context.hasAudioPermission()) }
    var songSort by remember { mutableStateOf(SongSort.TITLE) }
    var songQuery by remember { mutableStateOf("") }

    val visibleSongs = remember(tracks, songSort, songQuery) {
        val needle = songQuery.trim().lowercase()
        val filtered = if (needle.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.lowercase().contains(needle) ||
                    track.artist.lowercase().contains(needle) ||
                    track.album.lowercase().contains(needle)
            }
        }
        when (songSort) {
            SongSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            SongSort.ARTIST -> filtered.sortedWith(
                compareBy({ it.artist.lowercase() }, { it.title.lowercase() })
            )
            SongSort.ALBUM -> filtered.sortedWith(
                compareBy(
                    { it.album.lowercase() },
                    { it.trackNumber },
                    { it.title.lowercase() }
                )
            )
            SongSort.RECENT -> filtered.sortedByDescending { it.dateAdded }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) viewModel.scan()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LiquidHeader(
                title = "Library",
                eyebrow = "YOUR COLLECTION",
                subtitle = "${tracks.size} local · ${favorites.size} favorites · ${playlists.size} playlists",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (scanState is ScanState.Scanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        GlassIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Scan library",
                            onClick = {
                                if (permissionGranted) viewModel.scan()
                                else permissionLauncher.launch(audioPermission())
                            },
                            size = 46.dp
                        )
                    }
                }
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryTab.entries) { entry ->
                    FilterPill(
                        label = entry.label,
                        selected = tab == entry,
                        onClick = { tab = entry }
                    )
                }
            }
        }

        if (tab == LibraryTab.PLAYLISTS) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(RoundedCornerShape(18.dp))
                        .clickable { showCreateDialog = true }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "New playlist",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
            }
        }

        when (tab) {
            LibraryTab.SONGS -> {
                if (tracks.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No songs yet",
                            message = if (permissionGranted) {
                                "Scan your device to import audio from local storage."
                            } else {
                                "Allow audio access so ZENORA can read music from this device."
                            },
                            actionLabel = if (permissionGranted) "Scan library" else "Grant access",
                            onAction = {
                                if (permissionGranted) viewModel.scan()
                                else permissionLauncher.launch(audioPermission())
                            }
                        )
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = songQuery,
                                onValueChange = { songQuery = it },
                                placeholder = { Text("Search songs, artists, albums") },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(SongSort.entries) { sort ->
                                    FilterPill(
                                        label = sort.label,
                                        selected = songSort == sort,
                                        onClick = { songSort = sort }
                                    )
                                }
                            }
                        }
                    }
                    if (visibleSongs.isEmpty()) {
                        item {
                            EmptyState(
                                title = "No matches",
                                message = "Nothing in your library matches \"$songQuery\"."
                            )
                        }
                    }
                    items(visibleSongs, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            onClick = { onPlay(visibleSongs, visibleSongs.indexOf(track)) },
                            onMore = { openTrackActions(track) },
                            modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                        )
                    }
                }
            }

            LibraryTab.ALBUMS -> {
                if (albums.isEmpty()) {
                    item { EmptyState(title = "No albums", message = "Albums appear after a library scan.") }
                } else {
                    items(albums.chunked(2)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { album ->
                                AlbumCard(
                                    album = album,
                                    onClick = { onAlbumClick(album.name) },
                                    modifier = Modifier.weight(1f),
                                    width = 160.dp
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            LibraryTab.ARTISTS -> {
                if (artists.isEmpty()) {
                    item { EmptyState(title = "No artists", message = "Artists appear after a library scan.") }
                } else {
                    items(artists.chunked(3)) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { artist ->
                                ArtistCard(
                                    artist = artist,
                                    onClick = { onArtistClick(artist.name) },
                                    size = 92.dp
                                )
                            }
                        }
                    }
                }
            }

            LibraryTab.PLAYLISTS -> {
                if (playlists.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No playlists",
                            message = "Create a playlist and add tracks from your library.",
                            icon = Icons.Rounded.LibraryMusic,
                            actionLabel = "Create playlist",
                            onAction = { showCreateDialog = true }
                        )
                    }
                } else {
                    items(playlists, key = { it.id }) { playlist ->
                        PlaylistListRow(playlist = playlist, onClick = { onPlaylistClick(playlist.id) })
                    }
                }
            }

            LibraryTab.FAVORITES -> {
                if (favorites.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No favorites",
                            message = "Tap the heart on a track to keep it here."
                        )
                    }
                } else {
                    items(favorites, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            onClick = { onPlay(favorites, favorites.indexOf(track)) },
                            isFavorite = true,
                            onToggleFavorite = { viewModel.toggleFavorite(track) },
                            modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                        )
                    }
                }
            }

            LibraryTab.IMPORTED -> {
                if (imported.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Nothing imported",
                            message = "Saved YouTube Music tracks and Spotify metadata imports appear here. YouTube tracks play inside ZENORA; metadata-only rows report that they are unavailable."
                        )
                    }
                } else {
                    items(imported, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            onClick = { onPlay(imported, imported.indexOf(track)) },
                            modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                        )
                    }
                }
            }
        }

        if (scanState is ScanState.Done) {
            item {
                Text(
                    "Scan complete · ${(scanState as ScanState.Done).count} tracks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (scanState is ScanState.Failed) {
            item {
                Text(
                    (scanState as ScanState.Failed).message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = newName
                        if (name.isNotBlank()) {
                            viewModel.createPlaylist(name) { id -> onPlaylistClick(id) }
                        }
                        newName = ""
                        showCreateDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    val pendingTrack = trackForPlaylist
    if (pendingTrack != null) {
        AlertDialog(
            onDismissRequest = { trackForPlaylist = null },
            title = { Text("Add to playlist") },
            text = {
                if (playlists.isEmpty()) {
                    Text("Create a playlist first.")
                } else {
                    Column {
                        playlists.forEach { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.addToPlaylist(playlist.id, pendingTrack.id)
                                        trackForPlaylist = null
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${playlist.trackCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackForPlaylist = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PlaylistListRow(
    playlist: Playlist,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.zenora.music.ui.components.Artwork(
            model = playlist.coverUri,
            size = 52.dp,
            corner = 14.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${playlist.trackCount} tracks · ${playlist.source.name.lowercase()}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
