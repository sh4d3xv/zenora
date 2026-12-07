package com.zenora.music.ui.screens.player

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import android.view.WindowManager
import com.zenora.music.data.audio.EqualizerPresets
import com.zenora.music.data.prefs.PlayerArtworkStyle
import com.zenora.music.playback.PlayerUiState
import com.zenora.music.ui.components.LiquidBackdrop
import com.zenora.music.ui.components.rememberArtworkAccent
import com.zenora.music.ui.components.Artwork
import com.zenora.music.ui.components.AudioWaveform
import com.zenora.music.ui.components.EmptyState
import com.zenora.music.ui.components.GlassIconButton
import com.zenora.music.ui.components.SourceBadge
import com.zenora.music.ui.components.ZenoraButton
import com.zenora.music.ui.components.glassSurface
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary
import com.zenora.music.util.formatDuration
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    dynamicArtworkColor: Boolean = true,
    artworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.GLASS,
    reduceMotion: Boolean = false,
    keepScreenOn: Boolean = false,
    viewModel: PlayerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val equalizer by viewModel.equalizer.collectAsStateWithLifecycle()
    val waveform by viewModel.waveform.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    val translationState by viewModel.translation.collectAsStateWithLifecycle()
    val romanizationState by viewModel.romanization.collectAsStateWithLifecycle()
    val visualizerRunning by viewModel.visualizerRunning.collectAsStateWithLifecycle()
    val techStats by viewModel.techStats.collectAsStateWithLifecycle()

    var showQueue by remember { mutableStateOf(false) }
    var showSaveQueue by remember { mutableStateOf(false) }
    var queueName by remember { mutableStateOf("") }
    var showLyrics by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    // Vinyl mode spins the cover while audio plays and freezes on pause.
    val discRotation = remember { Animatable(0f) }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVisualizer()
    }

    val track = state.current

    // Keep the display awake only while the full player is on screen.
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(keepScreenOn, activity) {
        if (keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(state.isPlaying, track?.id, artworkStyle, reduceMotion) {
        if (!state.isPlaying || reduceMotion || artworkStyle != PlayerArtworkStyle.VINYL) {
            return@LaunchedEffect
        }
        while (isActive) {
            discRotation.animateTo(
                targetValue = discRotation.value + 360f,
                animationSpec = tween(durationMillis = 24_000, easing = LinearEasing)
            )
        }
    }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            kotlinx.coroutines.delay(3_000)
            viewModel.clearMessage()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        val artworkAccent = rememberArtworkAccent(
            artwork = track?.artworkUri.takeIf { dynamicArtworkColor },
            fallback = MaterialTheme.colorScheme.primary
        )
        LiquidBackdrop(
            artwork = track?.artworkUri,
            intensity = 0.6f,
            accent = artworkAccent,
            animate = !reduceMotion,
            modifier = Modifier.fillMaxSize()
        )

        if (track == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EmptyState(
                    title = "Nothing playing",
                    message = "Pick a track from Home, Search or your Library to start listening.",
                    actionLabel = "Back",
                    onAction = onBack
                )
            }
            return@Box
        }

        // The sleeve is the only element that may shrink. On a tall phone it
        // gets as large as the width allows; on a short one it gives back just
        // enough space that the transport controls never fall off the screen.
        val configuration = LocalConfiguration.current
        val coverSize = remember(configuration.screenHeightDp, configuration.screenWidthDp) {
            val maxByWidth = configuration.screenWidthDp.dp - 46.dp
            val byHeight = configuration.screenHeightDp.dp - 480.dp
            byHeight.coerceIn(148.dp, minOf(maxByWidth, 330.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(top = 10.dp, bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Close player",
                        tint = TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isPlaying) "Playing" else "Paused",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = track.albumOrUnknown,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { showStats = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Stats for nerds",
                        tint = TextSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = TextPrimary,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            Spacer(Modifier.weight(0.7f))

            when (artworkStyle) {
                PlayerArtworkStyle.GLASS -> {
                    Box(
                        modifier = Modifier
                            .size(coverSize)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.80f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(7.dp)
                    ) {
                        Artwork(model = track.artworkUri, size = coverSize - 14.dp, corner = 5.dp)
                    }
                }

                PlayerArtworkStyle.VINYL -> {
                    Box(
                        modifier = Modifier.size(coverSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(Color(0xFF26282C), Color(0xFF07080A))
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.10f),
                                    shape = CircleShape
                                )
                        )
                        Artwork(
                            model = track.artworkUri,
                            size = coverSize - 24.dp,
                            circular = true,
                            modifier = Modifier.graphicsLayer {
                                rotationZ = discRotation.value
                            }
                        )
                        Box(
                            modifier = Modifier
                                .size(coverSize * 0.24f)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                                            Color(0xFF0A0B0D)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.18f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.85f))
                            )
                        }
                    }
                }

                PlayerArtworkStyle.MINIMAL -> {
                    Artwork(
                        model = track.artworkUri,
                        size = coverSize,
                        corner = 4.dp
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Liner-note typography: the title is set like a sleeve credit,
            // flush with the artwork edge. Centred type is the default for
            // players; left alignment lets a long title breathe instead of
            // turning into a stack of centred lines.
            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = track.artistOrUnknown,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                SourceBadge(track.source)
            }

            Spacer(Modifier.height(10.dp))
            AudioWaveform(
                levels = waveform,
                active = state.isPlaying,
                height = 34.dp
            )

            Spacer(Modifier.weight(0.35f))

            Slider(
                value = dragPosition ?: state.positionMs.toFloat(),
                onValueChange = { dragPosition = it },
                onValueChangeFinished = {
                    dragPosition?.let { viewModel.seekTo(it.toLong()) }
                    dragPosition = null
                },
                valueRange = 0f..(state.durationMs.coerceAtLeast(1L)).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    // Deriving from the scheme keeps the rail visible in the
                    // light theme, where a white 12% overlay disappears.
                    inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = formatDuration((dragPosition ?: state.positionMs.toFloat()).toLong()),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatDuration(state.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary
                )
            }

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = viewModel::toggleShuffle,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffle) MaterialTheme.colorScheme.primary else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = viewModel::previous,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = TextPrimary,
                        modifier = Modifier.size(33.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = viewModel::togglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.buffering && !state.isPlaying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 3.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                IconButton(
                    onClick = viewModel::next,
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = TextPrimary,
                        modifier = Modifier.size(33.dp)
                    )
                }
                IconButton(
                    onClick = viewModel::cycleRepeat,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (state.repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            TextSecondary
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PlayerAction(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = "Favorite",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else TextSecondary,
                    onClick = viewModel::toggleFavorite
                )
                PlayerAction(
                    icon = Icons.Rounded.Lyrics,
                    label = "Lyrics",
                    tint = TextSecondary,
                    onClick = {
                        showLyrics = true
                        if (lyricsState is LyricsUiState.Idle) viewModel.loadLyrics()
                    }
                )
                PlayerAction(
                    icon = Icons.Rounded.Equalizer,
                    label = "Equalizer",
                    tint = if (equalizer.enabled) MaterialTheme.colorScheme.primary else TextSecondary,
                    onClick = { showEqualizer = true }
                )
                PlayerAction(
                    icon = Icons.Rounded.Timer,
                    label = if (state.sleepTimerEndsAt != null) "Timer on" else "Sleep",
                    tint = if (state.sleepTimerEndsAt != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        TextSecondary
                    },
                    onClick = { showSleep = true }
                )
            }

            if (!visualizerRunning) {
                TextButton(onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) viewModel.startVisualizer()
                    else recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                    Text(
                        "Enable live visualizer",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextTertiary
                    )
                }
            }

            state.message?.let { message ->
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }

            if (!track.playable) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "This track is metadata only and unavailable to stream in ZENORA.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showQueue) {
        ModalBottomSheet(onDismissRequest = { showQueue = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Queue",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${state.queue.size} tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                    if (state.queue.isNotEmpty()) {
                        TextButton(onClick = {
                            queueName = "Queue ${java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date())}"
                            showSaveQueue = true
                        }) {
                            Text("Save")
                        }
                        TextButton(onClick = { viewModel.clearQueue(); showQueue = false }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                    itemsIndexed(state.queue, key = { index, item -> "$index-${item.id}" }) { index, item ->
                        val active = index == state.queueIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .clickable {
                                    viewModel.playQueueItem(index)
                                    showQueue = false
                                }
                                .padding(vertical = 6.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (active) "▶" else "${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.primary else TextTertiary,
                                modifier = Modifier.width(24.dp)
                            )
                            Artwork(model = item.artworkUri, size = 42.dp, corner = 6.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.artistOrUnknown,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.moveQueueItem(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Move up",
                                    tint = if (index > 0) TextSecondary else TextTertiary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.moveQueueItem(index, index + 1) },
                                enabled = index < state.queue.lastIndex,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Move down",
                                    tint = if (index < state.queue.lastIndex) {
                                        TextSecondary
                                    } else {
                                        TextTertiary.copy(alpha = 0.3f)
                                    },
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.removeQueueItem(index) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove from queue",
                                    tint = TextTertiary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveQueue) {
        AlertDialog(
            onDismissRequest = { showSaveQueue = false },
            title = { Text("Save queue as playlist") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = queueName,
                    onValueChange = { queueName = it },
                    singleLine = true,
                    label = { Text("Playlist name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = queueName.trim().ifBlank { "Saved queue" }
                        viewModel.saveQueueAsPlaylist(name) { message ->
                            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                        }
                        showSaveQueue = false
                        showQueue = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveQueue = false }) { Text("Cancel") }
            }
        )
    }

    if (showLyrics) {
        ModalBottomSheet(onDismissRequest = { showLyrics = false }) {
            LyricsSheet(
                state = lyricsState,
                positionMs = state.positionMs,
                translation = translationState,
                romanization = romanizationState,
                onOffsetChange = viewModel::shiftLyricsOffset,
                onRetry = { viewModel.loadLyrics(refresh = true) },
                onTranslate = viewModel::translateLyrics,
                onClearTranslation = viewModel::clearTranslation,
                onRomanize = viewModel::romanizeLyrics,
                onClearRomanization = viewModel::clearRomanization
            )
        }
    }

    if (showEqualizer) {
        ModalBottomSheet(onDismissRequest = { showEqualizer = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 36.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Equalizer",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (equalizer.available) {
                                equalizer.preset ?: "${equalizer.levels.size}-band system equalizer"
                            } else {
                                "Unavailable for this audio session"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                    Switch(
                        checked = equalizer.enabled,
                        onCheckedChange = viewModel::setEqualizerEnabled,
                        enabled = equalizer.available
                    )
                }
                Spacer(Modifier.height(16.dp))
                if (equalizer.available) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        EqualizerPresets.all.forEach { preset ->
                            val selected = equalizer.preset == preset.name
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    TextSecondary
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
                                        }
                                    )
                                    .clickable { viewModel.applyEqualizerPreset(preset.name) }
                                    .heightIn(min = 44.dp)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    equalizer.levels.forEachIndexed { index, level ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = formatFrequency(equalizer.centerFrequenciesHz.getOrNull(index) ?: 0),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                                modifier = Modifier.width(52.dp)
                            )
                            Slider(
                                value = level.toFloat(),
                                onValueChange = { viewModel.setBandLevel(index, it.toInt().toShort()) },
                                valueRange = equalizer.minLevel.toFloat()..equalizer.maxLevel.toFloat(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    val currentTrack = track
    if (showStats && currentTrack != null) {
        AlertDialog(
            onDismissRequest = { showStats = false },
            title = { Text("Stats for nerds") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatRow("Title", currentTrack.title)
                    StatRow("Artist", currentTrack.artistOrUnknown)
                    StatRow("Album", currentTrack.albumOrUnknown)
                    StatRow("Source", currentTrack.source.name.lowercase())
                    StatRow("Provider", currentTrack.resolvedProviderType.name.lowercase())
                    StatRow("Duration", formatDuration(currentTrack.durationMs))
                    StatRow(
                        "Format",
                        techStats.mimeType.ifBlank { "—" }
                            .substringAfter('/')
                            .substringBefore(';')
                    )
                    StatRow("Codec", techStats.codec.ifBlank { "—" })
                    StatRow(
                        "Bitrate",
                        if (techStats.bitrateKbps > 0) "${techStats.bitrateKbps} kbps" else "—"
                    )
                    StatRow(
                        "Sample rate",
                        if (techStats.sampleRateHz > 0) {
                            String.format(
                                java.util.Locale.US,
                                "%.1f kHz",
                                techStats.sampleRateHz / 1000.0
                            )
                        } else {
                            "—"
                        }
                    )
                    StatRow(
                        "Channels",
                        if (techStats.channelCount > 0) {
                            if (techStats.channelCount == 1) "Mono" else "Stereo ×${techStats.channelCount}"
                        } else {
                            "—"
                        }
                    )
                    StatRow("Buffered", formatDuration(techStats.bufferedMs.coerceAtLeast(0L)))
                }
            },
            confirmButton = {
                TextButton(onClick = { showStats = false }) { Text("Close") }
            }
        )
    }

    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false },
            title = { Text("Sleep timer") },
            text = {
                Column {
                    Text(
                        text = "Playback fades out over 8 seconds so it stops gently.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    state.sleepTimerEndsAt?.let { endsAt ->
                        val minutesLeft =
                            ((endsAt - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
                        Text(
                            text = if (minutesLeft > 0) {
                                "Timer ends in about $minutesLeft minutes."
                            } else {
                                "Timer ends within a minute."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    listOf(5, 10, 15, 30, 45, 60, 90).forEach { minutes ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setSleepTimer(minutes)
                                    showSleep = false
                                }
                                .padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = "$minutes minutes",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setSleepAtEndOfTrack()
                                showSleep = false
                            }
                            .padding(vertical = 12.dp)
                    ) {
                        Column {
                            Text(
                                text = "End of current track",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Waits for this song to finish, then fades out.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextTertiary
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setSleepTimer(0)
                                showSleep = false
                            }
                            .padding(vertical = 12.dp)
                    ) {
                        Text(
                            text = "Turn off timer",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleep = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun PlayerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            // 56dp keeps the four quick actions comfortably tappable without
            // making the bottom of the player feel crowded.
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(23.dp))
        Spacer(Modifier.height(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

private fun formatFrequency(hz: Int): String =
    if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz"

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
