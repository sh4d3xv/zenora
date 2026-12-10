package com.zenora.music.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.zenora.music.ui.components.DockDestination
import com.zenora.music.ui.components.LiquidBackdrop
import com.zenora.music.ui.components.LiquidDock
import com.zenora.music.ui.components.LocalTrackActions
import com.zenora.music.ui.components.MiniPlayer
import com.zenora.music.ui.components.NowPlayingIsland
import com.zenora.music.ui.components.TrackActionsHost
import com.zenora.music.ui.components.rememberArtworkAccent
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.ui.screens.detail.AlbumDetailScreen
import com.zenora.music.ui.screens.detail.ArtistDetailScreen
import com.zenora.music.ui.screens.detail.GenreDetailScreen
import com.zenora.music.ui.screens.detail.PlaylistDetailScreen
import com.zenora.music.ui.screens.discover.DiscoverScreen
import com.zenora.music.ui.screens.home.HomeScreen
import com.zenora.music.ui.screens.library.LibraryScreen
import com.zenora.music.ui.screens.player.PlayerScreen
import com.zenora.music.ui.screens.player.PlayerViewModel
import com.zenora.music.ui.screens.profile.ProfileScreen
import com.zenora.music.ui.screens.replay.ReplayScreen
import com.zenora.music.ui.screens.history.HistoryScreen
import com.zenora.music.ui.screens.search.SearchScreen
import com.zenora.music.ui.screens.settings.SettingsScreen
import com.zenora.music.ui.screens.settings.SettingsViewModel
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.ZenoraTheme

object Routes {
    const val MAIN = "main"
    const val PLAYER = "player"
    const val SETTINGS = "settings"
    const val REPLAY = "replay"
    const val PLAYLIST = "playlist/{playlistId}"
    const val ALBUM = "album/{album}"
    const val ARTIST = "artist/{artist}"
    const val GENRE = "genre/{genre}"
    const val YOUTUBE_LOGIN = "youtube-login"

    fun playlist(id: Long) = "playlist/$id"
    fun album(name: String) = "album/${Uri.encode(name)}"
    fun artist(name: String) = "artist/${Uri.encode(name)}"
    fun genre(name: String) = "genre/${Uri.encode(name)}"
}

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val tabs = listOf(
    Tab("home", "Home", Icons.Rounded.Home),
    Tab("discover", "Discover", Icons.Rounded.Explore),
    Tab("search", "Search", Icons.Rounded.Search),
    Tab("library", "Library", Icons.Rounded.LibraryMusic),
    Tab("profile", "Profile", Icons.Rounded.Person)
)

@Composable
fun ZenoraRoot() {
    val rootNav = rememberNavController()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()

    ZenoraTheme(
        accentChoice = settings.accent,
        pureBlack = settings.pureBlack,
        themeMode = settings.themeMode,
        interfaceFont = settings.interfaceFont,
        reduceTransparency = settings.reduceTransparency,
        cropArtwork = settings.cropArtwork
    ) {
        val actionTrack = remember { mutableStateOf<com.zenora.music.domain.model.Track?>(null) }
        CompositionLocalProvider(
            LocalTrackActions provides { track -> actionTrack.value = track }
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            NavHost(navController = rootNav, startDestination = Routes.MAIN) {
                composable(Routes.MAIN) {
                    MainShell(
                        islandEnabled = settings.dynamicIslandEnabled,
                        dynamicArtworkColor = settings.dynamicArtworkColor,
                        reduceMotion = settings.reduceMotion,
                        onOpenPlayer = { rootNav.navigate(Routes.PLAYER) },
                        onOpenSettings = { rootNav.navigate(Routes.SETTINGS) },
                        onOpenReplay = { rootNav.navigate(Routes.REPLAY) },
                        onAlbumClick = { rootNav.navigate(Routes.album(it)) },
                        onArtistClick = { rootNav.navigate(Routes.artist(it)) },
                        onGenreClick = { rootNav.navigate(Routes.genre(it)) },
                        onPlaylistClick = { rootNav.navigate(Routes.playlist(it)) }
                    )
                }
                composable(Routes.PLAYER) {
                    PlayerScreen(
                        onBack = { rootNav.popBackStack() },
                        dynamicArtworkColor = settings.dynamicArtworkColor,
                        artworkStyle = settings.playerArtworkStyle,
                        reduceMotion = settings.reduceMotion,
                        keepScreenOn = settings.keepScreenOn
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onBack = { rootNav.popBackStack() },
                        onOpenYouTubeLogin = { rootNav.navigate(Routes.YOUTUBE_LOGIN) }
                    )
                }
                composable(Routes.YOUTUBE_LOGIN) {
                    com.zenora.music.ui.screens.auth.YouTubeLoginScreen(
                        onBack = { rootNav.popBackStack() },
                        onSignedIn = { rootNav.popBackStack() }
                    )
                }
                composable(Routes.REPLAY) {
                    ReplayScreen(onBack = { rootNav.popBackStack() })
                }
                composable(
                    route = Routes.PLAYLIST,
                    arguments = listOf(navArgument("playlistId") { type = NavType.LongType })
                ) {
                    PlaylistDetailScreen(
                        onBack = { rootNav.popBackStack() },
                        onPlayTrack = { _, _ -> }
                    )
                }
                composable(
                    route = Routes.ALBUM,
                    arguments = listOf(navArgument("album") { type = NavType.StringType })
                ) {
                    AlbumDetailScreen(onBack = { rootNav.popBackStack() })
                }
                composable(
                    route = Routes.ARTIST,
                    arguments = listOf(navArgument("artist") { type = NavType.StringType })
                ) {
                    ArtistDetailScreen(onBack = { rootNav.popBackStack() })
                }
                composable(
                    route = Routes.GENRE,
                    arguments = listOf(navArgument("genre") { type = NavType.StringType })
                ) {
                    GenreDetailScreen(onBack = { rootNav.popBackStack() })
                }
            }

            TrackActionsHost(
                track = actionTrack.value,
                onDismiss = { actionTrack.value = null },
                onAlbumClick = { rootNav.navigate(Routes.album(it)) },
                onArtistClick = { rootNav.navigate(Routes.artist(it)) }
            )
        }
        }
    }
}

@Composable
private fun MainShell(
    islandEnabled: Boolean,
    dynamicArtworkColor: Boolean,
    reduceMotion: Boolean,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReplay: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onGenreClick: (String) -> Unit,
    onPlaylistClick: (Long) -> Unit
) {
    val tabNav = rememberNavController()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
    val backStackEntry by tabNav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // The floating island is an overlay, so the scrollable content must start
    // below it instead of rendering underneath the pill.
    val islandVisible = islandEnabled && playerState.current != null

    val play: (List<com.zenora.music.domain.model.Track>, Int) -> Unit = { tracks, index ->
        playerViewModel.playQueue(tracks, index)
        onOpenPlayer()
    }
    val playRemote: (List<YtItem>, Int) -> Unit = { items, index ->
        playerViewModel.playRemote(items, index)
        onOpenPlayer()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Everything floats above a live aurora, so translucent panels have
        // something to refract instead of reading as flat grey.
        val backdropAccent = rememberArtworkAccent(
            artwork = playerState.current?.artworkUri.takeIf { dynamicArtworkColor },
            fallback = MaterialTheme.colorScheme.primary
        )
        LiquidBackdrop(
            artwork = playerState.current?.artworkUri,
            intensity = if (playerState.current != null) 0.85f else 0.6f,
            accent = backdropAccent,
            animate = !reduceMotion
        )

        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // One piece of playback chrome at a time: the opt-in
                    // island replaces the shelf instead of sitting on top of
                    // it.
                    if (playerState.current != null && !islandVisible) {
                        MiniPlayer(
                            state = playerState,
                            onOpen = onOpenPlayer,
                            onToggle = playerViewModel::togglePlayPause,
                            onNext = playerViewModel::next
                        )
                    }
                    LiquidDock(
                        destinations = tabs.map {
                            DockDestination(route = it.route, label = it.label, icon = it.icon)
                        },
                        currentRoute = currentRoute,
                        onSelect = { route ->
                            if (currentRoute != route) {
                                tabNav.navigate(route) {
                                    popUpTo(tabNav.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    )
                }
            }
        ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            NavHost(
                navController = tabNav,
                startDestination = "home",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (islandVisible) 64.dp else 0.dp)
            ) {
                composable("home") {
                    HomeScreen(
                        onOpenSettings = onOpenSettings,
                        onOpenPlayer = onOpenPlayer,
                        onOpenLibrary = {
                            tabNav.navigate("library") {
                                popUpTo(tabNav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onPlay = play,
                        onPlayRemote = playRemote,
                        onAlbumClick = onAlbumClick,
                        onPlaylistClick = onPlaylistClick,
                        onArtistClick = onArtistClick
                    )
                }
                composable("discover") {
                    DiscoverScreen(
                        onPlay = play,
                        onPlayRemote = playRemote,
                        onAlbumClick = onAlbumClick,
                        onArtistClick = onArtistClick,
                        onPlaylistClick = onPlaylistClick,
                        onGenreClick = onGenreClick,
                        onOpenSettings = onOpenSettings
                    )
                }
                composable("search") {
                    SearchScreen(
                        onPlay = play,
                        onPlayRemote = playRemote,
                        onAlbumClick = onAlbumClick,
                        onArtistClick = onArtistClick,
                        onPlaylistClick = onPlaylistClick
                    )
                }
                composable("library") {
                    LibraryScreen(
                        onOpenPlayer = onOpenPlayer,
                        onPlay = play,
                        onAlbumClick = onAlbumClick,
                        onArtistClick = onArtistClick,
                        onPlaylistClick = onPlaylistClick
                    )
                }
                composable("profile") {
                    ProfileScreen(
                        onOpenSettings = onOpenSettings,
                        onOpenReplay = onOpenReplay,
                        onOpenHistory = { tabNav.navigate("history") },
                        onPlay = play
                    )
                }
                composable("history") {
                    HistoryScreen(
                        onBack = { tabNav.popBackStack() },
                        onPlay = play
                    )
                }
            }

            if (islandVisible) {
                NowPlayingIsland(
                    state = playerState,
                    onOpen = onOpenPlayer,
                    onToggle = playerViewModel::togglePlayPause,
                    onNext = playerViewModel::next,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }
        }
    }
}
