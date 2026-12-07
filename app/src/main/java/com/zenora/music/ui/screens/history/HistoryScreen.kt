package com.zenora.music.ui.screens.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.domain.history.HistoryTime
import com.zenora.music.domain.model.HistoryEntry
import com.zenora.music.domain.model.Track
import com.zenora.music.ui.components.Artwork
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.GlassIconButton
import com.zenora.music.ui.components.LocalTrackActions
import com.zenora.music.ui.components.ZenoraTopBar
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary

@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val openActions = LocalTrackActions.current
    var showClear by remember { mutableStateOf(false) }
    val now = remember(entries) { System.currentTimeMillis() }
    val tracks = remember(entries) { entries.map { it.track } }

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ZenoraTopBar(
            title = "Play history",
            subtitle = if (entries.isEmpty()) {
                "Nothing played yet"
            } else {
                "${entries.size} plays, newest first"
            },
            onBack = onBack,
            trailing = {
                if (entries.isNotEmpty()) {
                    GlassIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear history",
                        onClick = { showClear = true },
                        size = 46.dp
                    )
                }
            }
        )

        if (entries.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
            ) {
                EmptyState(
                    title = "No play history",
                    message = "Tracks you play will show up here, newest first."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                itemsIndexed(
                    items = entries,
                    key = { index, entry -> "${entry.track.id}:${entry.playedAt}:$index" }
                ) { index, entry ->
                    HistoryRow(
                        entry = entry,
                        now = now,
                        onClick = { onPlay(tracks, index) },
                        onMore = { openActions(entry.track) }
                    )
                }
            }
        }
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("Clear play history?") },
            text = {
                Text(
                    "This removes the listening log used by Replay and the History " +
                        "screen. Tracks, favorites and playlists stay untouched."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clear()
                        showClear = false
                    }
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    now: Long,
    onClick: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(model = entry.track.artworkUri, size = 52.dp, corner = 14.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.track.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.track.artistOrUnknown,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = HistoryTime.label(entry.playedAt, now),
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                maxLines = 1
            )
        }
        IconButton(onClick = onMore) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More actions",
                tint = TextTertiary
            )
        }
    }
}
