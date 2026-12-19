package moe.cloudy.android.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import android.os.Build
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import moe.cloudy.android.ui.components.sizedCover
import moe.cloudy.android.data.netease.AccountRepository
import moe.cloudy.android.data.netease.NeteaseClient
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.RecentPlay
import moe.cloudy.android.data.netease.StyleSongs
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.data.netease.dailyStyleSongs
import moe.cloudy.android.data.netease.personalFM
import moe.cloudy.android.data.netease.weekMinutes
import moe.cloudy.android.data.netease.weekStartOf
import moe.cloudy.android.data.store.Settings
import moe.cloudy.android.data.store.SettingsRepository
import moe.cloudy.android.player.PlayerRepository
import moe.cloudy.android.ui.components.TrackRow
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 首页，桌面版台历的一页：问候与日期、每日推荐的大卡片、今日推荐封面墙，
 * 再是最近播放。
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
) {
    val profile by account.profile.collectAsStateWithLifecycle()
    var daily by remember { mutableStateOf<List<Track>>(emptyList()) }
    var featured by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var recent by remember { mutableStateOf<List<RecentPlay>>(emptyList()) }
    var styleSongs by remember { mutableStateOf<StyleSongs?>(null) }
    var radarLists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var weeklyMinutes by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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

    Scaffold(containerColor = Color.Transparent) { padding ->
        if (loading && daily.isEmpty() && featured.isEmpty()) {
            CircularProgressIndicator(modifier = Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        Box(modifier = Modifier.fillMaxSize()) {
            HomeBackground(prefs.background, prefs.backgroundOpacity, prefs.backgroundBlur, prefs.powerSave)
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (error != null) {
                    item {
                        Text(
                            error!!,
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                item {
                    Greeting(nickname = profile?.nickname)
                }
                if (!signedIn) {
                    item {
                        LoginHint(hasSession = account.hasSession, onRetry = { account.refresh() })
                    }
                }
                for (id in prefs.homeOrder) {
                    if (id in prefs.homeHidden) continue
                    when (id) {
                        "daily" -> if (signedIn) {
                            item {
                                DailyCard(
                                    tracks = daily,
                                    onPlayAll = { if (daily.isNotEmpty()) player.play(daily, 0) },
                                    onPlay = { index -> player.play(daily, index); onOpenPlayer() },
                                    onHistory = onOpenHistory,
                                )
                            }
                        }
                        "style" -> if (signedIn) {
                            val s = styleSongs
                            if (s != null && s.songs.isNotEmpty()) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("风格推荐", style = MaterialTheme.typography.titleMedium)
                                        if (s.picked.name.isNotBlank()) {
                                            Text(
                                                "  ${s.picked.name}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        androidx.compose.material3.TextButton(onClick = onOpenStyle) { Text("全部") }
                                    }
                                }
                                itemsIndexed(s.songs.take(3), key = { i, t -> "style_${t.id}_$i" }) { index, track ->
                                    TrackRow(track, null) {
                                        val queue = s.songs.take(30)
                                        player.play(queue, queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0))
                                        onOpenPlayer()
                                    }
                                }
                            }
                        }
                        "radar" -> if (signedIn && radarLists.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("私人雷达", style = MaterialTheme.typography.titleMedium)
                                    androidx.compose.material3.TextButton(onClick = onOpenRadar) { Text("全部") }
                                }
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(radarLists, key = { it.id }) { playlist ->
                                        FeaturedTile(
                                            playlist = playlist,
                                            modifier = Modifier.width(130.dp),
                                            onClick = { onOpenPlaylist(playlist.id) },
                                        )
                                    }
                                }
                            }
                        }
                        "fm" -> if (signedIn) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("私人 FM", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "按你的口味放下一批歌",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    androidx.compose.material3.TextButton(onClick = {
                                        scope.launch {
                                            val fm = runCatching { netease.personalFM() }.getOrNull()
                                            if (!fm.isNullOrEmpty()) {
                                                player.play(fm, 0)
                                                onOpenPlayer()
                                            }
                                        }
                                    }) { Text("播放") }
                                    androidx.compose.material3.TextButton(onClick = onOpenRadio) { Text("心动模式") }
                                }
                            }
                        }
                        "weekly" -> if (signedIn) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("听歌周报", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            weeklyMinutes?.let { total -> "本周已听 $total 分钟" } ?: "本周听了多久、哪些歌",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    androidx.compose.material3.TextButton(onClick = onOpenListen) { Text("查看") }
                                }
                            }
                        }
                        "featured" -> if (featured.isNotEmpty()) {
                            item {
                                SectionTitle("今日为你推荐")
                            }
                            itemsIndexed(featured.chunked(3)) { _, row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    row.forEach { playlist ->
                                        FeaturedTile(
                                            playlist = playlist,
                                            modifier = Modifier.weight(1f),
                                            onClick = { onOpenPlaylist(playlist.id) },
                                        )
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        "recent" -> if (recent.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("最近播放", style = MaterialTheme.typography.titleMedium)
                                    androidx.compose.material3.TextButton(onClick = onOpenRecent) { Text("全部") }
                                }
                            }
                            itemsIndexed(recent, key = { i, r -> "recent_${r.track.id}_$i" }) { index, play ->
                                TrackRow(play.track, null) {
                                    player.play(recent.map { it.track }, index)
                                    onOpenPlayer()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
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

/** "下午好，Cloudy" over the day, as the desktop opens its home. */
@Composable
private fun Greeting(nickname: String?) {
    val now = LocalDate.now()
    val hour = LocalTime.now().hour
    val hello = when {
        hour in 5..11 -> "早上好"
        hour in 12..17 -> "下午好"
        else -> "晚上好"
    }
    val date = now.format(
        DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE),
    )
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            date,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "$hello，${nickname?.takeIf { it.isNotBlank() } ?: "听众"}",
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

/** 每日推荐: the day's card, its first songs listed, a stack of their covers. */
@Composable
private fun DailyCard(
    tracks: List<Track>,
    onPlayAll: () -> Unit,
    onPlay: (Int) -> Unit,
    onHistory: () -> Unit = {},
) {
    val shape = RoundedCornerShape(26.dp)
    var expanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF43372A), Color(0xFF241C14))),
            )
            .padding(20.dp),
    ) {
        val date = LocalDate.now()
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                "${date.monthValue}月${date.dayOfMonth}日 · 每天 6:00 更新",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f),
            )
            Text(
                "每日推荐",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (tracks.isEmpty()) "还没拿到今天的歌" else
                            "${tracks.first().artistNames} 等 ${tracks.size} 首",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    (if (expanded) tracks else tracks.take(3)).forEachIndexed { index, track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPlay(index) }
                                .padding(vertical = 3.dp),
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            Text(
                                track.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (tracks.size > 3) {
                        Text(
                            if (expanded) "收起" else "查看全部 ${tracks.size} 首",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { expanded = !expanded }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
                // A stack of the day's covers at the card's right shoulder.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 12.dp),
                ) {
                    tracks.take(3).forEach { track ->
                        AsyncImage(
                            model = track.album.picUrl.takeIf { it.isNotEmpty() }?.let { sizedCover(it, 180) },
                            contentDescription = null,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.2f)),
                            contentScale = ContentScale.Crop,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onPlayAll,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF241C14),
                    ),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Text("播放", style = MaterialTheme.typography.labelLarge)
                }
                androidx.compose.material3.TextButton(onClick = onHistory) {
                    Text("历史日推", color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

/** A playlist tile: its cover, its name, and how many listen. */
@Composable
private fun FeaturedTile(playlist: Playlist, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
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
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            "${(playlist.playCount / 10000.0).let { if (it >= 1) "%.1f万".format(it) else playlist.playCount.toLong().toString() }} 次播放",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LoginHint(hasSession: Boolean, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .padding(20.dp),
    ) {
        Column {
            if (hasSession) {
                Text("登录已保存，这次没能连上", style = MaterialTheme.typography.titleSmall)
                Text(
                    "检查网络后重试",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.TextButton(onClick = onRetry) { Text("重试") }
            } else {
                Text("登录后这里会有你的每日推荐", style = MaterialTheme.typography.titleSmall)
                Text(
                    "到「我的」页扫码登录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
