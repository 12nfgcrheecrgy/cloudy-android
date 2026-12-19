package moe.cloudy.android.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import moe.cloudy.android.CloudyApp
import moe.cloudy.android.data.netease.Playlist
import moe.cloudy.android.data.netease.SearchType
import moe.cloudy.android.data.netease.dailyStyleSongs
import moe.cloudy.android.data.netease.StyleSongs
import moe.cloudy.android.data.netease.Track
import moe.cloudy.android.ui.components.TrackRow
import moe.cloudy.android.ui.kit.ActionControl
import moe.cloudy.android.ui.kit.EmptyState
import moe.cloudy.android.ui.kit.ErrorState
import moe.cloudy.android.ui.kit.KitPage
import moe.cloudy.android.ui.kit.SettingSection

private data class RoamStyle(val label: String, val words: String)

private val RoamGroups: List<Pair<String, List<RoamStyle>>> = listOf(
    "语种" to listOf(
        RoamStyle("华语", "华语"), RoamStyle("欧美", "欧美"), RoamStyle("粤语", "粤语"),
        RoamStyle("日语", "日语"), RoamStyle("K-Pop", "K-Pop"), RoamStyle("法语", "法语"),
        RoamStyle("全球", "世界音乐"),
    ),
    "心情" to listOf(
        RoamStyle("伤感", "伤感"), RoamStyle("放松", "放松"), RoamStyle("欢快", "欢快"),
        RoamStyle("抒情", "抒情"), RoamStyle("治愈", "治愈"), RoamStyle("情歌", "情歌"),
        RoamStyle("励志", "励志"), RoamStyle("经典", "经典 老歌"),
    ),
    "场景" to listOf(
        RoamStyle("运动", "运动 跑步"), RoamStyle("助眠", "助眠"), RoamStyle("专注", "专注 学习"),
        RoamStyle("下雨天", "下雨天"), RoamStyle("打游戏", "打游戏"), RoamStyle("出行", "出行 自驾"),
        RoamStyle("洗澡", "洗澡"), RoamStyle("咖啡馆", "咖啡馆"), RoamStyle("舞蹈", "舞蹈"),
        RoamStyle("影视", "影视金曲"),
    ),
    "曲风" to listOf(
        RoamStyle("R&B", "R&B"), RoamStyle("说唱", "说唱"), RoamStyle("电音", "电音"),
        RoamStyle("摇滚", "摇滚"), RoamStyle("民谣", "民谣"), RoamStyle("国风", "国风"),
        RoamStyle("轻音乐", "轻音乐"), RoamStyle("古典", "古典"), RoamStyle("爵士", "爵士"),
        RoamStyle("蓝调", "蓝调"), RoamStyle("二次元", "二次元"), RoamStyle("拉丁", "拉丁"),
        RoamStyle("放克", "放克 Funk"), RoamStyle("乡村乐", "乡村"), RoamStyle("音乐剧", "音乐剧"),
    ),
)

private val AllStyles = RoamGroups.flatMap { it.second }

/** 风格漫游：把语种、心情、场景和曲风叠起来，或随机找一种；也显示今天的风格推荐。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StylePage(
    app: CloudyApp,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val netease = app.netease
    val profile by app.account.profile.collectAsStateWithLifecycle()
    var daily by remember { mutableStateOf<StyleSongs?>(null) }
    var picked by remember { mutableStateOf<RoamStyle?>(null) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(profile?.userId) {
        if (profile != null) daily = runCatching { netease.dailyStyleSongs() }.getOrNull()
    }
    LaunchedEffect(picked, attempt) {
        val style = picked ?: return@LaunchedEffect
        loading = true
        error = null
        val result = runCatching { netease.search(style.words, SearchType.PLAYLISTS, limit = 24, offset = 0) }
        playlists = result.getOrNull()?.playlists ?: emptyList()
        error = result.exceptionOrNull()?.message
        loading = false
    }

    fun roam() {
        val style = AllStyles.random()
        scope.launch {
            val res = runCatching { netease.search(style.words, SearchType.PLAYLISTS, limit = 24, offset = 0) }
            val first = res.getOrNull()?.playlists?.randomOrNull() ?: return@launch
            val detail = runCatching { netease.playlistDetail(first.id) }.getOrNull() ?: return@launch
            val songs = detail.tracks.filter { it.playable }.shuffled().take(20)
            if (songs.isNotEmpty()) {
                app.player.play(songs, 0)
                onOpenPlayer()
            }
        }
    }

    KitPage("风格漫游", onBack = onBack, actions = {
        ActionControl("随机漫游") { roam() }
    }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (daily != null && daily!!.songs.isNotEmpty()) {
                item { SettingSection("今日风格推荐", daily!!.picked.name.takeIf { it.isNotEmpty() }) }
                items(daily!!.songs.take(3), key = { "d_${it.id}" }) { t ->
                    TrackRow(t, null) {
                        app.player.play(daily!!.songs, daily!!.songs.indexOf(t))
                        onOpenPlayer()
                    }
                }
                item {
                    ActionControl("播放全部 ${daily!!.songs.size} 首") {
                        app.player.play(daily!!.songs, 0)
                        onOpenPlayer()
                    }
                }
            }
            for ((title, styles) in RoamGroups) {
                item { SettingSection(title) }
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        styles.forEach { style ->
                            FilterChip(
                                selected = picked?.label == style.label,
                                onClick = {
                                    picked = style
                                    attempt++
                                },
                                label = { Text(style.label) },
                            )
                        }
                    }
                }
            }
            if (picked != null) {
                item { SettingSection("${picked!!.label} 的歌单") }
                if (loading) item { Text("正在找歌单…", modifier = Modifier.padding(24.dp)) }
                if (error != null) item { ErrorState(error!!, retry = { attempt++ }) }
                if (!loading && error == null && playlists.isEmpty()) item { EmptyState("这个风格还没有歌单") }
                items(playlists, key = { "p_${it.id}" }) { p ->
                    CatalogRow(p.name, "${p.trackCount} 首", p.cover) { onOpenPlaylist(p.id) }
                }
            }
        }
    }
}
