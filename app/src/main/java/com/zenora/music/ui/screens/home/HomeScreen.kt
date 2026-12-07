package com.zenora.music.ui.screens.home

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtSection
import com.zenora.music.domain.ScanState
import com.zenora.music.domain.model.Track
import com.zenora.music.ui.components.AlbumCard
import com.zenora.music.ui.components.ArtistCard
import com.zenora.music.ui.components.Artwork
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.GlassIconButton
import com.zenora.music.ui.components.HorizontalTrackTile
import com.zenora.music.ui.components.LiquidHeader
import com.zenora.music.ui.components.LocalTrackActions
import com.zenora.music.ui.components.PlaylistCard
import com.zenora.music.ui.components.SectionHeader
import com.zenora.music.ui.components.glassSurface
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary
import com.zenora.music.util.audioPermission
import com.zenora.music.util.formatListeningTime
import com.zenora.music.util.hasAudioPermission

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenLibrary: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onPlayRemote: (List<YtItem>, Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onArtistClick: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val quickPicks by viewModel.quickPicks.collectAsStateWithLifecycle()
    val forgottenFavorites by viewModel.forgottenFavorites.collectAsStateWithLifecycle()
    val shuffledForgotten = remember(forgottenFavorites) { forgottenFavorites.shuffled() }
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val openTrackActions = LocalTrackActions.current
    val madeForYou by viewModel.madeForYou.collectAsStateWithLifecycle()
    val trending by viewModel.trending.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()

    var permissionGranted by remember { mutableStateOf(context.hasAudioPermission()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) viewModel.scan()
    }

    val libraryEmpty = recentlyPlayed.isEmpty() && recentlyAdded.isEmpty() &&
        favorites.isEmpty() && albums.isEmpty()

    val greeting = remember {
        when (java.time.LocalTime.now().hour) {
            in 0..4 -> "Late night"
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            LiquidHeader(
                title = greeting,
                subtitle = if (stats.localTracks > 0) {
                    "${stats.localTracks} tracks on this device"
                } else {
                    "Your music, stored locally"
                },
                trailing = {
                    GlassIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        onClick = onOpenSettings,
                        size = 44.dp
                    )
                }
            )
        }

        if (!permissionGranted) {
            item {
                PermissionBanner(onGrant = { permissionLauncher.launch(audioPermission()) })
            }
        }

        (scanState as? ScanState.Scanning)?.let {
            item { ScanStatusRow("Scanning your device…", showSpinner = true) }
        }
        (scanState as? ScanState.Done)?.let {
            item {
                ScanStatusRow(
                    message = if (it.count > 0) {
                        "Library updated, ${it.count} new tracks"
                    } else {
                        "Library is up to date"
                    },
                    showSpinner = false
                )
            }
        }
        (scanState as? ScanState.Failed)?.let {
            item { ScanStatusRow(it.message, showSpinner = false, isError = true) }
        }

        // One record, held up to the light. The newest play is the only thing
        // on this screen that gets a full-bleed sleeve; everything below is an
        // index. This is the first thing you see when you open the app.
        recentlyPlayed.firstOrNull()?.let { latest ->
            item {
                ContinueListeningCard(
                    track = latest,
                    onClick = { onPlay(recentlyPlayed, 0) }
                )
            }
        }

        if (quickPicks.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Quick picks",
                    subtitle = "A fresh mix from your library",
                    actionLabel = "Refresh",
                    onAction = viewModel::refreshQuickPicks
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(quickPicks, key = { it.id }) { track ->
                        HorizontalTrackTile(
                            track = track,
                            onClick = { onPlay(quickPicks, quickPicks.indexOf(track)) },
                            onMore = { openTrackActions(track) }
                        )
                    }
                }
            }
        }

        if (shuffledForgotten.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Forgotten favorites",
                    subtitle = "Saved but not played in 30 days",
                    actionLabel = "Shuffle",
                    onAction = { onPlay(shuffledForgotten, 0) }
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(shuffledForgotten, key = { it.id }) { track ->
                        HorizontalTrackTile(
                            track = track,
                            onClick = {
                                onPlay(shuffledForgotten, shuffledForgotten.indexOf(track))
                            },
                            onMore = { openTrackActions(track) }
                        )
                    }
                }
            }
        }

        if (albums.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Featured albums",
                    subtitle = "From your library",
                    actionLabel = "All",
                    onAction = onOpenLibrary
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(albums.take(10), key = { it.name }) { album ->
                        AlbumCard(album = album, onClick = { onAlbumClick(album.name) })
                    }
                }
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Favorites",
                    subtitle = "Tracks you keep coming back to",
                    actionLabel = "Library",
                    onAction = onOpenLibrary
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favorites.take(12), key = { it.id }) { track ->
                        HorizontalTrackTile(
                            track = track,
                            onClick = { onPlay(favorites, favorites.indexOf(track)) },
                            onMore = { openTrackActions(track) }
                        )
                    }
                }
            }
        }

        if (madeForYou.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Made for you",
                    subtitle = "Built from what you play"
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(madeForYou, key = { it.id }) { track ->
                        HorizontalTrackTile(
                            track = track,
                            onClick = { onPlay(madeForYou, madeForYou.indexOf(track)) },
                            onMore = { openTrackActions(track) }
                        )
                    }
                }
            }
        }

        when (val state = trending) {
            is TrendingState.Loading -> item {
                TrendingPlaceholder()
            }
            is TrendingState.Ready -> {
                state.sections.take(2).forEach { section ->
                    item {
                        SectionHeader(
                            title = section.title ?: "Trending",
                            subtitle = "From YouTube Music, played here"
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(section.items.take(12), key = { it.stableId }) { item ->
                                TrendingCard(item) {
                                    onPlayRemote(section.items.take(12), section.items.take(12).indexOf(item))
                                }
                            }
                        }
                    }
                }
            }
            is TrendingState.Failed -> item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Online charts unavailable",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.loadTrending(force = true) }) {
                        Text("Retry")
                    }
                }
            }
        }

        if (playlists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recommended playlists",
                    subtitle = "Yours and imported"
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        PlaylistCard(playlist = playlist, onClick = { onPlaylistClick(playlist.id) })
                    }
                }
            }
        }

        if (artists.isNotEmpty()) {
            item { SectionHeader(title = "Popular artists") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(artists, key = { it.name }) { artist ->
                        ArtistCard(artist = artist, onClick = { onArtistClick(artist.name) })
                    }
                }
            }
        }

        if (libraryEmpty && permissionGranted) {
            item {
                EmptyState(
                    title = "Your library is empty",
                    message = "Scan this device to add your music. Everything stays local and private.",
                    actionLabel = "Scan now",
                    onAction = viewModel::scan
                )
            }
        }
    }
}

@Composable
private fun ContinueListeningCard(track: Track, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = "Resume ${track.title}", onClick = onClick)
    ) {
        if (track.artworkUri != null) {
            AsyncImage(
                model = track.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize().background(scheme.surfaceVariant))
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.08f),
                        0.45f to Color.Black.copy(alpha = 0.28f),
                        1f to Color.Black.copy(alpha = 0.84f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 72.dp, bottom = 16.dp)
        ) {
            Text(
                text = "Continue listening",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.5.sp,
                    letterSpacing = 0.5.sp
                ),
                color = Color.White.copy(alpha = 0.76f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artistOrUnknown,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
                .size(46.dp)
                .clip(CircleShape)
                .background(scheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = scheme.onPrimary,
                modifier = Modifier.size(25.dp)
            )
        }
    }
}

@Composable
private fun PermissionBanner(onGrant: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Allow music access",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = "ZENORA only reads audio files on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        TextButton(onClick = onGrant) { Text("Allow") }
    }
}

@Composable
private fun ScanStatusRow(
    message: String,
    showSpinner: Boolean,
    isError: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (showSpinner) {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) MaterialTheme.colorScheme.error else TextSecondary
        )
    }
}

@Composable
private fun TrendingPlaceholder() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(13.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "Loading YouTube Music charts…",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun TrendingCard(item: YtItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Box {
            Artwork(model = item.thumbnail, size = 148.dp, corner = 10.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    // These tracks play inside ZENORA now; an "open externally"
                    // glyph would contradict the playback behaviour.
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.subtitle.ifBlank { "YouTube Music" },
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
