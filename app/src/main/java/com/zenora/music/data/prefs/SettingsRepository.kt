package com.zenora.music.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.zenoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "zenora_settings")

enum class AccentChoice { BRASS, CYAN, VIOLET, BLUE, SILVER, ROSE, EMERALD }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** System-font families for the interface, mirroring Metrolist's font choice. */
enum class InterfaceFont { MODERN, SERIF, MONO, EXPRESSIVE }

/** Cover presentation on the now-playing screen, mirroring Metrolist/BitChord. */
enum class PlayerArtworkStyle { GLASS, VINYL, MINIMAL }

/** Per-network streaming ceiling, mirroring BitChord/Metrolist's data saver. */
enum class AudioQuality { DATA_SAVER, BALANCED, HIGH }

/** Third-party lyric translation engines. OFF keeps everything local. */
enum class TranslationProvider { OFF, DEEPL, OPENAI }

data class AppSettings(
    val accent: AccentChoice = AccentChoice.BRASS,
    val pureBlack: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicIslandEnabled: Boolean = false,
    val dynamicArtworkColor: Boolean = true,
    val interfaceFont: InterfaceFont = InterfaceFont.MODERN,
    val playerArtworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.GLASS,
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    val cropArtwork: Boolean = true,
    val keepScreenOn: Boolean = false,
    val scanOnStart: Boolean = true,
    val spotifyConnected: Boolean = false,
    val searchHistory: List<String> = emptyList(),
    val playbackSpeed: Float = 1f,
    val playbackPitch: Float = 1f,
    val skipSilence: Boolean = false,
    val pauseOnMute: Boolean = false,
    val skipOnError: Boolean = false,
    val autoRadio: Boolean = false,
    val translationProvider: TranslationProvider = TranslationProvider.OFF,
    val translationTargetLanguage: String = "",
    val translationModel: String = "gpt-4o-mini",
    val lastFmConnected: Boolean = false,
    val lastFmUsername: String = "",
    val listenBrainzConnected: Boolean = false,
    val listenBrainzUsername: String = "",
    val crossfadeSeconds: Int = 0,
    /** Albums cut without gaps should join dry instead of crossfading. */
    val crossfadeGapless: Boolean = true,
    val audioQualityWifi: AudioQuality = AudioQuality.BALANCED,
    val audioQualityMobile: AudioQuality = AudioQuality.DATA_SAVER,
    val blockExplicit: Boolean = false,
    val hideAiGenerated: Boolean = false,
    val familyFriendly: Boolean = false,
    val autoEqProfileName: String = "",
    val autoEqProfileText: String = ""
)

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val accent = stringPreferencesKey("accent")
        val pureBlack = booleanPreferencesKey("pure_black")
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicIsland = booleanPreferencesKey("dynamic_island")
        val dynamicArtworkColor = booleanPreferencesKey("dynamic_artwork_color")
        val interfaceFont = stringPreferencesKey("interface_font")
        val playerArtworkStyle = stringPreferencesKey("player_artwork_style")
        val reduceMotion = booleanPreferencesKey("reduce_motion")
        val reduceTransparency = booleanPreferencesKey("reduce_transparency")
        val cropArtwork = booleanPreferencesKey("crop_artwork")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
        val scanOnStart = booleanPreferencesKey("scan_on_start")
        val spotifyConnected = booleanPreferencesKey("spotify_connected")
        /** Ordered history. The old set key is read once and then removed. */
        val searchHistoryEncoded = stringPreferencesKey("search_history_encoded")
        val searchHistoryLegacy = stringSetPreferencesKey("search_history")
        val playbackSpeed = floatPreferencesKey("playback_speed")
        val playbackPitch = floatPreferencesKey("playback_pitch")
        val skipSilence = booleanPreferencesKey("skip_silence")
        val pauseOnMute = booleanPreferencesKey("pause_on_mute")
        val skipOnError = booleanPreferencesKey("skip_on_error")
        val autoRadio = booleanPreferencesKey("auto_radio")
        val translationProvider = stringPreferencesKey("translation_provider")
        val translationLanguage = stringPreferencesKey("translation_language")
        val translationModel = stringPreferencesKey("translation_model")
        val lastFmConnected = booleanPreferencesKey("lastfm_connected")
        val lastFmUsername = stringPreferencesKey("lastfm_username")
        val listenBrainzConnected = booleanPreferencesKey("listenbrainz_connected")
        val listenBrainzUsername = stringPreferencesKey("listenbrainz_username")
        val crossfadeSeconds = intPreferencesKey("crossfade_seconds")
    val crossfadeGapless = booleanPreferencesKey("crossfade_gapless")
        val audioQualityWifi = stringPreferencesKey("audio_quality_wifi")
        val audioQualityMobile = stringPreferencesKey("audio_quality_mobile")
        val blockExplicit = booleanPreferencesKey("block_explicit")
        val hideAiGenerated = booleanPreferencesKey("hide_ai_generated")
        val familyFriendly = booleanPreferencesKey("family_friendly")
        val autoEqName = stringPreferencesKey("autoeq_name")
        val autoEqText = stringPreferencesKey("autoeq_text")
    }

    val settings: Flow<AppSettings> = context.zenoraDataStore.data.map { prefs ->
        AppSettings(
            accent = runCatching {
                AccentChoice.valueOf(prefs[Keys.accent] ?: AccentChoice.BRASS.name)
            }.getOrDefault(AccentChoice.BRASS),
            pureBlack = prefs[Keys.pureBlack] ?: false,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.themeMode] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            dynamicIslandEnabled = prefs[Keys.dynamicIsland] ?: false,
            dynamicArtworkColor = prefs[Keys.dynamicArtworkColor] ?: true,
            interfaceFont = runCatching {
                InterfaceFont.valueOf(prefs[Keys.interfaceFont] ?: InterfaceFont.MODERN.name)
            }.getOrDefault(InterfaceFont.MODERN),
            playerArtworkStyle = runCatching {
                PlayerArtworkStyle.valueOf(
                    prefs[Keys.playerArtworkStyle] ?: PlayerArtworkStyle.GLASS.name
                )
            }.getOrDefault(PlayerArtworkStyle.GLASS),
            reduceMotion = prefs[Keys.reduceMotion] ?: false,
            reduceTransparency = prefs[Keys.reduceTransparency] ?: false,
            cropArtwork = prefs[Keys.cropArtwork] ?: true,
            keepScreenOn = prefs[Keys.keepScreenOn] ?: false,
            scanOnStart = prefs[Keys.scanOnStart] ?: true,
            spotifyConnected = prefs[Keys.spotifyConnected] ?: false,
            searchHistory = SearchHistory.decode(
                prefs[Keys.searchHistoryEncoded],
                prefs[Keys.searchHistoryLegacy]
            ),
            playbackSpeed = (prefs[Keys.playbackSpeed] ?: 1f).coerceIn(0.5f, 2f),
            playbackPitch = (prefs[Keys.playbackPitch] ?: 1f).coerceIn(0.85f, 1.15f),
            skipSilence = prefs[Keys.skipSilence] ?: false,
            pauseOnMute = prefs[Keys.pauseOnMute] ?: false,
            skipOnError = prefs[Keys.skipOnError] ?: false,
            autoRadio = prefs[Keys.autoRadio] ?: false,
            translationProvider = runCatching {
                TranslationProvider.valueOf(
                    prefs[Keys.translationProvider] ?: TranslationProvider.OFF.name
                )
            }.getOrDefault(TranslationProvider.OFF),
            translationTargetLanguage = prefs[Keys.translationLanguage].orEmpty(),
            translationModel = prefs[Keys.translationModel] ?: "gpt-4o-mini",
            lastFmConnected = prefs[Keys.lastFmConnected] ?: false,
            lastFmUsername = prefs[Keys.lastFmUsername].orEmpty(),
            listenBrainzConnected = prefs[Keys.listenBrainzConnected] ?: false,
            listenBrainzUsername = prefs[Keys.listenBrainzUsername].orEmpty(),
            crossfadeSeconds = (prefs[Keys.crossfadeSeconds] ?: 0).coerceIn(0, 12),
            crossfadeGapless = prefs[Keys.crossfadeGapless] ?: true,
            audioQualityWifi = runCatching {
                AudioQuality.valueOf(
                    prefs[Keys.audioQualityWifi] ?: AudioQuality.BALANCED.name
                )
            }.getOrDefault(AudioQuality.BALANCED),
            audioQualityMobile = runCatching {
                AudioQuality.valueOf(
                    prefs[Keys.audioQualityMobile] ?: AudioQuality.DATA_SAVER.name
                )
            }.getOrDefault(AudioQuality.DATA_SAVER),
            blockExplicit = prefs[Keys.blockExplicit] ?: false,
            hideAiGenerated = prefs[Keys.hideAiGenerated] ?: false,
            familyFriendly = prefs[Keys.familyFriendly] ?: false,
            autoEqProfileName = prefs[Keys.autoEqName].orEmpty(),
            autoEqProfileText = prefs[Keys.autoEqText].orEmpty()
        )
    }

    /** One-shot snapshot for non-UI consumers such as the scrobble manager. */
    suspend fun settingsSnapshot(): AppSettings = settings.first()

    suspend fun setAccent(value: AccentChoice) = edit { it[Keys.accent] = value.name }
    suspend fun setPureBlack(value: Boolean) = edit { it[Keys.pureBlack] = value }
    suspend fun setThemeMode(value: ThemeMode) = edit { it[Keys.themeMode] = value.name }
    suspend fun setDynamicIsland(value: Boolean) = edit { it[Keys.dynamicIsland] = value }
    suspend fun setDynamicArtworkColor(value: Boolean) =
        edit { it[Keys.dynamicArtworkColor] = value }

    suspend fun setInterfaceFont(value: InterfaceFont) =
        edit { it[Keys.interfaceFont] = value.name }

    suspend fun setPlayerArtworkStyle(value: PlayerArtworkStyle) =
        edit { it[Keys.playerArtworkStyle] = value.name }

    suspend fun setReduceMotion(value: Boolean) = edit { it[Keys.reduceMotion] = value }
    suspend fun setReduceTransparency(value: Boolean) =
        edit { it[Keys.reduceTransparency] = value }

    suspend fun setCropArtwork(value: Boolean) = edit { it[Keys.cropArtwork] = value }
    suspend fun setKeepScreenOn(value: Boolean) = edit { it[Keys.keepScreenOn] = value }
    suspend fun setScanOnStart(value: Boolean) = edit { it[Keys.scanOnStart] = value }
    suspend fun setSpotifyConnected(value: Boolean) = edit { it[Keys.spotifyConnected] = value }

    suspend fun setPlaybackSpeed(value: Float) =
        edit { it[Keys.playbackSpeed] = value.coerceIn(0.5f, 2f) }

    suspend fun setPlaybackPitch(value: Float) =
        edit { it[Keys.playbackPitch] = value.coerceIn(0.85f, 1.15f) }

    suspend fun setSkipSilence(value: Boolean) = edit { it[Keys.skipSilence] = value }
    suspend fun setPauseOnMute(value: Boolean) = edit { it[Keys.pauseOnMute] = value }
    suspend fun setSkipOnError(value: Boolean) = edit { it[Keys.skipOnError] = value }
    suspend fun setAutoRadio(value: Boolean) = edit { it[Keys.autoRadio] = value }

    suspend fun setTranslationProvider(value: TranslationProvider) =
        edit { it[Keys.translationProvider] = value.name }

    suspend fun setTranslationTargetLanguage(value: String) =
        edit { it[Keys.translationLanguage] = value.trim() }

    suspend fun setTranslationModel(value: String) =
        edit { it[Keys.translationModel] = value.trim().ifBlank { "gpt-4o-mini" } }

    suspend fun setLastFmAccount(connected: Boolean, username: String) = edit {
        it[Keys.lastFmConnected] = connected
        it[Keys.lastFmUsername] = username
    }

    suspend fun setListenBrainzAccount(connected: Boolean, username: String) = edit {
        it[Keys.listenBrainzConnected] = connected
        it[Keys.listenBrainzUsername] = username
    }

    suspend fun setCrossfadeSeconds(value: Int) =
        edit { it[Keys.crossfadeSeconds] = value.coerceIn(0, 12) }

    suspend fun setCrossfadeGapless(value: Boolean) =
        edit { it[Keys.crossfadeGapless] = value }

    suspend fun setAudioQualityWifi(value: AudioQuality) =
        edit { it[Keys.audioQualityWifi] = value.name }

    suspend fun setAudioQualityMobile(value: AudioQuality) =
        edit { it[Keys.audioQualityMobile] = value.name }

    suspend fun setBlockExplicit(value: Boolean) = edit { it[Keys.blockExplicit] = value }
    suspend fun setHideAiGenerated(value: Boolean) = edit { it[Keys.hideAiGenerated] = value }
    suspend fun setFamilyFriendly(value: Boolean) = edit { it[Keys.familyFriendly] = value }

    suspend fun setAutoEqProfile(name: String, text: String) = edit {
        it[Keys.autoEqName] = name.trim().ifBlank { "AutoEQ profile" }
        it[Keys.autoEqText] = text
    }

    suspend fun clearAutoEqProfile() = edit {
        it.remove(Keys.autoEqName)
        it.remove(Keys.autoEqText)
    }

    suspend fun addSearchTerm(term: String) {
        if (SearchHistory.add(emptyList(), term).isEmpty()) return
        edit { prefs ->
            val current = SearchHistory.decode(
                prefs[Keys.searchHistoryEncoded],
                prefs[Keys.searchHistoryLegacy]
            )
            prefs[Keys.searchHistoryEncoded] =
                SearchHistory.encode(SearchHistory.add(current, term))
            prefs.remove(Keys.searchHistoryLegacy)
        }
    }

    suspend fun clearSearchHistory() = edit {
        it.remove(Keys.searchHistoryEncoded)
        it.remove(Keys.searchHistoryLegacy)
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.zenoraDataStore.edit(block)
    }
}
