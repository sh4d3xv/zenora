package com.zenora.music.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.BuildConfig
import com.zenora.music.data.prefs.AccentChoice
import com.zenora.music.data.prefs.AudioQuality
import com.zenora.music.data.prefs.InterfaceFont
import com.zenora.music.data.prefs.PlayerArtworkStyle
import com.zenora.music.data.prefs.ThemeMode
import com.zenora.music.data.prefs.TranslationProvider
import com.zenora.music.domain.ScanState
import com.zenora.music.ui.components.GlassCard
import com.zenora.music.ui.components.SectionHeader
import com.zenora.music.ui.components.ZenoraButton
import com.zenora.music.ui.components.ZenoraTopBar
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary
import com.zenora.music.ui.theme.accentFor

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenYouTubeLogin: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val spotifyConfigured by viewModel.spotifyConfigured.collectAsStateWithLifecycle()
    val spotifyConnected by viewModel.spotifyConnected.collectAsStateWithLifecycle()
    val youTubeConnected by viewModel.youTubeConnected.collectAsStateWithLifecycle()
    val youTubeAccount by viewModel.youTubeAccount.collectAsStateWithLifecycle()
    val lastFmConnected by viewModel.lastFmConnected.collectAsStateWithLifecycle()
    val lastFmUsername by viewModel.lastFmUsername.collectAsStateWithLifecycle()
    val listenBrainzConnected by viewModel.listenBrainzConnected.collectAsStateWithLifecycle()
    val listenBrainzUsername by viewModel.listenBrainzUsername.collectAsStateWithLifecycle()
    val authUrl by viewModel.authUrl.collectAsStateWithLifecycle()
    val translationKeySet by viewModel.translationKeySet.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val playlistStatus by viewModel.playlistStatus.collectAsStateWithLifecycle()
    val autoEqStatus by viewModel.autoEqStatus.collectAsStateWithLifecycle()
    val backendCapabilities by viewModel.backendCapabilities.collectAsStateWithLifecycle()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportBackup) }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::restoreBackup) }
    val importPlaylistLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importPlaylistFile) }
    val importAutoEqLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importAutoEqFile) }

    var translationKeyDraft by remember { mutableStateOf("") }
    var translationBaseDraft by remember { mutableStateOf("") }
    var listenBrainzTokenDraft by remember { mutableStateOf("") }
    var languageDraft by remember(settings.translationTargetLanguage) {
        mutableStateOf(settings.translationTargetLanguage)
    }
    var modelDraft by remember(settings.translationModel) {
        mutableStateOf(settings.translationModel)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshLastFm()
        viewModel.refreshListenBrainz()
        viewModel.refreshYouTubeAccount()
    }

    LaunchedEffect(authUrl) {
        val url = authUrl ?: return@LaunchedEffect
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "No browser available.", Toast.LENGTH_LONG).show()
        }
        viewModel.consumeAuthUrl()
    }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        viewModel.clearMessage()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        ZenoraTopBar(
            title = "Settings",
            subtitle = "Playback, appearance, connections",
            onBack = onBack
        )
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { SectionHeader(title = "Appearance") }
            item {
                GlassCard {
                    Column {
                        Text(
                            "Theme",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                ThemeChip(
                                    label = when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    },
                                    selected = settings.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) }
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Accent",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            AccentChoice.entries.forEach { choice ->
                                val name = when (choice) {
                                    AccentChoice.BRASS -> "Brass"
                                    AccentChoice.CYAN -> "Cyan"
                                    AccentChoice.VIOLET -> "Violet"
                                    AccentChoice.BLUE -> "Blue"
                                    AccentChoice.SILVER -> "Silver"
                                    AccentChoice.ROSE -> "Rose"
                                    AccentChoice.EMERALD -> "Emerald"
                                }
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .selectable(
                                            selected = settings.accent == choice,
                                            role = Role.RadioButton,
                                            onClick = { viewModel.setAccent(choice) }
                                        )
                                        .semantics { contentDescription = "$name accent" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(accentFor(choice))
                                            .then(
                                                if (settings.accent == choice) {
                                                    Modifier.border(
                                                        2.dp,
                                                        MaterialTheme.colorScheme.onBackground,
                                                        CircleShape
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Interface font",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InterfaceFont.entries.forEach { font ->
                                ThemeChip(
                                    label = when (font) {
                                        InterfaceFont.MODERN -> "Modern"
                                        InterfaceFont.SERIF -> "Serif"
                                        InterfaceFont.MONO -> "Mono"
                                        InterfaceFont.EXPRESSIVE -> "Expressive"
                                    },
                                    selected = settings.interfaceFont == font,
                                    onClick = { viewModel.setInterfaceFont(font) }
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Player cover",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlayerArtworkStyle.entries.forEach { style ->
                                ThemeChip(
                                    label = when (style) {
                                        PlayerArtworkStyle.GLASS -> "Glass"
                                        PlayerArtworkStyle.VINYL -> "Vinyl"
                                        PlayerArtworkStyle.MINIMAL -> "Minimal"
                                    },
                                    selected = settings.playerArtworkStyle == style,
                                    onClick = { viewModel.setPlayerArtworkStyle(style) }
                                )
                            }
                        }

                        if (settings.themeMode != ThemeMode.LIGHT) {
                            Spacer(Modifier.height(10.dp))
                            SettingSwitch(
                                title = "Pure black",
                                subtitle = "Use #000000 for OLED screens",
                                checked = settings.pureBlack,
                                onChange = viewModel::setPureBlack
                            )
                        }
                        SettingSwitch(
                            title = "Now-playing island",
                            subtitle = "Show the expandable pill below the status bar",
                            checked = settings.dynamicIslandEnabled,
                            onChange = viewModel::setDynamicIsland
                        )
                        SettingSwitch(
                            title = "Dynamic artwork colours",
                            subtitle = "Tint the glass backdrop from the current cover",
                            checked = settings.dynamicArtworkColor,
                            onChange = viewModel::setDynamicArtworkColor
                        )
                        SettingSwitch(
                            title = "Reduce motion",
                            subtitle = "Stop the aurora drift and vinyl spin",
                            checked = settings.reduceMotion,
                            onChange = viewModel::setReduceMotion
                        )
                        SettingSwitch(
                            title = "Reduce transparency",
                            subtitle = "Near-opaque panels for higher contrast",
                            checked = settings.reduceTransparency,
                            onChange = viewModel::setReduceTransparency
                        )
                        SettingSwitch(
                            title = "Crop album art",
                            subtitle = "Fill the frame instead of letterboxing the cover",
                            checked = settings.cropArtwork,
                            onChange = viewModel::setCropArtwork
                        )
                    }
                }
            }

            item { SectionHeader(title = "Connections") }
            item {
                GlassCard {
                    Column {
                        Text(
                            "Spotify",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = when {
                                spotifyConnected -> "Connected. Library import available"
                                spotifyConfigured -> "Ready to connect"
                                else -> "Not configured in this build"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(10.dp))
                        if (spotifyConfigured) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!spotifyConnected) {
                                    ZenoraButton(label = "Connect", onClick = viewModel::connectSpotify)
                                } else {
                                    ZenoraButton(
                                        label = "Import library",
                                        onClick = viewModel::importSpotify
                                    )
                                    ZenoraButton(
                                        label = "Disconnect",
                                        onClick = viewModel::disconnectSpotify,
                                        filled = false
                                    )
                                }
                            }
                        } else {
                            Text(
                                "The app owner adds the Spotify Client ID once. " +
                                    "Users never paste credentials.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Text(
                            "YouTube Music",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = when {
                                youTubeConnected && youTubeAccount.isNotBlank() ->
                                    "Connected as $youTubeAccount. Recommendations and account shelves follow this profile"
                                youTubeConnected ->
                                    "Connected. Recommendations follow your YouTube profile"
                                else ->
                                    "Sign in with your Google account for personalised home, " +
                                        "subscriptions and liked songs. No API key needed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (youTubeConnected) {
                                ZenoraButton(
                                    label = "Sign out",
                                    onClick = viewModel::disconnectYouTube,
                                    filled = false
                                )
                            } else {
                                ZenoraButton(
                                    label = "Sign in",
                                    onClick = onOpenYouTubeLogin
                                )
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Last.fm",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = when {
                                lastFmConnected -> "Connected as $lastFmUsername. Scrobbling is on"
                                viewModel.lastFmConfigured -> "Ready to connect. Scrobbles your plays"
                                else -> "Not configured in this build (missing API key)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(10.dp))
                        if (viewModel.lastFmConfigured) {
                            if (!lastFmConnected) {
                                ZenoraButton(label = "Connect Last.fm", onClick = viewModel::connectLastFm)
                            } else {
                                ZenoraButton(
                                    label = "Disconnect",
                                    onClick = viewModel::disconnectLastFm,
                                    filled = false
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))
                        Text(
                            "ListenBrainz",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (listenBrainzConnected) {
                                "Connected as $listenBrainzUsername. Listens are submitted"
                            } else {
                                "Open source listening history. Paste your user token"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(10.dp))
                        if (!listenBrainzConnected) {
                            OutlinedTextField(
                                value = listenBrainzTokenDraft,
                                onValueChange = { listenBrainzTokenDraft = it },
                                label = { Text("ListenBrainz user token") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            ZenoraButton(
                                label = "Connect ListenBrainz",
                                onClick = {
                                    viewModel.connectListenBrainz(listenBrainzTokenDraft)
                                    listenBrainzTokenDraft = ""
                                }
                            )
                        } else {
                            ZenoraButton(
                                label = "Disconnect",
                                onClick = viewModel::disconnectListenBrainz,
                                filled = false
                            )
                        }

                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Backend",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (viewModel.backendConfigured) {
                                buildString {
                                    if (backendCapabilities.reachable) {
                                        append("Reachable.")
                                        val services = buildList {
                                            if (backendCapabilities.lastFm) add("Last.fm sign-in")
                                            if (backendCapabilities.translation) add("lyrics translation")
                                            if (backendCapabilities.recognition) add("song recognition")
                                        }
                                        if (services.isEmpty()) {
                                            append(" No optional service is enabled on the server.")
                                        } else {
                                            append(" Server-side: ")
                                            append(services.joinToString(", "))
                                            append(".")
                                        }
                                    } else {
                                        append("Configured but unreachable right now. Direct public endpoints still work.")
                                    }
                                }
                            } else {
                                "Not configured. The app uses direct public endpoints"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                }
            }

            item { SectionHeader(title = "Playback") }
            item {
                GlassCard {
                    Column {
                        Text(
                            "Speed",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                                ThemeChip(
                                    label = if (speed == 1f) "1×" else "${speed}×",
                                    selected = kotlin.math.abs(settings.playbackSpeed - speed) < 0.01f,
                                    onClick = { viewModel.setPlaybackSpeed(speed) }
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Pitch",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.9f, 1f, 1.1f).forEach { pitch ->
                                ThemeChip(
                                    label = if (pitch == 1f) "Normal" else "${pitch}×",
                                    selected = kotlin.math.abs(settings.playbackPitch - pitch) < 0.01f,
                                    onClick = { viewModel.setPlaybackPitch(pitch) }
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Crossfade",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            "Fades the end of one track into the next",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 3, 6, 9, 12).forEach { seconds ->
                                ThemeChip(
                                    label = if (seconds == 0) "Off" else "${seconds}s",
                                    selected = settings.crossfadeSeconds == seconds,
                                    onClick = { viewModel.setCrossfadeSeconds(seconds) }
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        SettingSwitch(
                            title = "Skip crossfade on gapless albums",
                            subtitle = "Keep the intended silent joins on albums cut without gaps",
                            checked = settings.crossfadeGapless,
                            onChange = viewModel::setCrossfadeGapless
                        )

                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Streaming quality",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Wi-Fi",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioQuality.entries.forEach { quality ->
                                ThemeChip(
                                    label = qualityLabel(quality),
                                    selected = settings.audioQualityWifi == quality,
                                    onClick = { viewModel.setAudioQualityWifi(quality) }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Mobile data",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioQuality.entries.forEach { quality ->
                                ThemeChip(
                                    label = qualityLabel(quality),
                                    selected = settings.audioQualityMobile == quality,
                                    onClick = { viewModel.setAudioQualityMobile(quality) }
                                )
                            }
                        }

                        SettingSwitch(
                            title = "Skip silence",
                            subtitle = "Jump over silent gaps in local files",
                            checked = settings.skipSilence,
                            onChange = viewModel::setSkipSilence
                        )
                        SettingSwitch(
                            title = "Pause on mute",
                            subtitle = "Pause when the media stream is muted and resume when it returns",
                            checked = settings.pauseOnMute,
                            onChange = viewModel::setPauseOnMute
                        )
                        SettingSwitch(
                            title = "Skip to next on error",
                            subtitle = "Continue the queue when a track cannot be played",
                            checked = settings.skipOnError,
                            onChange = viewModel::setSkipOnError
                        )
                        SettingSwitch(
                            title = "Keep screen on",
                            subtitle = "Leave the display awake while the player is open",
                            checked = settings.keepScreenOn,
                            onChange = viewModel::setKeepScreenOn
                        )
                        SettingSwitch(
                            title = "Auto radio",
                            subtitle = "When the queue ends, add local tracks by the same artist or genre",
                            checked = settings.autoRadio,
                            onChange = viewModel::setAutoRadio
                        )
                    }
                }
            }

            item { SectionHeader(title = "Content filters") }
            item {
                GlassCard {
                    Column {
                        Text(
                            "Applied to search, charts and editorial shelves. The local library " +
                                "and playlists you import yourself are never filtered.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        SettingSwitch(
                            title = "Block explicit tracks",
                            subtitle = "Hide catalogue items flagged explicit",
                            checked = settings.blockExplicit,
                            onChange = viewModel::setBlockExplicit
                        )
                        SettingSwitch(
                            title = "Hide AI-generated",
                            subtitle = "Filter titles and subtitles that announce AI generation",
                            checked = settings.hideAiGenerated,
                            onChange = viewModel::setHideAiGenerated
                        )
                        SettingSwitch(
                            title = "Family friendly",
                            subtitle = "Also hide explicit and AI-marked results",
                            checked = settings.familyFriendly,
                            onChange = viewModel::setFamilyFriendly
                        )
                    }
                }
            }

            item { SectionHeader(title = "Lyrics translation") }
            item {
                GlassCard {
                    Column {
                        Text(
                            "Translate lyrics on demand. Off by default; keys stay encrypted on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TranslationProvider.entries.forEach { provider ->
                                ThemeChip(
                                    label = when (provider) {
                                        TranslationProvider.OFF -> "Off"
                                        TranslationProvider.DEEPL -> "DeepL"
                                        TranslationProvider.OPENAI -> "OpenAI"
                                    },
                                    selected = settings.translationProvider == provider,
                                    onClick = { viewModel.setTranslationProvider(provider) }
                                )
                            }
                        }
                        if (settings.translationProvider != TranslationProvider.OFF) {
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = languageDraft,
                                onValueChange = { languageDraft = it },
                                label = { Text("Target language (e.g. Indonesian)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            if (settings.translationProvider == TranslationProvider.OPENAI) {
                                OutlinedTextField(
                                    value = modelDraft,
                                    onValueChange = { modelDraft = it },
                                    label = { Text("Model") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = translationBaseDraft,
                                    onValueChange = { translationBaseDraft = it },
                                    label = { Text("Base URL (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                            OutlinedTextField(
                                value = translationKeyDraft,
                                onValueChange = { translationKeyDraft = it },
                                label = {
                                    Text(
                                        if (translationKeySet) "API key (saved)"
                                        else "API key"
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ZenoraButton(
                                    label = "Save language",
                                    onClick = { viewModel.setTranslationLanguage(languageDraft) }
                                )
                                ZenoraButton(
                                    label = "Save key",
                                    onClick = {
                                        viewModel.saveTranslationKey(translationKeyDraft)
                                        translationKeyDraft = ""
                                    },
                                    filled = false
                                )
                            }
                            if (settings.translationProvider == TranslationProvider.OPENAI) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ZenoraButton(
                                        label = "Save model",
                                        onClick = { viewModel.setTranslationModel(modelDraft) }
                                    )
                                    ZenoraButton(
                                        label = "Save URL",
                                        onClick = {
                                            viewModel.saveTranslationBaseUrl(translationBaseDraft)
                                        },
                                        filled = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = "Library") }
            item {
                GlassCard {
                    Column {
                        SettingSwitch(
                            title = "Scan on launch",
                            subtitle = "Refresh local files when the app opens",
                            checked = settings.scanOnStart,
                            onChange = viewModel::setScanOnStart
                        )
                        Spacer(Modifier.height(10.dp))
                        ZenoraButton(label = "Scan library now", onClick = viewModel::scanLibrary)
                        when (val state = scanState) {
                            is ScanState.Scanning -> SettingStatus("Scanning…")
                            is ScanState.Done -> SettingStatus("Added ${state.count} tracks")
                            is ScanState.Failed -> SettingStatus(state.message, isError = true)
                            ScanState.Idle -> Unit
                        }
                        Spacer(Modifier.height(12.dp))
                        ZenoraButton(
                            label = "Import playlist (M3U/CSV/JSON)",
                            onClick = {
                                importPlaylistLauncher.launch(
                                    arrayOf(
                                        "audio/x-mpegurl",
                                        "audio/mpegurl",
                                        "text/csv",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            filled = false
                        )
                        playlistStatus?.let { SettingStatus(it) }
                        Spacer(Modifier.height(12.dp))
                        ZenoraButton(
                            label = "Import AutoEQ profile (.txt)",
                            onClick = {
                                importAutoEqLauncher.launch(
                                    arrayOf("text/plain", "application/octet-stream", "*/*")
                                )
                            },
                            filled = false
                        )
                        if (settings.autoEqProfileName.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            ZenoraButton(
                                label = "Remove AutoEQ: ${settings.autoEqProfileName}",
                                onClick = viewModel::clearAutoEqProfile,
                                filled = false
                            )
                        }
                        autoEqStatus?.let { SettingStatus(it) }
                    }
                }
            }

            item { SectionHeader(title = "Backup & restore") }
            item {
                GlassCard {
                    Column {
                        Text(
                            "Library, favorites, history, playlists and settings are " +
                                "exported as a plain JSON file. API keys and tokens are never included.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        ZenoraButton(
                            label = "Export backup",
                            onClick = { exportBackupLauncher.launch("zenora-backup.json") }
                        )
                        Spacer(Modifier.height(10.dp))
                        ZenoraButton(
                            label = "Restore backup",
                            onClick = {
                                restoreBackupLauncher.launch(
                                    arrayOf("application/json", "text/plain", "*/*")
                                )
                            },
                            filled = false
                        )
                        backupStatus?.let { status ->
                            Spacer(Modifier.height(8.dp))
                            SettingStatus(status)
                        }
                    }
                }
            }

            item { SectionHeader(title = "Privacy") }
            item {
                GlassCard {
                    Column {
                        SettingSwitch(
                            title = "Clear search history",
                            subtitle = "Remove the recent searches stored on this device",
                            checked = false,
                            onChange = { viewModel.clearSearchHistory() }
                        )
                        Text(
                            "ZENORA stores your library, playlists and lyrics cache on this device. " +
                                "No account is required for local playback.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    }
                }
            }

            item { SectionHeader(title = "About") }
            item {
                GlassCard {
                    Column {
                        Text(
                            "ZENORA ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            "Music without limits, built by AK0NG",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Local-first player. Spotify and YouTube Music integrations are " +
                                "unofficial providers isolated behind replaceable modules.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

private fun qualityLabel(quality: AudioQuality): String = when (quality) {
    AudioQuality.DATA_SAVER -> "Saver"
    AudioQuality.BALANCED -> "Balanced"
    AudioQuality.HIGH -> "High"
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                TextSecondary
            }
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingStatus(text: String, isError: Boolean = false) {
    Spacer(Modifier.height(8.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) MaterialTheme.colorScheme.error else TextSecondary
    )
}
