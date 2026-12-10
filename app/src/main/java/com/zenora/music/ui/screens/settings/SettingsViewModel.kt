package com.zenora.music.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.backup.BackupRepository
import com.zenora.music.data.audio.AutoEqProfile
import com.zenora.music.data.playlistimport.PlaylistImportRepository
import com.zenora.music.data.prefs.AccentChoice
import com.zenora.music.data.prefs.AppSettings
import com.zenora.music.data.prefs.AudioQuality
import com.zenora.music.data.prefs.InterfaceFont
import com.zenora.music.data.prefs.PlayerArtworkStyle
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.prefs.ThemeMode
import com.zenora.music.data.prefs.TranslationProvider
import com.zenora.music.data.auth.TokenStore
import com.zenora.music.data.scrobble.LastFmRepository
import com.zenora.music.data.scrobble.ListenBrainzClient
import com.zenora.music.data.remote.BackendCapabilities
import com.zenora.music.data.remote.IntegrationConfig
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.SpotifyRepository
import com.zenora.music.domain.ScanState
import com.zenora.music.util.hasAudioPermission
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val musicRepository: MusicRepository,
    private val spotifyRepository: SpotifyRepository,
    private val lastFmRepository: LastFmRepository,
    private val listenBrainzClient: ListenBrainzClient,
    private val backupRepository: BackupRepository,
    private val playlistImportRepository: PlaylistImportRepository,
    private val tokenStore: TokenStore,
    private val integrationConfig: IntegrationConfig,
    private val youTubeAccountManager: com.zenora.music.data.auth.YouTubeAccountManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val backendConfigured: Boolean = integrationConfig.isBackendConfigured

    private val _backendCapabilities = MutableStateFlow(BackendCapabilities())
    val backendCapabilities: StateFlow<BackendCapabilities> = _backendCapabilities.asStateFlow()

    private val _spotifyConfigured = MutableStateFlow(false)
    val spotifyConfigured: StateFlow<Boolean> = _spotifyConfigured.asStateFlow()

    private val _spotifyConnected = MutableStateFlow(spotifyRepository.isConnected())
    val spotifyConnected: StateFlow<Boolean> = _spotifyConnected.asStateFlow()

    private val _youTubeConnected = MutableStateFlow(youTubeAccountManager.isConnected)
    val youTubeConnected: StateFlow<Boolean> = _youTubeConnected.asStateFlow()

    private val _youTubeAccount = MutableStateFlow(youTubeAccountManager.accountName().orEmpty())
    val youTubeAccount: StateFlow<String> = _youTubeAccount.asStateFlow()

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _backupStatus = MutableStateFlow<String?>(null)
    val backupStatus: StateFlow<String?> = _backupStatus.asStateFlow()

    private val _playlistStatus = MutableStateFlow<String?>(null)
    val playlistStatus: StateFlow<String?> = _playlistStatus.asStateFlow()

    private val _autoEqStatus = MutableStateFlow<String?>(null)
    val autoEqStatus: StateFlow<String?> = _autoEqStatus.asStateFlow()

    val lastFmConfigured: Boolean = lastFmRepository.isConfigured()

    private val _lastFmConnected = MutableStateFlow(lastFmRepository.isConnected())
    val lastFmConnected: StateFlow<Boolean> = _lastFmConnected.asStateFlow()

    private val _lastFmUsername = MutableStateFlow(lastFmRepository.username())
    val lastFmUsername: StateFlow<String> = _lastFmUsername.asStateFlow()

    private val _listenBrainzConnected = MutableStateFlow(
        !tokenStore.readListenBrainzToken().isNullOrBlank()
    )
    val listenBrainzConnected: StateFlow<Boolean> = _listenBrainzConnected.asStateFlow()

    private val _listenBrainzUsername = MutableStateFlow(
        tokenStore.readListenBrainzUser().orEmpty()
    )
    val listenBrainzUsername: StateFlow<String> = _listenBrainzUsername.asStateFlow()

    private val _authUrl = MutableStateFlow<String?>(null)
    val authUrl: StateFlow<String?> = _authUrl.asStateFlow()

    private val _translationKeySet = MutableStateFlow(false)
    val translationKeySet: StateFlow<Boolean> = _translationKeySet.asStateFlow()

    init {
        viewModelScope.launch {
            _spotifyConfigured.value = integrationConfig.spotifyClientId().isNotBlank()
        }
        if (integrationConfig.isBackendConfigured) {
            viewModelScope.launch {
                val capabilities = integrationConfig.capabilities(refresh = true)
                _backendCapabilities.value = capabilities
                if (capabilities.translation && !_translationKeySet.value) {
                    _translationKeySet.value = true
                }
            }
        }
        // Follow the persisted provider instead of reading the initial default;
        // DataStore may not have emitted yet when the screen is first created.
        viewModelScope.launch {
            settingsRepository.settings.collect { current ->
                _translationKeySet.value =
                    hasTranslationKey(current.translationProvider) ||
                    _backendCapabilities.value.translation
            }
        }
    }

    private fun hasTranslationKey(provider: TranslationProvider): Boolean = when (provider) {
        TranslationProvider.OFF -> false
        TranslationProvider.DEEPL -> !tokenStore.readTranslationKey("DEEPL").isNullOrBlank()
        TranslationProvider.OPENAI -> !tokenStore.readTranslationKey("OPENAI").isNullOrBlank()
    }

    fun setAccent(value: AccentChoice) = launchSetting { settingsRepository.setAccent(value) }
    fun setPureBlack(value: Boolean) = launchSetting { settingsRepository.setPureBlack(value) }
    fun setThemeMode(value: ThemeMode) = launchSetting { settingsRepository.setThemeMode(value) }
    fun setDynamicIsland(value: Boolean) = launchSetting { settingsRepository.setDynamicIsland(value) }
    fun setDynamicArtworkColor(value: Boolean) =
        launchSetting { settingsRepository.setDynamicArtworkColor(value) }
    fun setInterfaceFont(value: InterfaceFont) =
        launchSetting { settingsRepository.setInterfaceFont(value) }
    fun setPlayerArtworkStyle(value: PlayerArtworkStyle) =
        launchSetting { settingsRepository.setPlayerArtworkStyle(value) }
    fun setReduceMotion(value: Boolean) =
        launchSetting { settingsRepository.setReduceMotion(value) }
    fun setReduceTransparency(value: Boolean) =
        launchSetting { settingsRepository.setReduceTransparency(value) }
    fun setCropArtwork(value: Boolean) =
        launchSetting { settingsRepository.setCropArtwork(value) }
    fun setKeepScreenOn(value: Boolean) =
        launchSetting { settingsRepository.setKeepScreenOn(value) }
    fun setScanOnStart(value: Boolean) = launchSetting { settingsRepository.setScanOnStart(value) }

    fun scanLibrary() {
        if (!context.hasAudioPermission()) {
            _message.value = "Storage permission is required to scan music."
            return
        }
        viewModelScope.launch {
            _scanState.value = ScanState.Scanning
            musicRepository.refreshLibrary()
                .onSuccess { _scanState.value = ScanState.Done(it) }
                .onFailure { _scanState.value = ScanState.Failed(it.message ?: "Scan failed") }
        }
    }

    fun connectSpotify() {
        viewModelScope.launch {
            spotifyRepository.connect()
                .onSuccess { _message.value = "Authorization opened in your browser." }
                .onFailure { _message.value = it.message ?: "Spotify connection failed" }
        }
    }

    fun importSpotify() {
        viewModelScope.launch {
            _message.value = "Importing Spotify library…"
            spotifyRepository.importLibrary()
                .onSuccess {
                    _spotifyConnected.value = true
                    _message.value = "Imported ${it.tracks} tracks from Spotify."
                }
                .onFailure { _message.value = it.message ?: "Spotify import failed" }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            spotifyRepository.disconnect()
            _spotifyConnected.value = false
            _message.value = "Spotify disconnected."
        }
    }

    fun refreshYouTubeAccount() {
        _youTubeConnected.value = youTubeAccountManager.isConnected
        _youTubeAccount.value = youTubeAccountManager.accountName().orEmpty()
    }

    fun disconnectYouTube() {
        youTubeAccountManager.signOut()
        refreshYouTubeAccount()
        _message.value = "YouTube Music signed out."
    }

    fun setPlaybackSpeed(value: Float) = launchSetting { settingsRepository.setPlaybackSpeed(value) }
    fun setPlaybackPitch(value: Float) = launchSetting { settingsRepository.setPlaybackPitch(value) }
    fun setSkipSilence(value: Boolean) = launchSetting { settingsRepository.setSkipSilence(value) }
    fun setPauseOnMute(value: Boolean) = launchSetting { settingsRepository.setPauseOnMute(value) }
    fun setSkipOnError(value: Boolean) = launchSetting { settingsRepository.setSkipOnError(value) }
    fun setAutoRadio(value: Boolean) = launchSetting { settingsRepository.setAutoRadio(value) }

    fun setCrossfadeSeconds(value: Int) =
        launchSetting { settingsRepository.setCrossfadeSeconds(value) }

    fun setCrossfadeGapless(value: Boolean) =
        launchSetting { settingsRepository.setCrossfadeGapless(value) }

    fun setAudioQualityWifi(value: AudioQuality) =
        launchSetting { settingsRepository.setAudioQualityWifi(value) }

    fun setAudioQualityMobile(value: AudioQuality) =
        launchSetting { settingsRepository.setAudioQualityMobile(value) }

    fun setBlockExplicit(value: Boolean) =
        launchSetting { settingsRepository.setBlockExplicit(value) }

    fun setHideAiGenerated(value: Boolean) =
        launchSetting { settingsRepository.setHideAiGenerated(value) }

    fun setFamilyFriendly(value: Boolean) =
        launchSetting { settingsRepository.setFamilyFriendly(value) }

    fun setTranslationProvider(value: TranslationProvider) {
        viewModelScope.launch {
            settingsRepository.setTranslationProvider(value)
            _translationKeySet.value = hasTranslationKey(value)
        }
    }

    fun setTranslationLanguage(value: String) =
        launchSetting { settingsRepository.setTranslationTargetLanguage(value) }

    fun setTranslationModel(value: String) =
        launchSetting { settingsRepository.setTranslationModel(value) }

    fun saveTranslationKey(value: String) {
        val provider = settings.value.translationProvider
        if (provider == TranslationProvider.OFF) {
            _message.value = "Choose a translation provider first."
            return
        }
        tokenStore.saveTranslationKey(provider.name, value)
        _translationKeySet.value = value.isNotBlank()
        _message.value = "Translation key saved on this device."
    }

    fun saveTranslationBaseUrl(value: String) {
        tokenStore.saveTranslationBaseUrl(value)
        _message.value = "Translation endpoint saved."
    }

    fun connectLastFm() {
        viewModelScope.launch {
            lastFmRepository.beginAuth()
                .onSuccess { _authUrl.value = it }
                .onFailure { _message.value = it.message ?: "Last.fm connection failed" }
        }
    }

    fun consumeAuthUrl() {
        _authUrl.value = null
    }

    fun disconnectLastFm() {
        viewModelScope.launch {
            lastFmRepository.disconnect()
            _lastFmConnected.value = false
            _lastFmUsername.value = ""
            _message.value = "Last.fm disconnected."
        }
    }

    fun refreshLastFm() {
        _lastFmConnected.value = lastFmRepository.isConnected()
        _lastFmUsername.value = lastFmRepository.username()
    }

    fun connectListenBrainz(token: String) {
        viewModelScope.launch {
            listenBrainzClient.validateToken(token)
                .onSuccess { user ->
                    tokenStore.saveListenBrainz(token, user)
                    settingsRepository.setListenBrainzAccount(true, user)
                    _listenBrainzConnected.value = true
                    _listenBrainzUsername.value = user
                    _message.value = "ListenBrainz connected as $user."
                }
                .onFailure { _message.value = it.message ?: "ListenBrainz connection failed" }
        }
    }

    fun disconnectListenBrainz() {
        viewModelScope.launch {
            tokenStore.clearListenBrainz()
            settingsRepository.setListenBrainzAccount(false, "")
            _listenBrainzConnected.value = false
            _listenBrainzUsername.value = ""
            _message.value = "ListenBrainz disconnected."
        }
    }

    fun refreshListenBrainz() {
        _listenBrainzConnected.value = !tokenStore.readListenBrainzToken().isNullOrBlank()
        _listenBrainzUsername.value = tokenStore.readListenBrainzUser().orEmpty()
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            settingsRepository.clearSearchHistory()
            _message.value = "Search history cleared."
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            _backupStatus.value = "Preparing backup…"
            val result = runCatching {
                val json = backupRepository.exportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Could not open the selected file.")
                }
            }
            _backupStatus.value = result.fold(
                onSuccess = { "Backup exported. Keep the file somewhere safe." },
                onFailure = { "Export failed: ${it.message ?: "unknown error"}" }
            )
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            _backupStatus.value = "Restoring backup…"
            val result = runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("Could not open the selected file.")
                }
                if (raw.length > MAX_BACKUP_CHARS) {
                    throw IllegalStateException("Backup file is too large.")
                }
                backupRepository.restoreJson(raw).getOrThrow()
            }
            _backupStatus.value = result.fold(
                onSuccess = { it.summary },
                onFailure = { "Restore failed: ${it.message ?: "unknown error"}" }
            )
            _spotifyConnected.value = spotifyRepository.isConnected()
        }
    }

    fun clearBackupStatus() {
        _backupStatus.value = null
    }

    fun importPlaylistFile(uri: Uri) {
        viewModelScope.launch {
            _playlistStatus.value = "Reading playlist…"
            val result = runCatching {
                val (displayName, content) = withContext(Dispatchers.IO) {
                    val name = runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                    }.getOrNull() ?: uri.lastPathSegment ?: "Imported playlist"
                    val text = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("Could not open the selected file.")
                    name to text
                }
                if (content.length > MAX_PLAYLIST_CHARS) {
                    throw IllegalStateException("Playlist file is too large.")
                }
                val name = displayName.substringBeforeLast('.').ifBlank { "Imported playlist" }
                playlistImportRepository.import(name, content).getOrThrow()
            }
            _playlistStatus.value = result.fold(
                onSuccess = { it.summary },
                onFailure = { "Import failed: ${it.message ?: "unknown error"}" }
            )
        }
    }

    fun clearPlaylistStatus() {
        _playlistStatus.value = null
    }

    fun importAutoEqFile(uri: Uri) {
        viewModelScope.launch {
            _autoEqStatus.value = "Reading AutoEQ profile…"
            val result = runCatching {
                val (name, text) = withContext(Dispatchers.IO) {
                    val displayName = runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                    }.getOrNull() ?: uri.lastPathSegment ?: "AutoEQ profile"
                    val content = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(Charsets.UTF_8)
                    } ?: throw IllegalStateException("Could not open the selected file.")
                    displayName.substringBeforeLast('.').ifBlank { "AutoEQ profile" } to content
                }
                if (text.length > MAX_AUTOEQ_CHARS) {
                    throw IllegalStateException("AutoEQ file is too large.")
                }
                val profile = AutoEqProfile.parse(text, name)
                if (!AutoEqProfile.isUsable(profile)) {
                    throw IllegalStateException(
                        "No supported filters found. Use an AutoEQ ParametricEQ.txt file."
                    )
                }
                settingsRepository.setAutoEqProfile(profile.name, text)
                "Applied ${profile.name}: ${profile.filters.count { it.type != com.zenora.music.data.audio.AutoEqFilterType.UNSUPPORTED }} filters, preamp ${profile.preampDb} dB"
            }
            _autoEqStatus.value = result.fold(
                onSuccess = { it },
                onFailure = { "AutoEQ import failed: ${it.message ?: "unknown error"}" }
            )
        }
    }

    fun clearAutoEqProfile() {
        viewModelScope.launch {
            settingsRepository.clearAutoEqProfile()
            _autoEqStatus.value = "AutoEQ profile removed"
        }
    }

    fun clearAutoEqStatus() {
        _autoEqStatus.value = null
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun launchSetting(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        const val MAX_BACKUP_CHARS = 32 * 1024 * 1024
        const val MAX_PLAYLIST_CHARS = 8 * 1024 * 1024
        const val MAX_AUTOEQ_CHARS = 256 * 1024
    }
}
