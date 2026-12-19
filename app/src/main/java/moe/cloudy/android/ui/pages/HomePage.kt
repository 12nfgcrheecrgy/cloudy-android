package moe.cloudy.android.ui.pages

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import moe.cloudy.android.data.netease.AccountRepository
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.RecentPlay
import moe.cloudy.android.data.netease.StyleSongs
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.dailyStyleSongs
import moe.cloudy.android.data.netease.weekMinutes
import moe.cloudy.android.data.netease.weekStartOf
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.data.store.SettingsRepository
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.LocalOpenSidebar
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.ui.kit.CloudyIconButton
import moe.cloudy.android.ui.kit.CloudyTextAction
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.CloudyType
import moe.cloudy.android.ui.theme.LocalCloudyPalette
import java.io.File

/**
 * 首页，仿手机网易云：顶部标签与搜索，横滑的推荐卡片，再是按你喜好推荐的
 * 歌曲、风格推荐、推荐歌单和最近播放。侧栏由菜单按钮或左右滑动打开。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomePage(
    netease: NeteaseClient,
    account: AccountRepository,
    player: PlayerRepository,
    onOpenPlayer: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    settings: SettingsRepository,
    onOpenStyle: () -> Unit = {},
    onOpenRadar: () -> Unit = {},
    onOpenRadio: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenListen: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenCharts: () -> Unit = {},
    onOpenPodcasts: () -> Unit = {},
    onOpenDiscovery: () -> Unit = {},
) {
    val profile by account.profile.collectAsStateWithLifecycle()
    val palette = LocalCloudyPalette.current
    var daily by remember { mutableStateOf<List<Track>>(emptyList()) }
    var featured by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var recent by remember { mutableStateOf<List<RecentPlay>>(emptyList()) }
    var styleSongs by remember { mutableStateOf<StyleSongs?>(null) }
    var radarLists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var weeklyMinutes by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDailySheet by remember { mutableStateOf(false) }

    val prefs by settings.settings.collectAsStateWithLifecycle(initialValue = Settings())
    val signedIn = profile != null
    // A different account must reload the personal sections, not just a
    // sign-in or sign-out.
    LaunchedEffect(profile?.userId) {
        if (!signedIn) {
            daily = emptyList()
            recent = emptyList()
        }
        loading = true
        error = null
        val featuredResult = runCatching { netease.featuredPlaylists(12) }
        val dailyResult = if (signedIn) runCatching { netease.dailySongs() } else null
        val recentResult = if (signedIn) runCatching { netease.recentPlays(10) } else null
        val styleResult = if (signedIn) runCatching { netease.dailyStyleSongs() } else null
        val weekResult = if (signedIn) {
            runCatching { netease.weekMinutes(weekStartOf(System.currentTimeMillis()), true) }
        } else null
        val radarResult = if (signedIn) {
            runCatching {
                coroutineScope {
                    listOf(3136952023L, 5320167908L, 5362359247L, 5300458264L).map { id ->
                        async { runCatching { netease.playlistDetail(id) }.getOrNull() }
                    }.awaitAll()
                }
            }
        } else null
        featured = featuredResult.getOrDefault(emptyList())
        daily = dailyResult?.getOrDefault(emptyList()) ?: emptyList()
        recent = recentResult?.getOrDefault(emptyList()) ?: emptyList()
        styleSongs = styleResult?.getOrNull()
        weeklyMinutes = weekResult?.getOrNull()?.let { (days, ok) -> if (ok) days.sum() else null }
        radarLists = radarResult?.getOrNull()?.filterNotNull() ?: emptyList()
        error = listOfNotNull(
            featuredResult.exceptionOrNull(),
            dailyResult?.exceptionOrNull(),
            recentResult?.exceptionOrNull(),
        ).firstOrNull()?.message
        loading = false
    }

    val banners = buildList {
        for (id in prefs.homeOrder) {
            if (id in prefs.homeHidden) continue
            when (id) {
                "daily" -> if (signedIn) {
                    add(
                        BannerSpec(
                            id = "daily",
                            kind = BannerKind.DAILY,
                            title = "每日推荐",
                            subtitle = if (daily.isEmpty()) "今天的歌还没拿到" else "今日限定好歌推荐",
                            covers = daily.take(3).map { it.album.picUrl },
                            colors = listOf(Color(0xFF7ACB6C), Color(0xFF3F7F35)),
                            onClick = { if (daily.isNotEmpty()) showDailySheet = true },
                            onPlay = if (daily.isNotEmpty()) {
                                ({ player.play(daily, 0) })
                            } else null,
                        ),
                    )
                }
                "radar" -> if (signedIn && radarLists.isNotEmpty()) {
                    val first = radarLists.first()
                    add(
                        BannerSpec(
                            id = "radar",
                            kind = BannerKind.COVER,
                            title = "私人雷达",
                            subtitle = "从你喜欢的歌听起",
                            covers = listOf(first.cover),
                            onClick = onOpenRadar,
                        ),
                    )
                }
                "style" -> styleSongs?.takeIf { it.songs.isNotEmpty() }?.let { s ->
                    val tag = s.picked.name.takeIf { it.isNotBlank() }
                    add(
                        BannerSpec(
                            id = "style",
                            kind = BannerKind.COVER,
                            title = "风格推荐",
                            subtitle = (tag?.let { "$it · " }.orEmpty()) + "从你喜欢的歌听起",
                            covers = listOf(s.songs.first().album.picUrl),
                            onClick = onOpenStyle,
                            onPlay = { player.play(s.songs.take(30), 0) },
                        ),
                    )
                }
                "fm" -> if (signedIn) {
                    add(
                        BannerSpec(
                            id = "fm",
                            kind = BannerKind.TINT,
                            title = "私人 FM",
                            subtitle = "按你的口味连续播放",
                            colors = listOf(Color(0xFF44528C), Color(0xFF151828)),
                            onClick = onOpenRadio,
                        ),
                    )
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        HomeBackground(prefs.background, prefs.backgroundOpacity, prefs.backgroundBlur, prefs.powerSave)
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            HomeTopBar(
                onRadio = onOpenRadio,
                onCharts = onOpenCharts,
                onDiscovery = onOpenDiscovery,
                onPodcasts = onOpenPodcasts,
                onSearch = onOpenSearch,
            )
            if (loading && daily.isEmpty() && featured.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (error != null) {
                        item(key = "error") {
                            Text(
                                error!!,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                color = MaterialTheme.colorScheme.error,
                                style = CloudyType.secondary,
                            )
                        }
                    }
                    if (!signedIn) {
                        item(key = "login") {
                            LoginHint(hasSession = account.hasSession, onRetry = { account.refresh() })
                        }
                    }
                    if (banners.isNotEmpty()) {
                        item(key = "banners") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(banners, key = { it.id }) { banner -> HomeBannerCard(banner) }
                            }
                        }
                    }
                    for (id in prefs.homeOrder) {
                        if (id in prefs.homeHidden) continue
                        when (id) {
                            "daily" -> if (signedIn && daily.isNotEmpty()) {
                                val tracks = daily.take(9)
                                item(key = "daily-title") { HomeSectionTitle("根据你喜爱的歌曲推荐") }
                                item(key = "daily-tracks") {
                                    TrackPages(
                                        tracks = tracks.map { HomeTrack(it, "每日推荐") },
                                        onPlay = { index -> player.play(daily, index) },
                                    )
                                }
                            }
                            "style" -> styleSongs?.let { s ->
                                if (s.songs.isNotEmpty()) {
                                    val tag = s.picked.name.takeIf { it.isNotBlank() }
                                    val title = if (tag != null) "这些${tag}提神醒脑" else "风格推荐"
                                    val tracks = s.songs.take(9)
                                    item(key = "style-title") { HomeSectionTitle(title) }
                                    item(key = "style-tracks") {
                                        TrackPages(
                                            tracks = tracks.map { HomeTrack(it, tag ?: "风格推荐") },
                                            onPlay = { index -> player.play(s.songs.take(30), index) },
                                        )
                                    }
                                }
                            }
                            "radar" -> if (signedIn && radarLists.isNotEmpty()) {
                                item(key = "radar-title") { HomeSectionTitle("私人雷达") }
                                item(key = "radar-tracks") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(radarLists, key = { it.id }) { playlist ->
                                            FeaturedTile(
                                                playlist = playlist,
                                                modifier = Modifier.width(132.dp),
                                                onClick = { onOpenPlaylist(playlist.id) },
                                            )
                                        }
                                    }
                                }
                            }
                            "fm" -> Unit
                            "weekly" -> if (signedIn) {
                                item(key = "weekly") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("听歌周报", style = CloudyType.section, color = palette.text)
                                            Text(
                                                weeklyMinutes?.let { total -> "本周已听 $total 分钟" } ?: "本周听了多久、哪些歌",
                                                style = CloudyType.secondary,
                                                color = palette.muted,
                                            )
                                        }
                                        CloudyTextAction("查看", onOpenListen)
                                    }
                                }
                            }
                            "featured" -> if (featured.isNotEmpty()) {
                                item(key = "featured-title") { HomeSectionTitle("推荐歌单") }
                                item(key = "featured-grid") {
                                    PlaylistGrid(featured, onOpen = onOpenPlaylist)
                                }
                            }
                            "recent" -> if (recent.isNotEmpty()) {
                                item(key = "recent-title") {
                                    HomeSectionTitle("最近播放", action = "全部" to onOpenRecent)
                                }
                                item(key = "recent-tracks") {
                                    val tracks = recent.take(6)
                                    TrackPages(
                                        tracks = tracks.map { HomeTrack(it.track) },
                                        onPlay = { index ->
                                            player.play(recent.map { it.track }, index)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDailySheet) {
        ModalBottomSheet(
            onDismissRequest = { showDailySheet = false },
            shape = CloudyCorners.dialog,
            containerColor = palette.pane,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("每日推荐", style = CloudyType.section, color = palette.text)
                    Text("${daily.size} 首", style = CloudyType.secondary, color = palette.muted)
                }
                if (daily.isNotEmpty()) {
                    CloudyTextAction("播放全部", {
                        player.play(daily, 0)
                        showDailySheet = false
                    })
                }
            }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp).padding(horizontal = 6.dp)) {
                itemsIndexed(daily, key = { i, t -> "${t.id}_$i" }) { index, track ->
                    TrackRow(track, index + 1) {
                        player.play(daily, index)
                        showDailySheet = false
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** The tabs across the top, as the phone app has them. */
@Composable
private fun HomeTopBar(
    onRadio: () -> Unit,
    onCharts: () -> Unit,
    onDiscovery: () -> Unit,
    onPodcasts: () -> Unit,
    onSearch: () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    val openSidebar = LocalOpenSidebar.current
    val tabs = listOf<Pair<String, (() -> Unit)?>>(
        "心动" to onRadio,
        "推荐" to null,
        "榜单" to onCharts,
        "音乐" to onDiscovery,
        "播客" to onPodcasts,
    )
    Row(
        modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (openSidebar != null) {
            CloudyIconButton(Icons.Filled.Menu, "打开侧栏", openSidebar, iconSize = 22.dp)
        }
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { (label, action) ->
                val selected = action == null
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = action != null) { action?.invoke() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        fontSize = 17.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) palette.text else palette.muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .width(16.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (selected) palette.text else Color.Transparent),
                    )
                }
            }
        }
        CloudyIconButton(Icons.Filled.Search, "搜索", onSearch, iconSize = 22.dp)
    }
}

/** A section's heading, with an optional action at its end. */
@Composable
private fun HomeSectionTitle(text: String, action: Pair<String, () -> Unit>? = null) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = CloudyType.section,
            color = palette.text,
            modifier = Modifier.weight(1f),
        )
        if (action != null) CloudyTextAction(action.first, action.second)
    }
}

private enum class BannerKind { DAILY, COVER, TINT }

private data class BannerSpec(
    val id: String,
    val kind: BannerKind,
    val title: String,
    val subtitle: String,
    val covers: List<String> = emptyList(),
    val colors: List<Color> = emptyList(),
    val onClick: () -> Unit,
    val onPlay: (() -> Unit)? = null,
)

/** A banner: daily songs over green, radar and style over their art, FM over a tint. */
@Composable
private fun HomeBannerCard(spec: BannerSpec) {
    val palette = LocalCloudyPalette.current
    Box(
        modifier = Modifier
            .width(156.dp)
            .height(190.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = spec.onClick),
    ) {
        when (spec.kind) {
            BannerKind.DAILY -> {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(spec.colors.ifEmpty { listOf(Color(0xFF7ACB6C), Color(0xFF3F7F35)) }),
                    ),
                )
                Box(Modifier.align(Alignment.TopCenter).padding(top = 24.dp).size(width = 132.dp, height = 90.dp)) {
                    spec.covers.take(3).forEachIndexed { index, url ->
                        AsyncImage(
                            model = url.takeIf { it.isNotBlank() }?.let { sizedCover(it, 160) },
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .offset(x = ((index - 1) * 28).dp, y = if (index == 1) 0.dp else 6.dp)
                                .size(62.dp)
                                .rotate(if (index == 0) -12f else if (index == 2) 12f else 0f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .padding(2.dp),
                        )
                    }
                }
            }
            BannerKind.COVER -> {
                AsyncImage(
                    model = spec.covers.firstOrNull()?.takeIf { it.isNotBlank() }?.let { sizedCover(it, 320) },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(palette.hover),
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))))
            }
            BannerKind.TINT -> {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(spec.colors.ifEmpty { listOf(Color(0xFF44528C), Color(0xFF151828)) }),
                    ),
                )
                androidx.compose.material3.Icon(
                    Icons.Filled.Radio,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 30.dp).size(72.dp),
                )
            }
        }
        if (spec.kind == BannerKind.DAILY) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)))))
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 14.dp, end = if (spec.onPlay != null) 46.dp else 14.dp, bottom = 14.dp),
        ) {
            Text(
                spec.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                spec.subtitle,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (spec.onPlay != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "播放${spec.title}") { spec.onPlay.invoke() },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

private data class HomeTrack(val track: Track, val tag: String = "")

/** A song list that is paged sideways, three songs to a page. */
@Composable
private fun TrackPages(tracks: List<HomeTrack>, onPlay: (Int) -> Unit) {
    if (tracks.isEmpty()) return
    val pages = tracks.withIndex().chunked(3)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pageWidth = minOf(maxWidth - 60.dp, 420.dp)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(pages.size) { pageIndex ->
                Column(Modifier.width(pageWidth)) {
                    pages[pageIndex].forEach { entry ->
                        HomeTrackRow(entry.value, onClick = { onPlay(entry.index) })
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTrackRow(item: HomeTrack, onClick: () -> Unit) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(CloudyCorners.small)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.track.album.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 160) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)).background(palette.hover),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.track.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.tag.isNotBlank()) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            item.tag,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    item.track.artistNames,
                    fontSize = 11.5.sp,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        androidx.compose.material3.Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = palette.text.copy(alpha = 0.86f),
            modifier = Modifier.size(30.dp).padding(start = 4.dp),
        )
    }
}

/** Recommended playlists as a grid: three across on a phone, more on a tablet. */
@Composable
private fun PlaylistGrid(playlists: List<Playlist>, onOpen: (Long) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val columns = when {
            maxWidth >= 840.dp -> 6
            maxWidth >= 600.dp -> 4
            else -> 3
        }
        val gap = 12.dp
        val itemWidth = (maxWidth - gap * (columns - 1).toFloat()) / columns.toFloat()
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            playlists.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { playlist ->
                        PlaylistCard(
                            playlist = playlist,
                            modifier = Modifier.width(itemWidth),
                            onClick = { onOpen(playlist.id) },
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.width(itemWidth)) }
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(playlist: Playlist, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalCloudyPalette.current
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.hover),
        ) {
            AsyncImage(
                model = playlist.cover.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 320) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            playlist.name,
            fontSize = 12.5.sp,
            color = palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            playCountText(playlist.playCount),
            fontSize = 10.5.sp,
            color = palette.muted,
            maxLines = 1,
        )
    }
}

private fun playCountText(count: Double): String = when {
    count >= 100_000_000 -> "%.1f亿播放".format(count / 100_000_000)
    count >= 10_000 -> "%.1f万播放".format(count / 10_000)
    else -> "${count.toLong()} 播放"
}

/** The listener's own picture behind the home page, dimmed so the words read. */
@Composable
private fun HomeBackground(path: String, opacity: Float = 0.35f, blur: Boolean = false, powerSave: Boolean = false) {
    if (path.isEmpty()) return
    val file = remember(path) { File(path) }
    if (!file.exists()) return
    AsyncImage(
        model = file,
        contentDescription = null,
        modifier = Modifier.fillMaxSize().then(
            if (blur && !powerSave && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(22.dp) else Modifier,
        ),
        contentScale = ContentScale.Crop,
        alpha = opacity.coerceIn(0f, 1f),
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = (0.78f - 0.5f * opacity).coerceIn(0.2f, 0.78f))),
    )
}

/** A playlist tile: its cover, its name, and how many listen. */
@Composable
private fun FeaturedTile(playlist: Playlist, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalCloudyPalette.current
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(CloudyCorners.card)
                .background(palette.hover),
        ) {
            AsyncImage(
                model = playlist.cover.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 320) },
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Text(
            playlist.name,
            style = CloudyType.secondary,
            color = palette.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            playCountText(playlist.playCount),
            style = CloudyType.small,
            color = palette.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun LoginHint(hasSession: Boolean, onRetry: () -> Unit) {
    val palette = LocalCloudyPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.hover)
            .padding(18.dp),
    ) {
        Column {
            if (hasSession) {
                Text("登录已保存，这次没能连上", style = CloudyType.rowStrong, color = palette.text)
                Text("检查网络后重试", style = CloudyType.secondary, color = palette.muted)
                CloudyTextAction("重试", onRetry)
            } else {
                Text("登录后这里会有你的每日推荐", style = CloudyType.rowStrong, color = palette.text)
                Text("到「我的」页扫码登录", style = CloudyType.secondary, color = palette.muted)
            }
        }
    }
}
