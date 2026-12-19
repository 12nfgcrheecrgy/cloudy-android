package moe.cloudy.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import moe.cloudy.android.ui.components.sizedCover
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.player.PlayerState
import moe.cloudy.android.ui.pages.AlbumScreen
import moe.cloudy.android.ui.pages.AnalysisPage
import moe.cloudy.android.ui.pages.CloudPage
import moe.cloudy.android.ui.pages.ChartsPage
import moe.cloudy.android.ui.pages.PodcastDetailPage
import moe.cloudy.android.ui.pages.PodcastsPage
import moe.cloudy.android.ui.pages.DownloadsPage
import moe.cloudy.android.ui.pages.LocalMusicPage
import moe.cloudy.android.ui.pages.RecognitionPage
import moe.cloudy.android.ui.pages.RecentPage
import moe.cloudy.android.ui.pages.UserPage
import moe.cloudy.android.ui.pages.StylePage
import moe.cloudy.android.ui.pages.RadarPage
import moe.cloudy.android.ui.pages.RadioPage
import moe.cloudy.android.ui.pages.HistoryPage
import moe.cloudy.android.ui.pages.ListenPage
import moe.cloudy.android.ui.pages.WikiPage
import moe.cloudy.android.ui.pages.MessagesPage
import moe.cloudy.android.ui.pages.ChatPage
import moe.cloudy.android.ui.pages.TogetherPage
import moe.cloudy.android.ui.pages.ThanksPage
import moe.cloudy.android.ui.pages.ArtistScreen
import moe.cloudy.android.ui.pages.DiscoveryPage
import moe.cloudy.android.ui.pages.HomePage
import moe.cloudy.android.ui.pages.LoginScreen
import moe.cloudy.android.ui.pages.MinePage
import moe.cloudy.android.ui.pages.PlaylistDetailScreen
import moe.cloudy.android.ui.pages.PlayerScreen
import moe.cloudy.android.ui.pages.SearchPage
import moe.cloudy.android.ui.pages.SettingsPage
import moe.cloudy.android.ui.shell.DesktopPlayerBar
import moe.cloudy.android.ui.shell.MobilePlayerBar
import moe.cloudy.android.ui.shell.SidebarContent
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.LocalCloudyPalette
import kotlin.math.min

/** The top-level destinations, the desktop sidebar's counterpart. */
enum class CloudyDestination(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    HOME("home", "首页", Icons.Outlined.Home),
    DISCOVERY("discovery", "发现", Icons.Outlined.Explore),
    SEARCH("search", "搜索", Icons.Outlined.Search),
    MINE("mine", "我的", Icons.Outlined.Person),
}

const val ROUTE_SETTINGS = "settings"
const val ROUTE_HOME = "home"
const val ROUTE_DISCOVERY = "discovery"
const val ROUTE_SEARCH = "search"
const val ROUTE_MINE = "mine"
const val ROUTE_SEARCH_QUERY = "search?q={q}"
const val ROUTE_CHARTS = "charts"
const val ROUTE_LOGIN = "login"
const val ROUTE_PLAYER = "player"
const val ROUTE_PLAYLIST = "playlist/{id}"
const val ROUTE_ALBUM = "album/{id}"
const val ROUTE_ARTIST = "artist/{id}"
const val ROUTE_RECENT = "recent"
const val ROUTE_CLOUD = "cloud"
const val ROUTE_LOCAL = "local"
const val ROUTE_DOWNLOADS = "downloads"
const val ROUTE_RECOGNIZE = "recognize"
const val ROUTE_PODCASTS = "podcasts"
const val ROUTE_PODCAST = "podcast/{id}"
const val ROUTE_ANALYSIS = "analysis"
const val ROUTE_USER = "user/{id}"
const val ROUTE_STYLE = "style"
const val ROUTE_RADAR = "radar"
const val ROUTE_RADIO = "radio"
const val ROUTE_HISTORY = "history"
const val ROUTE_LISTEN = "listen"
const val ROUTE_WIKI = "wiki/{id}"
const val ROUTE_MESSAGES = "messages"
const val ROUTE_CHAT = "chat/{userId}"
const val ROUTE_TOGETHER = "together"
const val ROUTE_THANKS = "thanks"

fun playlistRoute(id: Long): String = "playlist/$id"
fun albumRoute(id: Long): String = "album/$id"
fun artistRoute(id: Long): String = "artist/$id"
fun userRoute(id: Long): String = "user/$id"
fun searchRoute(query: String): String = "search?q=" + android.net.Uri.encode(query)

@Composable
fun CloudyNavHost(app: CloudyApp) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val palette = LocalCloudyPalette.current
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val showShell = currentRoute != ROUTE_PLAYER
    val openSidebar: (() -> Unit)? = if (wide) null else ({ drawerScope.launch { drawerState.open() } })
    val navigateSide: (String) -> Unit = { route ->
        drawerScope.launch { drawerState.close() }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    fun openSearch(query: String) {
        drawerScope.launch { drawerState.close() }
        navController.navigate(searchRoute(query)) {
            launchSingleTop = true
        }
    }
    LaunchedEffect(currentRoute) {
        if (drawerState.isOpen) drawerState.close()
    }
    val navContent: @Composable () -> Unit = {
        NavHost(
            navController = navController,
            startDestination = CloudyDestination.HOME.route,
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(CloudyDestination.HOME.route) {
                HomePage(
                    netease = app.netease,
                    account = app.account,
                    player = app.player,
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                    onOpenRecent = { navController.navigate(ROUTE_RECENT) },
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                    settings = app.settings,
                    onOpenStyle = { navController.navigate(ROUTE_STYLE) },
                    onOpenRadar = { navController.navigate(ROUTE_RADAR) },
                    onOpenRadio = { navController.navigate(ROUTE_RADIO) },
                    onOpenHistory = { navController.navigate(ROUTE_HISTORY) },
                    onOpenListen = { navController.navigate(ROUTE_LISTEN) },
                    onOpenSearch = { navigateSide(ROUTE_SEARCH) },
                    onOpenCharts = { navigateSide(ROUTE_CHARTS) },
                    onOpenPodcasts = { navigateSide(ROUTE_PODCASTS) },
                    onOpenDiscovery = { navigateSide(ROUTE_DISCOVERY) },
                )
            }
            composable(CloudyDestination.DISCOVERY.route) {
                DiscoveryPage(
                    netease = app.netease,
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                    onOpenPodcasts = { navController.navigate(ROUTE_PODCASTS) },
                    onOpenStyle = { navController.navigate(ROUTE_STYLE) },
                    onOpenRadar = { navController.navigate(ROUTE_RADAR) },
                    onOpenRadio = { navController.navigate(ROUTE_RADIO) },
                    onOpenHistory = { navController.navigate(ROUTE_HISTORY) },
                    onOpenListen = { navController.navigate(ROUTE_LISTEN) },
                )
            }
            composable(ROUTE_CHARTS) {
                ChartsPage(
                    netease = app.netease,
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                )
            }
            composable(
                ROUTE_SEARCH_QUERY,
                arguments = listOf(navArgument("q") {
                    type = NavType.StringType
                    defaultValue = ""
                }),
            ) { entry ->
                val initialQuery = entry.arguments?.getString("q").orEmpty()
                SearchPage(
                    netease = app.netease,
                    player = app.player,
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenUser = { id -> navController.navigate(userRoute(id)) },
                    onOpenPodcast = { id -> navController.navigate("podcast/$id") },
                    initialQuery = initialQuery,
                )
            }
            composable(CloudyDestination.MINE.route) {
                MinePage(
                    account = app.account,
                    onOpenLogin = { navController.navigate(ROUTE_LOGIN) },
                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                    onOpenRecent = { navController.navigate(ROUTE_RECENT) },
                    onOpenCloud = { navController.navigate(ROUTE_CLOUD) },
                    onOpenLocal = { navController.navigate(ROUTE_LOCAL) },
                    onOpenDownloads = { navController.navigate(ROUTE_DOWNLOADS) },
                    onOpenRecognition = { navController.navigate(ROUTE_RECOGNIZE) },
                    onOpenMessages = { navController.navigate(ROUTE_MESSAGES) },
                    onOpenListen = { navController.navigate(ROUTE_LISTEN) },
                    onOpenTogether = { navController.navigate(ROUTE_TOGETHER) },
                )
            }
            composable(ROUTE_SETTINGS) {
                SettingsPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenThanks = { navController.navigate(ROUTE_THANKS) },
                )
            }
            composable(ROUTE_LOGIN) {
                LoginScreen(
                    netease = app.netease,
                    account = app.account,
                    onLoggedIn = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(
                ROUTE_PLAYLIST,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                PlaylistDetailScreen(
                    app = app,
                    playlistId = id,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                    onOpenWiki = { id -> navController.navigate("wiki/$id") },
                )
            }
            composable(
                ROUTE_ALBUM,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                AlbumScreen(
                    app = app,
                    albumId = id,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                    onOpenWiki = { id -> navController.navigate("wiki/$id") },
                )
            }
            composable(
                ROUTE_ARTIST,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                ArtistScreen(
                    netease = app.netease,
                    player = app.player,
                    artistId = id,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_RECENT) {
                RecentPage(
                    netease = app.netease,
                    player = app.player,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_CLOUD) {
                CloudPage(
                    netease = app.netease,
                    player = app.player,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_LOCAL) {
                LocalMusicPage(
                    library = app.localLibrary,
                    player = app.player,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_DOWNLOADS) {
                DownloadsPage(
                    download = app.download,
                    player = app.player,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_PODCASTS) {
                PodcastsPage(
                    netease = app.netease,
                    onBack = { navController.popBackStack() },
                    onOpenPodcast = { id -> navController.navigate("podcast/$id") },
                )
            }
            composable(
                ROUTE_PODCAST,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                PodcastDetailPage(
                    app = app,
                    podcastId = id,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_RECOGNIZE) {
                RecognitionPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_PLAYER) {
                PlayerScreen(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenAnalysis = { navController.navigate(ROUTE_ANALYSIS) },
                    onOpenTogether = { navController.navigate(ROUTE_TOGETHER) },
                )
            }
            composable(ROUTE_ANALYSIS) {
                AnalysisPage(app = app, onBack = { navController.popBackStack() })
            }
            composable(
                ROUTE_USER,
                arguments = listOf(androidx.navigation.navArgument("id") { type = androidx.navigation.NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                UserPage(
                    app = app,
                    userId = id,
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { p -> navController.navigate(playlistRoute(p)) },
                    onOpenChat = { u -> navController.navigate("chat/$u") },
                )
            }
            composable(ROUTE_STYLE) {
                StylePage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { p -> navController.navigate(playlistRoute(p)) },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_RADAR) {
                RadarPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { p -> navController.navigate(playlistRoute(p)) },
                )
            }
            composable(ROUTE_RADIO) {
                RadioPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_HISTORY) {
                HistoryPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_LISTEN) {
                ListenPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(
                ROUTE_WIKI,
                arguments = listOf(androidx.navigation.navArgument("id") { type = androidx.navigation.NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: return@composable
                WikiPage(
                    app = app,
                    songId = id,
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { p -> navController.navigate(playlistRoute(p)) },
                    onOpenArtist = { a -> navController.navigate(artistRoute(a)) },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_MESSAGES) {
                MessagesPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenChat = { u, _ -> navController.navigate("chat/$u") },
                )
            }
            composable(
                ROUTE_CHAT,
                arguments = listOf(androidx.navigation.navArgument("userId") { type = androidx.navigation.NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("userId") ?: return@composable
                ChatPage(
                    app = app,
                    userId = id,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(ROUTE_TOGETHER) {
                TogetherPage(
                    app = app,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                )
            }
            composable(ROUTE_THANKS) {
                ThanksPage(app = app, onBack = { navController.popBackStack() })
            }
        }
    }
    CompositionLocalProvider(LocalOpenSidebar provides openSidebar) {
        if (wide) {
            Row(Modifier.fillMaxSize().background(palette.bg)) {
                if (showShell) {
                    SidebarContent(
                        app = app,
                        currentRoute = currentRoute,
                        onNavigate = navigateSide,
                        onSearch = ::openSearch,
                        onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                        modifier = Modifier.width(232.dp),
                    )
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.fillMaxWidth().weight(1f)) { navContent() }
                    if (showShell) {
                        DesktopPlayerBar(
                            app = app,
                            onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                        )
                    }
                }
            }
        } else {
            val sideWidth = min(320, (LocalConfiguration.current.screenWidthDp * 0.86f).toInt()).dp
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = showShell,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(sideWidth),
                        drawerShape = CloudyCorners.dialog,
                        drawerContainerColor = palette.sidebar,
                        drawerContentColor = palette.text,
                    ) {
                        SidebarContent(
                            app = app,
                            currentRoute = currentRoute,
                            onNavigate = navigateSide,
                            onSearch = ::openSearch,
                            onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                        )
                    }
                },
            ) {
                Box(Modifier.fillMaxSize().background(palette.bg)) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().weight(1f)) { navContent() }
                        if (showShell) {
                            MobilePlayerBar(
                                app = app,
                                onOpenPlayer = { navController.navigate(ROUTE_PLAYER) { launchSingleTop = true } },
                            )
                            MobileBottomBar(
                                currentRoute = currentRoute,
                                avatarUrl = profile?.avatarUrl.orEmpty(),
                                onSelect = navigateSide,
                            )
                        }
                    }
                    // A narrow strip at the left edge opens the sidebar even
                    // when the swipe starts over a row that scrolls sideways.
                    if (showShell && drawerState.isClosed) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .width(20.dp)
                                .pointerInput(drawerState) {
                                    var dragged = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { dragged = 0f },
                                        onDragEnd = { dragged = 0f },
                                        onDragCancel = { dragged = 0f },
                                    ) { change, dragAmount ->
                                        if (dragAmount > 0f) dragged += dragAmount
                                        if (dragged > 48.dp.toPx()) {
                                            dragged = 0f
                                            drawerScope.launch { drawerState.open() }
                                        }
                                        change.consume()
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

/** The phone's bottom tabs: 首页, 搜索, 发现 and 我的, the last one as the account's avatar. */
@Composable
private fun MobileBottomBar(
    currentRoute: String?,
    avatarUrl: String,
    onSelect: (String) -> Unit,
) {
    val palette = LocalCloudyPalette.current
    val entries = listOf(
        Triple(ROUTE_HOME, "首页", false),
        Triple(ROUTE_SEARCH, "搜索", false),
        Triple(ROUTE_DISCOVERY, "发现", false),
        Triple(ROUTE_MINE, "我的", true),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .navigationBarsPadding()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        entries.forEach { (route, label, mine) ->
            val selected = currentRoute == route ||
                (route == ROUTE_SEARCH && currentRoute == ROUTE_SEARCH_QUERY)
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelect(route) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (mine && avatarUrl.isNotEmpty()) {
                    AsyncImage(
                        model = sizedCover(avatarUrl, 120),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(27.dp).clip(CircleShape).background(palette.press),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) palette.text else palette.muted,
                    )
                } else {
                    Text(
                        label,
                        fontSize = 16.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) palette.text else palette.muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .width(16.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (selected) palette.accent else Color.Transparent),
                    )
                }
            }
        }
    }
}

/** The tabs, as the desktop's sidebar items: an icon and its name, a warm pill when chosen. */
@Composable
private fun CloudyBottomBar(currentRoute: String?, onSelect: (CloudyDestination) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CloudyDestination.entries.forEach { dest ->
            val selected = currentRoute == dest.route
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(dest) }
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    )
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    dest.icon,
                    contentDescription = dest.label,
                    tint = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    dest.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The floating bar above the tabs: what plays, and how to open it. */
@Composable
private fun MiniPlayer(state: PlayerState, onClick: () -> Unit, onToggle: () -> Unit) {
    val track: Track = state.track ?: return
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .shadow(6.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = track.album.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 100) },
            contentDescription = null,
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(track.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text(
                track.artistNames,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        IconButton(onClick = onToggle, modifier = Modifier.size(38.dp)) {
            Icon(
                if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (state.playing) "暂停" else "播放",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
