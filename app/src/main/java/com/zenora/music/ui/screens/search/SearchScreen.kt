package com.zenora.music.ui.screens.search

import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtSection
import com.zenora.music.domain.model.Track
import com.zenora.music.ui.components.Artwork
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.FilterPill
import com.zenora.music.ui.components.LiquidHeader
import com.zenora.music.ui.components.LocalTrackActions
import com.zenora.music.ui.components.SectionHeader
import com.zenora.music.ui.components.TrackRow
import com.zenora.music.ui.components.glassSurface
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary

@Composable
fun SearchScreen(
    onPlay: (List<Track>, Int) -> Unit,
    onPlayRemote: (List<YtItem>, Int) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val openTrackActions = LocalTrackActions.current
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val spotifyMessage by viewModel.spotifyMessage.collectAsStateWithLifecycle()

    LaunchedEffect(spotifyMessage) {
        val text = spotifyMessage ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        viewModel.clearMessage()
    }

    val albums = results.map { it.album }.filter { it.isNotBlank() }.distinct()
    val artists = results.map { it.artist }.filter { it.isNotBlank() }.distinct()
    val matchingPlaylists = playlists.filter {
        query.isBlank() || it.name.contains(query, ignoreCase = true)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            LiquidHeader(
                title = "Search",
                eyebrow = "FIND YOUR SOUND",
                subtitle = "Tracks, albums, artists and playlists — local and YouTube Music"
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .glassSurface(RoundedCornerShape(20.dp)),
                placeholder = { Text("What do you want to hear?", color = TextTertiary) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = TextSecondary)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.submitQuery() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = MaterialTheme.colorScheme.primary
                )
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchFilter.entries) { entry ->
                    FilterPill(
                        label = entry.label,
                        selected = filter == entry,
                        onClick = { viewModel.setFilter(entry) }
                    )
                }
            }
        }

        if (query.contains("spotify", ignoreCase = true)) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Spotify link detected",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Import the public metadata into your library",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                    Text(
                        text = "Import",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { viewModel.importSpotifyLink(query) }
                            .padding(8.dp)
                    )
                }
            }
        }

        if (query.isNotBlank() && !query.contains("spotify", ignoreCase = true)) {
            when (val state = online) {
                OnlineState.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Searching YouTube Music…",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                is OnlineState.Failed -> item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassSurface(RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Online search unavailable",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clickable { viewModel.searchOnline() }
                                .padding(6.dp)
                        )
                    }
                }
                is OnlineState.Ready -> {
                    state.page.sections.forEach { section ->
                        item {
                            SectionHeader(
                                title = section.title ?: "YouTube Music",
                                subtitle = "Plays in ZENORA"
                            )
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(section.items, key = { it.stableId }) { item ->
                                    OnlineCard(item) {
                                        onPlayRemote(section.items, section.items.indexOf(item))
                                    }
                                }
                            }
                        }
                    }
                }
                OnlineState.Idle -> item {
                    Text(
                        text = "Press search to look beyond your library",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary
                    )
                }
            }
        }

        if (query.isBlank()) {
            if (history.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Recent searches",
                        actionLabel = "Clear",
                        onAction = viewModel::clearHistory
                    )
                }
                items(history) { term ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassSurface(RoundedCornerShape(16.dp))
                            .clickable {
                                viewModel.useHistoryTerm(term)
                                viewModel.submitQuery()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = TextTertiary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = term,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                item {
                    EmptyState(
                        title = "Find your next favorite",
                        message = "Search your local library or imported metadata. Results update as you type.",
                        icon = Icons.Rounded.Search
                    )
                }
            }
        } else {
            when (filter) {
                SearchFilter.ALL, SearchFilter.TRACKS -> {
                    if (results.isEmpty()) {
                        item {
                            EmptyState(
                                title = "No matches",
                                message = "Nothing in your library matches \"$query\".",
                                icon = Icons.Rounded.Search
                            )
                        }
                    } else {
                        items(results, key = { it.id }) { track ->
                            TrackRow(
                                track = track,
                                onClick = {
                                    if (track.playable) {
                                        onPlay(results, results.indexOf(track))
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "“${track.title}” is metadata only and unavailable in ZENORA.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onMore = { openTrackActions(track) },
                                modifier = Modifier.glassSurface(RoundedCornerShape(18.dp))
                            )
                        }
                    }
                }

                SearchFilter.ALBUMS -> {
                    if (albums.isEmpty()) {
                        item { EmptyState(title = "No albums", message = "No album matches \"$query\".") }
                    } else {
                        items(albums) { album ->
                            SimpleResultRow(
                                title = album,
                                subtitle = "Album",
                                onClick = { onAlbumClick(album) }
                            )
                        }
                    }
                }

                SearchFilter.ARTISTS -> {
                    if (artists.isEmpty()) {
                        item { EmptyState(title = "No artists", message = "No artist matches \"$query\".") }
                    } else {
                        items(artists) { artist ->
                            SimpleResultRow(
                                title = artist,
                                subtitle = "Artist",
                                onClick = { onArtistClick(artist) }
                            )
                        }
                    }
                }

                SearchFilter.PLAYLISTS -> {
                    if (matchingPlaylists.isEmpty()) {
                        item { EmptyState(title = "No playlists", message = "No playlist matches \"$query\".") }
                    } else {
                        items(matchingPlaylists, key = { it.id }) { playlist ->
                            SimpleResultRow(
                                title = playlist.name,
                                subtitle = "${playlist.trackCount} tracks",
                                onClick = { onPlaylistClick(playlist.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineCard(item: YtItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(140.dp)
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Artwork(model = item.thumbnail, size = 140.dp, corner = 16.dp)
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

@Composable
private fun SimpleResultRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
            )
        }
    }
}
