package moe.cloudy.android.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.AlbumProfile
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.player.PlayMode
import moe.cloudy.android.ui.ROUTE_CLOUD
import moe.cloudy.android.ui.ROUTE_CHARTS
import moe.cloudy.android.ui.ROUTE_DOWNLOADS
import moe.cloudy.android.ui.ROUTE_HOME
import moe.cloudy.android.ui.ROUTE_LOCAL
import moe.cloudy.android.ui.ROUTE_MINE
import moe.cloudy.android.ui.ROUTE_PODCASTS
import moe.cloudy.android.ui.ROUTE_RADIO
import moe.cloudy.android.ui.ROUTE_RECENT
import moe.cloudy.android.ui.albumRoute
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.ui.kit.CloudyIconButton
import moe.cloudy.android.ui.kit.CloudyPlayButton
import moe.cloudy.android.ui.kit.CloudySearchField
import moe.cloudy.android.ui.kit.CloudySurface
import moe.cloudy.android.ui.kit.CloudyTextAction
import moe.cloudy.android.ui.theme.CloudyCorners
import moe.cloudy.android.ui.theme.CloudyDims
import moe.cloudy.android.ui.theme.CloudyType
import moe.cloudy.android.ui.theme.LocalCloudyPalette
import moe.cloudy.android.ui.playlistRoute

private data class SidebarEntry(val route: String, val label: String, val icon: ImageVector)

private val sidebarEntries = listOf(
    SidebarEntry(ROUTE_HOME, "为你推荐", Icons.Outlined.Home),
    SidebarEntry(ROUTE_RADIO, "私人 FM", Icons.Outlined.Radio),
    SidebarEntry(ROUTE_CHARTS, "排行榜", Icons.Outlined.Leaderboard),
    SidebarEntry("discovery", "发现", Icons.Outlined.Explore),
    SidebarEntry(ROUTE_PODCASTS, "播客", Icons.Outlined.Podcasts),
    SidebarEntry(ROUTE_DOWNLOADS, "下载歌曲", Icons.Outlined.Download),
    SidebarEntry(ROUTE_LOCAL, "本地音乐", Icons.Outlined.LibraryMusic),
    SidebarEntry(ROUTE_RECENT, "最近播放", Icons.Outlined.History),
    SidebarEntry(ROUTE_CLOUD, "我的音乐云盘", Icons.Outlined.Cloud),
)

@Composable
fun SidebarContent(
    app: CloudyApp,
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    onSearch: (String) -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalCloudyPalette.current
    val profile by app.account.profile.collectAsStateWithLifecycle()
    val playlists by app.account.playlists.collectAsStateWithLifecycle()
    val savedPlaylists by app.account.savedPlaylists.collectAsStateWithLifecycle()
    val albums by app.account.albums.collectAsStateWithLifecycle()
    val playerState by app.player.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(palette.sidebar)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp),
    ) {
        CloudySearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "搜索",
            onSubmit = { if (it.isNotBlank()) onSearch(it.trim()) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            sidebarEntries.forEach { entry ->
                if (entry.route == ROUTE_CLOUD && profile == null) return@forEach
                val selected = currentRoute == entry.route ||
                    (entry.route == "discovery" && currentRoute == "discovery")
                SidebarItem(
                    entry = entry,
                    selected = selected,
                    onClick = { onNavigate(entry.route) },
                )
            }
            if (profile != null) {
                if (playlists.isNotEmpty()) {
                    SidebarGroupHeader("我的歌单", onMore = { onNavigate(ROUTE_MINE) })
                    playlists.take(6).forEach { playlist ->
                        SidebarPlaylistRow(playlist, onClick = { onNavigate(playlistRoute(playlist.id)) })
                    }
                    if (playlists.size > 6) {
                        CloudyTextAction("全部 ${playlists.size} 个歌单", { onNavigate(ROUTE_MINE) })
                    }
                }
                if (savedPlaylists.isNotEmpty()) {
                    SidebarGroupHeader("收藏的歌单")
                    savedPlaylists.take(6).forEach { playlist ->
                        SidebarPlaylistRow(playlist, onClick = { onNavigate(playlistRoute(playlist.id)) })
                    }
                }
                if (albums.isNotEmpty()) {
                    SidebarGroupHeader("我的专辑")
                    albums.take(6).forEach { album ->
                        SidebarAlbumRow(album, onClick = { onNavigate(albumRoute(album.id)) })
                    }
                }
            }
        }
        val track = playerState.track
        if (track != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(CloudyCorners.card)
                    .background(palette.hover)
                    .clickable(onClick = onOpenPlayer)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = track.album.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 120) },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp).clip(CloudyCorners.small),
                )
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        track.name,
                        style = CloudyType.rowStrong,
                        color = palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track.artistNames,
                        style = CloudyType.small,
                        color = palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CloudyCorners.card)
                .clickable { onNavigate(ROUTE_MINE) }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape).background(palette.press),
                contentAlignment = Alignment.Center,
            ) {
                val avatar = profile?.avatarUrl.orEmpty()
                if (avatar.isNotEmpty()) {
                    AsyncImage(
                        model = sizedCover(avatar, 100),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxHeight().fillMaxWidth().clip(CircleShape),
                    )
                } else {
                    Icon(
                        Icons.Outlined.Person,
                        contentDescription = null,
                        tint = palette.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    profile?.nickname ?: "未登录",
                    style = CloudyType.rowStrong,
                    color = palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (profile != null) "登录网易云账号" else "点击登录",
                    style = CloudyType.small,
                    color = palette.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SidebarGroupHeader(label: String, onMore: (() -> Unit)? = null) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = CloudyType.group,
            color = palette.muted,
            modifier = Modifier.weight(1f),
        )
        if (onMore != null) {
            CloudyTextAction("全部", onMore)
        }
    }
}

@Composable
private fun SidebarPlaylistRow(playlist: Playlist, onClick: () -> Unit) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(CloudyCorners.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = playlist.cover.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 80) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(24.dp).clip(CloudyCorners.small).background(palette.hover),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            playlist.name,
            style = CloudyType.small,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SidebarAlbumRow(album: AlbumProfile, onClick: () -> Unit) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(CloudyCorners.small)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = album.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 80) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(24.dp).clip(CloudyCorners.small).background(palette.hover),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            album.name,
            style = CloudyType.small,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SidebarItem(
    entry: SidebarEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CloudyDims.sidebarRow)
            .clip(CloudyCorners.small)
            .background(if (selected) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            entry.icon,
            contentDescription = null,
            tint = if (selected) palette.accent else palette.text,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            entry.label,
            style = CloudyType.nav,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MobilePlayerBar(
    app: CloudyApp,
    onOpenPlayer: () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    val state by app.player.state.collectAsStateWithLifecycle()
    val track = state.track ?: return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(56.dp)
            .clip(CloudyCorners.pill)
            .background(palette.pane)
            .clickable(onClick = onOpenPlayer)
            .padding(start = 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = track.album.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 120) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(CircleShape).background(palette.hover),
        )
        Text(
            track.name + " - " + track.artistNames,
            style = CloudyType.rowStrong.copy(fontSize = 14.sp),
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        CloudyPlayButton(
            playing = state.playing,
            loading = state.loading,
            onClick = { app.player.toggle() },
            modifier = Modifier.size(38.dp),
            size = 38.dp,
        )
        CloudyIconButton(
            icon = Icons.Outlined.QueueMusic,
            contentDescription = "播放队列",
            onClick = onOpenPlayer,
            tint = palette.text,
            iconSize = 22.dp,
        )
    }
}

@Composable
fun DesktopPlayerBar(
    app: CloudyApp,
    onOpenPlayer: () -> Unit,
) {
    val palette = LocalCloudyPalette.current
    val state by app.player.state.collectAsStateWithLifecycle()
    val track = state.track ?: return
    val width = LocalConfiguration.current.screenWidthDp
    val showMode = width >= 420
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        CloudySurface(
            modifier = Modifier.fillMaxWidth(),
            shape = CloudyCorners.pane,
            color = palette.pane,
            elevation = 12.dp,
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = track.album.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 160) },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CloudyCorners.small)
                            .clickable(onClick = onOpenPlayer),
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp).clickable(onClick = onOpenPlayer),
                    ) {
                        Text(
                            track.name,
                            style = CloudyType.rowStrong,
                            color = palette.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            track.artistNames,
                            style = CloudyType.small,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (showMode) {
                        CloudyIconButton(
                            icon = playerModeIcon(state.playMode),
                            contentDescription = state.playMode.label,
                            onClick = { app.player.cycleMode() },
                            tint = if (state.playMode == PlayMode.ORDER) palette.text else palette.accent,
                            iconSize = 18.dp,
                        )
                    }
                    CloudyIconButton(
                        icon = Icons.Filled.SkipPrevious,
                        contentDescription = "上一首",
                        onClick = { app.player.previous() },
                        iconSize = 20.dp,
                    )
                    CloudyPlayButton(
                        playing = state.playing,
                        loading = state.loading,
                        onClick = { app.player.toggle() },
                        modifier = Modifier.size(40.dp),
                        size = 40.dp,
                    )
                    CloudyIconButton(
                        icon = Icons.Filled.SkipNext,
                        contentDescription = "下一首",
                        onClick = { app.player.next() },
                        iconSize = 20.dp,
                    )
                }
                val progress = if (state.durationMs > 0) {
                    (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
                } else 0f
                Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                    drawRect(color = palette.text.copy(alpha = 0.1f), size = size)
                    drawRect(
                        color = palette.accent,
                        size = androidx.compose.ui.geometry.Size(size.width * progress, size.height),
                    )
                }
            }
        }
    }
}

private fun playerModeIcon(mode: PlayMode): ImageVector = when (mode) {
    PlayMode.ORDER -> Icons.Filled.FormatListNumbered
    PlayMode.LOOP -> Icons.Filled.Repeat
    PlayMode.ONE -> Icons.Filled.RepeatOne
    PlayMode.SHUFFLE -> Icons.Filled.Shuffle
}
