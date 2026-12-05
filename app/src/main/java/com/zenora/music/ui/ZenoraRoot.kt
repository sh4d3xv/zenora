package com.zenora.music.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.zenora.music.ui.components.MiniPlayer
import com.zenora.music.ui.components.NowPlayingIsland
import com.zenora.music.ui.components.glassSurface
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
import com.zenora.music.ui.screens.search.SearchScreen
import com.zenora.music.ui.screens.settings.SettingsScreen
import com.zenora.music.ui.screens.settings.SettingsViewModel
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.ZenoraTheme

object Routes {
    const val MAIN = "main"
    const val PLAYER = "player"
    const val SETTINGS = "settings"
    const val PLAYLIST = "playlist/{playlistId}"
    const val ALBUM = "album/{album}"
    const val ARTIST = "artist/{artist}"
    const val GENRE = "genre/{genre}"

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
        themeMode = settings.themeMode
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
                        onOpenPlayer = { rootNav.navigate(Routes.PLAYER) },
                        onOpenSettings = { rootNav.navigate(Routes.SETTINGS) },
                        onAlbumClick = { rootNav.navigate(Routes.album(it)) },
                        onArtistClick = { rootNav.navigate(Routes.artist(it)) },
                        onGenreClick = { rootNav.navigate(Routes.genre(it)) },
                        onPlaylistClick = { rootNav.navigate(Routes.playlist(it)) }
                    )
                }
                composable(Routes.PLAYER) {
                    PlayerScreen(onBack = { rootNav.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(onBack = { rootNav.popBackStack() })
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
        }
    }
}

@Composable
private fun MainShell(
    islandEnabled: Boolean,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassSurface(
                        RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                        strong = true
                    )
            ) {
                if (playerState.current != null) {
                    MiniPlayer(
                        state = playerState,
                        onOpen = onOpenPlayer,
                        onToggle = playerViewModel::togglePlayPause,
                        onNext = playerViewModel::next
                    )
                }
                NavigationBar(
                    containerColor = Color.Transparent,
                    tonalElevation = 0.dp
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != tab.route) {
                                    tabNav.navigate(tab.route) {
                                        popUpTo(tabNav.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                        )
                    }
                }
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
                    ProfileScreen(onOpenSettings = onOpenSettings)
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
