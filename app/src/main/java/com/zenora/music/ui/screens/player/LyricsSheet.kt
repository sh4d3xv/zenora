package com.zenora.music.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenora.music.data.lyrics.LyricLine
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary
import com.zenora.music.ui.components.glassSurface

sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Loading : LyricsUiState
    data class Ready(val document: LyricsDocument) : LyricsUiState
    data class Unavailable(val reason: String) : LyricsUiState
}

sealed interface LyricsTranslationUiState {
    data object Idle : LyricsTranslationUiState
    data object Loading : LyricsTranslationUiState
    data class Ready(
        val byLine: Map<Int, String>,
        val plain: String?,
        val providerLabel: String,
        val targetLanguage: String
    ) : LyricsTranslationUiState

    data class Error(val message: String) : LyricsTranslationUiState
}

sealed interface LyricsRomanizationUiState {
    data object Idle : LyricsRomanizationUiState
    data object Loading : LyricsRomanizationUiState
    data class Ready(
        val byLine: Map<Int, String>,
        val plain: String? = null
    ) : LyricsRomanizationUiState

    data class Error(val message: String) : LyricsRomanizationUiState
}

@Composable
fun LyricsSheet(
    state: LyricsUiState,
    positionMs: Long,
    translation: LyricsTranslationUiState = LyricsTranslationUiState.Idle,
    romanization: LyricsRomanizationUiState = LyricsRomanizationUiState.Idle,
    onOffsetChange: (Long) -> Unit,
    onRetry: () -> Unit,
    onTranslate: () -> Unit = {},
    onClearTranslation: () -> Unit = {},
    onRomanize: () -> Unit = {},
    onClearRomanization: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lyrics",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = when (state) {
                        is LyricsUiState.Ready ->
                            state.document.sourceLabel?.let { "Source: $it" } ?: "Synchronized lyrics"
                        is LyricsUiState.Unavailable -> "Not available"
                        LyricsUiState.Loading -> "Loading…"
                        LyricsUiState.Idle -> " "
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextTertiary
                )
            }
            if (state is LyricsUiState.Ready && state.document.hasTimestamps) {
                OffsetControl(
                    offsetMs = state.document.offsetMs,
                    onChange = onOffsetChange
                )
            }
        }
        if (state is LyricsUiState.Ready) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    if (translation is LyricsTranslationUiState.Ready) {
                        onClearTranslation()
                    } else {
                        onTranslate()
                    }
                }) {
                    Text(
                        text = when (translation) {
                            is LyricsTranslationUiState.Loading -> "Translating…"
                            is LyricsTranslationUiState.Ready -> "Original"
                            else -> "Translate"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(onClick = {
                    if (romanization is LyricsRomanizationUiState.Ready) {
                        onClearRomanization()
                    } else {
                        onRomanize()
                    }
                }) {
                    Text(
                        text = when (romanization) {
                            is LyricsRomanizationUiState.Loading -> "Romanizing…"
                            is LyricsRomanizationUiState.Ready -> "Original script"
                            else -> "Romanize"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        when (state) {
            LyricsUiState.Idle, LyricsUiState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.height(22.dp)
                    )
                }
            }
            is LyricsUiState.Unavailable -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glassSurface(RoundedCornerShape(18.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = state.reason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Lyrics come from public or licensed lyric providers only. Nothing is scraped.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onRetry) { Text("Try again") }
                }
            }
            is LyricsUiState.Ready -> {
                if (translation is LyricsTranslationUiState.Error) {
                    Text(
                        text = translation.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (romanization is LyricsRomanizationUiState.Error) {
                    Text(
                        text = romanization.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(8.dp))
                }
                val document = state.document
                if (document.hasTimestamps) {
                    SyncedLyrics(
                        document = document,
                        positionMs = positionMs,
                        translatedByLine = (translation as? LyricsTranslationUiState.Ready)
                            ?.byLine.orEmpty(),
                        romanizedByLine = (romanization as? LyricsRomanizationUiState.Ready)
                            ?.byLine.orEmpty()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                    ) {
                        item {
                            Text(
                                text = if (document.plainLyrics.isBlank()) {
                                    "This track is instrumental."
                                } else {
                                    document.plainLyrics
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                            val romanized = (romanization as? LyricsRomanizationUiState.Ready)?.plain
                            if (!romanized.isNullOrBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = romanized,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextTertiary
                                )
                            }
                            val translated = (translation as? LyricsTranslationUiState.Ready)?.plain
                            if (!translated.isNullOrBlank()) {
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = translated,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    document: LyricsDocument,
    positionMs: Long,
    translatedByLine: Map<Int, String> = emptyMap(),
    romanizedByLine: Map<Int, String> = emptyMap()
) {
    val listState = rememberLazyListState()
    val activeIndex = remember(positionMs, document.offsetMs) {
        document.activeIndex(positionMs)
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 240.dp, max = 440.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(document.lines) { index, line ->
            val active = index == activeIndex
            val translated = translatedByLine[index]
            val romanized = romanizedByLine[index]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (active) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                        } else {
                            androidx.compose.ui.graphics.Color.Transparent
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                val baseColor = when {
                    active -> MaterialTheme.colorScheme.primary
                    index < activeIndex -> TextTertiary
                    else -> TextSecondary
                }
                Text(
                    text = lyricText(
                        line = line,
                        active = active,
                        positionMs = positionMs,
                        document = document,
                        baseColor = baseColor
                    ),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = if (active) 19.sp else 15.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        lineHeight = if (active) 26.sp else 22.sp
                    ),
                    color = baseColor
                )
                if (!romanized.isNullOrBlank()) {
                    Text(
                        text = romanized,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = if (active) 13.sp else 12.sp
                        ),
                        color = if (active) TextSecondary else TextTertiary
                    )
                }
                if (!translated.isNullOrBlank()) {
                    Text(
                        text = translated,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = if (active) 15.sp else 13.sp
                        ),
                        color = if (active) TextPrimary else TextTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun lyricText(
    line: LyricLine,
    active: Boolean,
    positionMs: Long,
    document: LyricsDocument,
    baseColor: Color
): AnnotatedString {
    if (line.text.isBlank()) return AnnotatedString("♪")
    if (!active || !line.hasWordTiming) return AnnotatedString(line.text)

    val activeWord = document.activeWordIndex(line, positionMs)
    val sungColor = TextPrimary
    val upcoming = baseColor.copy(alpha = 0.55f)
    return buildAnnotatedString {
        line.words.forEachIndexed { wordIndex, word ->
            if (wordIndex > 0) append(' ')
            val wordColor = when {
                wordIndex < activeWord -> sungColor
                wordIndex == activeWord -> baseColor
                else -> upcoming
            }
            withStyle(SpanStyle(color = wordColor)) { append(word.text) }
        }
    }
}

@Composable
private fun OffsetControl(offsetMs: Long, onChange: (Long) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onChange(-500L) }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text("−0.5s", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }
        Text(
            text = String.format(java.util.Locale.US, "%+.1fs", offsetMs / 1000f),
            style = MaterialTheme.typography.labelMedium,
            color = TextTertiary
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onChange(500L) }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text("+0.5s", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }
    }
}
