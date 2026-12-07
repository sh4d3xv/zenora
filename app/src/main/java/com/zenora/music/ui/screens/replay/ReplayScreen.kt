package com.zenora.music.ui.screens.replay

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.domain.replay.ReplayPeriod
import com.zenora.music.domain.replay.ReplaySummary
import com.zenora.music.domain.replay.buildReplayShareText
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.FilterPill
import com.zenora.music.ui.components.GlassCard
import com.zenora.music.ui.components.GlassIconButton
import com.zenora.music.ui.components.SectionHeader
import com.zenora.music.ui.components.StatTile
import com.zenora.music.ui.components.ZenoraTopBar
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary
import com.zenora.music.util.formatListeningTime

@Composable
fun ReplayScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReplayViewModel = hiltViewModel()
) {
    val period by viewModel.period.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        ZenoraTopBar(
            title = "ZENORA Replay",
            subtitle = period.label,
            onBack = onBack,
            trailing = {
                GlassIconButton(
                    icon = Icons.Rounded.Share,
                    contentDescription = "Share Replay",
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                buildReplayShareText(period, summary)
                            )
                        }
                        context.startActivity(
                            Intent.createChooser(intent, "Share ZENORA Replay")
                        )
                    },
                    size = 46.dp
                )
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReplayPeriod.entries.forEach { entry ->
                        FilterPill(
                            label = entry.label,
                            selected = entry == period,
                            onClick = { viewModel.selectPeriod(entry) }
                        )
                    }
                }
            }

            if (summary.isEmpty) {
                item {
                    EmptyState(
                        title = "Nothing to replay yet",
                        message = "Play a few tracks and your ${period.label.lowercase()} recap will appear here."
                    )
                }
            } else {
                item { ReplayHero(summary) }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            value = summary.plays.toString(),
                            label = "PLAYS",
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            value = summary.uniqueArtists.toString(),
                            label = "ARTISTS",
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            value = summary.uniqueTracks.toString(),
                            label = "TRACKS",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (summary.topArtists.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Top artists",
                            subtitle = "Your most played voices ${period.label.lowercase()}"
                        )
                    }
                    itemsIndexed(summary.topArtists) { index, artist ->
                        RankRow(
                            rank = index + 1,
                            title = artist.artist,
                            subtitle = "${artist.plays} plays",
                            trailing = null
                        )
                    }
                }

                if (summary.topTracks.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Top tracks",
                            subtitle = "On repeat ${period.label.lowercase()}"
                        )
                    }
                    itemsIndexed(summary.topTracks) { index, track ->
                        RankRow(
                            rank = index + 1,
                            title = track.title,
                            subtitle = track.artist,
                            trailing = "${track.plays}×"
                        )
                    }
                }

                if (summary.topAlbums.isNotEmpty()) {
                    item { SectionHeader(title = "Top albums") }
                    itemsIndexed(summary.topAlbums) { index, album ->
                        RankRow(
                            rank = index + 1,
                            title = album.album,
                            subtitle = album.artist,
                            trailing = "${album.plays} plays"
                        )
                    }
                }

                if (summary.topGenres.isNotEmpty()) {
                    item { SectionHeader(title = "Top genres") }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            summary.topGenres.forEach { genre ->
                                FilterPill(
                                    label = "${genre.genre}, ${genre.plays} plays",
                                    selected = false,
                                    onClick = {}
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Replay is built from your local play history. " +
                            "Nothing is uploaded or shared unless you tap Share.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplayHero(summary: ReplaySummary) {
    GlassCard {
        Column {
            Text(
                text = "You listened for",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = formatListeningTime(summary.listeningMs),
                style = MaterialTheme.typography.displaySmall,
                color = TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (summary.plays == 1) {
                    "Across 1 play and ${summary.uniqueTracks} track."
                } else {
                    "Across ${summary.plays} plays and ${summary.uniqueTracks} tracks."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun RankRow(
    rank: Int,
    title: String,
    subtitle: String,
    trailing: String?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(28.dp)
        )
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
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary
            )
        }
    }
}
