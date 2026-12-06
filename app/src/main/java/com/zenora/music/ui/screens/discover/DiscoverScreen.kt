package com.zenora.music.ui.screens.discover

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.ui.components.AlbumCard
import com.zenora.music.ui.components.ArtistCard
import com.zenora.music.ui.components.Artwork
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.FilterPill
import com.zenora.music.ui.components.HorizontalTrackTile
import com.zenora.music.ui.components.LiquidHeader
import com.zenora.music.ui.components.PlaylistCard
import com.zenora.music.ui.components.SectionHeader
import com.zenora.music.ui.components.glassSurface
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary

@Composable
fun DiscoverScreen(
    onPlay: (List<com.zenora.music.domain.model.Track>, Int) -> Unit,
    onPlayRemote: (List<YtItem>, Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (Long) -> Unit,
    onGenreClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DiscoverViewModel = hiltViewModel()
) {
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val newReleases by viewModel.newReleases.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val chartsState by viewModel.chartsState.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val moodsState by viewModel.moodsState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loadCharts()
        viewModel.loadHome()
        viewModel.loadMoods()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            LiquidHeader(
                title = "Discover",
                eyebrow = "EXPLORE",
                subtitle = "Your library plus live public YouTube Music charts"
            )
        }

        item {
            when (val state = chartsState) {
                ChartsState.Idle, ChartsState.Loading -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Loading YouTube Music charts…",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                is ChartsState.Failed -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Charts unavailable right now",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Retry",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { viewModel.loadCharts(force = true) }
                            .padding(6.dp)
                    )
                }
                is ChartsState.Success -> Unit
            }
        }

        (chartsState as? ChartsState.Success)?.sections?.take(3)?.forEach { section ->
            item {
                SectionHeader(
                    title = section.title ?: "Charts",
                    subtitle = "YouTube Music · plays in ZENORA"
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val playable = section.items.take(12)
                    items(playable, key = { it.stableId }) { item ->
                        ChartCard(item) { onPlayRemote(playable, playable.indexOf(item)) }
                    }
                }
            }
        }

        (homeState as? ChartsState.Success)?.sections?.take(3)?.forEach { section ->
            item {
                SectionHeader(
                    title = section.title ?: "For you",
                    subtitle = "YouTube Music · editorial shelf"
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val playable = section.items.take(12)
                    items(playable, key = { "home-${it.stableId}" }) { item ->
                        ChartCard(item) { onPlayRemote(playable, playable.indexOf(item)) }
                    }
                }
            }
        }

        (moodsState as? ChartsState.Success)?.sections?.take(3)?.forEach { section ->
            item {
                SectionHeader(
                    title = section.title ?: "Moods & genres",
                    subtitle = "YouTube Music · pick a mood, play it here"
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val playable = section.items.take(12)
                    items(playable, key = { "mood-${it.stableId}" }) { item ->
                        ChartCard(item) { onPlayRemote(playable, playable.indexOf(item)) }
                    }
                }
            }
        }

        if (genres.isNotEmpty()) {
            item { SectionHeader(title = "Genres", subtitle = "From your local metadata") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genres) { genre ->
                        FilterPill(label = genre, selected = false, onClick = { onGenreClick(genre) })
                    }
                }
            }
        }

        if (newReleases.isNotEmpty()) {
            item { SectionHeader(title = "Recently added", subtitle = "On this device") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(newReleases.take(12), key = { it.id }) { track ->
                        HorizontalTrackTile(
                            track = track,
                            onClick = { onPlay(newReleases, newReleases.indexOf(track)) }
                        )
                    }
                }
            }
        }

        if (artists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Popular artists",
                    subtitle = "Ranked by tracks in your library"
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(artists.take(12)) { artist ->
                        ArtistCard(artist = artist, onClick = { onArtistClick(artist.name) })
                    }
                }
            }
        }

        if (albums.isNotEmpty()) {
            item { SectionHeader(title = "Albums") }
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

        val importedPlaylists = playlists.filter { it.isImported }
        if (importedPlaylists.isNotEmpty()) {
            item { SectionHeader(title = "Imported playlists", subtitle = "Metadata only") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(importedPlaylists, key = { it.id }) { playlist ->
                        PlaylistCard(playlist = playlist, onClick = { onPlaylistClick(playlist.id) })
                    }
                }
            }
        }

        if (genres.isEmpty() && artists.isEmpty() && albums.isEmpty() && newReleases.isEmpty()) {
            item {
                EmptyState(
                    title = "Nothing local to discover yet",
                    message = "Scan your device in Library. ZENORA builds discovery from real local metadata; it does not invent catalogue entries."
                )
            }
        }

        item {
            Text(
                text = "Charts and search come from YouTube Music's public catalogue. " +
                    "Streams are resolved on demand; ZENORA does not download audio or bypass DRM.",
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
            )
        }
    }
}

@Composable
private fun ChartCard(item: YtItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(144.dp)
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Artwork(model = item.thumbnail, size = 144.dp, corner = 16.dp)
        Spacer(Modifier.height(6.dp))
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
